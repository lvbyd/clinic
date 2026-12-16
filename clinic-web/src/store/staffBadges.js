import { computed, reactive, ref } from 'vue'
import { defineStore } from 'pinia'
import { useUserStore } from './user'
import { clinicApi } from '../api/clinic'
import { chargeApi } from '../api/charge'
import { pharmacyApi } from '../api/pharmacy'
import { examApi } from '../api/exam'

const TTL = 60 * 1000
const SUCCESS_TTL = 5 * 60 * 1000
const PAGE_SIZE = 20

function timeOf(value) {
  const time = value ? new Date(value).getTime() : 0
  return Number.isFinite(time) ? time : 0
}

function oldest(records, field) {
  return [...(records || [])].sort((a, b) => timeOf(a[field]) - timeOf(b[field]))[0] || null
}

async function pageWithOldest(fetcher, params, field) {
  const first = await fetcher({ ...params, page: 1, size: PAGE_SIZE }, { silent: true })
  const total = Number(first?.total || 0)
  const pageCount = Math.max(1, Math.ceil(total / PAGE_SIZE))
  const result = pageCount === 1
    ? first
    : await fetcher({ ...params, page: pageCount, size: PAGE_SIZE }, { silent: true })
  return { total, oldest: oldest(result?.records, field) }
}

export const useStaffBadgesStore = defineStore('staffBadges', () => {
  const userStore = useUserStore()
  const parts = reactive({
    waiting: null,
    pendingCharge: null,
    pendingRefunds: null,
    dispense: null,
    lowStock: null
    ,examWaiting: null
  })
  const oldestRecords = reactive({
    waiting: null,
    pendingCharge: null,
    pendingRefunds: null,
    dispense: null
  })
  const revision = reactive({ value: 0 })
  let ownerKey = ''
  let lastAttemptAt = 0
  let oldestLoaded = false
  let inFlight = null
  const failedLabels = ref([])
  const loading = ref(false)

  const counts = computed(() => parts)
  const oldest = computed(() => oldestRecords)

  function reset() {
    Object.keys(parts).forEach((key) => { parts[key] = null })
    Object.keys(oldestRecords).forEach((key) => { oldestRecords[key] = null })
    lastAttemptAt = 0
    oldestLoaded = false
    failedLabels.value = []
  }

  async function fetchAll(withOldest) {
    const failed = []
    const jobs = []
    const run = (label, task) => {
      jobs.push((async () => {
        try {
          await task()
          return true
        } catch {
          failed.push(label)
          return false
        }
      })())
    }

    if (userStore.hasPerm('clinic:view')) {
      run('候诊队列', async () => {
        const now = new Date()
        const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
        const summary = await clinicApi.scheduleSummary(
          { startDate: today, endDate: today }, { silent: true }
        )
        parts.waiting = Number(summary?.[0]?.pendingCount || 0)
        if (withOldest) {
          const day = await clinicApi.scheduleDay({ date: today }, { silent: true })
          oldestRecords.waiting = day?.groups?.flatMap(group => group.patients || [])
            .filter(patient => patient.visitStatus === 1)
            .sort((a, b) => timeOf(a.regTime) - timeOf(b.regTime))[0] || null
        }
      })
    }

    if (userStore.hasPerm('charge:view')) {
      run('待收费处方', async () => {
        if (withOldest) {
          const result = await chargeApi.pendingPage(
            { page: 1, size: PAGE_SIZE }, { silent: true }
          )
          parts.pendingCharge = Number(result?.total || 0)
          oldestRecords.pendingCharge = oldest(result?.records, 'createTime')
        } else {
          const result = await chargeApi.pendingPage(
            { page: 1, size: 1 }, { silent: true }
          )
          parts.pendingCharge = Number(result?.total || 0)
        }
      })
      run('退费审核', async () => {
        if (withOldest) {
          const result = await pageWithOldest(chargeApi.refundRequests, { status: 1 }, 'applyTime')
          parts.pendingRefunds = result.total
          oldestRecords.pendingRefunds = result.oldest
        } else {
          const result = await chargeApi.refundRequests(
            { status: 1, page: 1, size: 1 }, { silent: true }
          )
          parts.pendingRefunds = Number(result?.total || 0)
        }
      })
    }

    if (userStore.hasPerm('pharmacy:view')) {
      run('待发药处方', async () => {
        if (withOldest) {
          const result = await pageWithOldest(
            pharmacyApi.dispensePage, { status: 2 }, 'createTime'
          )
          parts.dispense = result.total
          oldestRecords.dispense = result.oldest
        } else {
          const result = await pharmacyApi.dispensePage(
            { status: 2, page: 1, size: 1 }, { silent: true }
          )
          parts.dispense = Number(result?.total || 0)
        }
      })
    }

    if (userStore.hasPerm('stock:view')) {
      run('库存预警', async () => {
        const result = await pharmacyApi.stockPage(
          { warnOnly: true, page: 1, size: 1 }, { silent: true }
        )
        parts.lowStock = Number(result?.total || 0)
      })
    }
    if (userStore.hasPerm('exam:execute')) {
      run('待检查队列', async () => {
        const rows = await examApi.workbench({ status: 2 }, { silent: true })
        parts.examWaiting = Array.isArray(rows) ? rows.length : 0
      })
    }

    await Promise.all(jobs)
    failedLabels.value = failed
    if (withOldest) oldestLoaded = true
    revision.value += 1
  }

  async function loadBadges({ force = false, withOldest = false } = {}) {
    if (!userStore.token || userStore.isPatient || !userStore.user) return
    const nextOwner = `${userStore.user.id}:${userStore.user.roleCode}`
    if (ownerKey && ownerKey !== nextOwner) reset()
    ownerKey = nextOwner

    if (inFlight) {
      await inFlight
      if (withOldest && !oldestLoaded) {
        return loadBadges({ force: true, withOldest: true })
      }
      return
    }

    const fresh = Date.now() - lastAttemptAt < TTL
    const oldestReady = !withOldest || oldestLoaded
    const successFresh = !force && Date.now() - lastAttemptAt < SUCCESS_TTL
    if (fresh && oldestReady && (successFresh || failedLabels.value.length)) return

    lastAttemptAt = Date.now()
    loading.value = true
    inFlight = fetchAll(withOldest)
    try {
      await inFlight
    } finally {
      inFlight = null
      loading.value = false
    }
  }

  return {
    counts,
    oldest,
    revision,
    failedLabels,
    isLoading: computed(() => loading.value),
    loadBadges,
    reset
  }
})
