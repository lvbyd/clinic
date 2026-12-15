<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { useUserStore } from '../../store/user'
import { registrationApi } from '../../api/registration'
import { pharmacyApi } from '../../api/pharmacy'
import { chargeApi } from '../../api/charge'

const AUTO_REFRESH_MS = 5 * 60 * 1000
const PAGE_SIZE = 20

const store = useUserStore()
const loading = ref(true)
const refreshing = ref(false)
const hasLoaded = ref(false)
const lastUpdated = ref(null)
const failedLabels = ref([])
const now = ref(new Date())

const data = reactive({
  registration: {
    todayTotal: 0,
    todayWaiting: 0,
    activeWaiting: 0,
    oldest: null
  },
  charge: {
    pending: 0,
    oldestPending: null,
    pendingRefunds: 0,
    oldestRefund: null,
    todayCount: 0,
    todayAmount: 0
  },
  pharmacy: {
    pending: 0,
    oldest: null,
    lowStock: 0
  }
})

const ready = reactive({
  registrationSummary: false,
  registrationQueue: false,
  chargePending: false,
  refundReviews: false,
  chargeToday: false,
  pharmacyPending: false,
  stockAlerts: false
})

let refreshTimer
let clockTimer

function localDateKey(date = new Date()) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function toTime(value) {
  if (!value) {
    return 0
  }
  const time = new Date(value).getTime()
  return Number.isFinite(time) ? time : 0
}

function oldestRecord(records = []) {
  return [...records].sort((a, b) => toTime(a.regTime || a.createTime || a.applyTime) -
    toTime(b.regTime || b.createTime || b.applyTime))[0] || null
}

async function oldestFromNewestPage(fetcher, baseParams) {
  const first = await fetcher({ ...baseParams, page: 1, size: PAGE_SIZE })
  const total = Number(first?.total || 0)
  const pageCount = Math.max(1, Math.ceil(total / PAGE_SIZE))
  if (pageCount === 1) {
    return {
      total,
      oldest: oldestRecord(first?.records || [])
    }
  }
  const last = await fetcher({ ...baseParams, page: pageCount, size: PAGE_SIZE })
  return {
    total,
    oldest: oldestRecord(last?.records || [])
  }
}

async function loadRegistrationSummary() {
  const summary = (await registrationApi.summary()) || {}
  data.registration.todayTotal = Number(summary.total || 0)
  data.registration.todayWaiting = Number(summary.waiting || 0)
  ready.registrationSummary = true
}

async function loadRegistrationQueue() {
  const result = await oldestFromNewestPage(registrationApi.page, {
    visitStatus: 1
  })
  data.registration.activeWaiting = result.total
  data.registration.oldest = result.oldest
  ready.registrationQueue = true
}

async function loadPendingCharges() {
  const result = await chargeApi.pendingPage({ page: 1, size: PAGE_SIZE })
  data.charge.pending = Number(result?.total || 0)
  data.charge.oldestPending = oldestRecord(result?.records || [])
  ready.chargePending = true
}

async function loadRefundReviews() {
  const result = await oldestFromNewestPage(chargeApi.refundRequests, { status: 1 })
  data.charge.pendingRefunds = result.total
  data.charge.oldestRefund = result.oldest
  ready.refundReviews = true
}

async function loadChargeToday() {
  const result = (await chargeApi.today()) || {}
  data.charge.todayCount = Number(result.count || 0)
  data.charge.todayAmount = Number(result.amount || 0)
  ready.chargeToday = true
}

async function loadPharmacyQueue() {
  const result = await oldestFromNewestPage(pharmacyApi.dispensePage, { status: 2 })
  data.pharmacy.pending = result.total
  data.pharmacy.oldest = result.oldest
  ready.pharmacyPending = true
}

async function loadStockAlerts() {
  const result = await pharmacyApi.stockPage({ page: 1, size: 1, warnOnly: true })
  data.pharmacy.lowStock = Number(result?.total || 0)
  ready.stockAlerts = true
}

async function loadDashboard() {
  if (refreshing.value) {
    return
  }
  const initial = !hasLoaded.value
  if (initial) {
    loading.value = true
  } else {
    refreshing.value = true
  }

  const jobs = []
  const failed = []

  function run(label, task) {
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

  if (store.hasPerm('reg:view')) {
    run('今日挂号统计', loadRegistrationSummary)
  }
  if (store.hasPerm('clinic:view')) {
    run('候诊队列', loadRegistrationQueue)
  }
  if (store.hasPerm('charge:view')) {
    run('待收费处方', loadPendingCharges)
    run('退费审核', loadRefundReviews)
    run('今日收费统计', loadChargeToday)
  }
  if (store.hasPerm('pharmacy:view')) {
    run('待发药处方', loadPharmacyQueue)
  }
  if (store.hasPerm('stock:view')) {
    run('库存预警', loadStockAlerts)
  }

  const results = await Promise.all(jobs)
  failedLabels.value = failed
  if (results.some(Boolean)) {
    lastUpdated.value = new Date()
    now.value = new Date()
  }
  hasLoaded.value = true
  loading.value = false
  refreshing.value = false
}

onMounted(() => {
  loadDashboard()
  refreshTimer = window.setInterval(() => {
    if (document.visibilityState === 'visible') {
      loadDashboard()
    }
  }, AUTO_REFRESH_MS)
  clockTimer = window.setInterval(() => {
    now.value = new Date()
  }, 60 * 1000)
  document.addEventListener('visibilitychange', refreshWhenVisible)
})

onBeforeUnmount(() => {
  window.clearInterval(refreshTimer)
  window.clearInterval(clockTimer)
  document.removeEventListener('visibilitychange', refreshWhenVisible)
})

function refreshWhenVisible() {
  if (
    document.visibilityState === 'visible' &&
    lastUpdated.value &&
    Date.now() - lastUpdated.value.getTime() >= AUTO_REFRESH_MS
  ) {
    loadDashboard()
  }
}

const todayLabel = computed(() => new Intl.DateTimeFormat('zh-CN', {
  month: 'long',
  day: 'numeric',
  weekday: 'long'
}).format(now.value))

const updatedTime = computed(() => {
  if (!lastUpdated.value) {
    return '尚未更新'
  }
  return new Intl.DateTimeFormat('zh-CN', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  }).format(lastUpdated.value)
})

function ageText(value) {
  const time = toTime(value)
  if (!time) {
    return ''
  }
  const minutes = Math.max(0, Math.floor((now.value.getTime() - time) / 60000))
  if (minutes < 1) {
    return '不到 1 分钟'
  }
  if (minutes < 60) {
    return `${minutes} 分钟`
  }
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  if (hours < 24) {
    return rest ? `${hours} 小时 ${rest} 分钟` : `${hours} 小时`
  }
  const days = Math.floor(hours / 24)
  const restHours = hours % 24
  return restHours ? `${days} 天 ${restHours} 小时` : `${days} 天`
}

function waitingDescription() {
  const item = data.registration.oldest
  if (!item) {
    return '候诊队列已清空'
  }
  return `${item.patientName || '最早挂号患者'} · 已候诊 ${ageText(item.regTime)}`
}

function chargeDescription() {
  const item = data.charge.oldestPending
  if (!item) {
    return '待收费处方已清空'
  }
  return `${item.patientName || '最早待收费患者'} · 已等待 ${ageText(item.createTime)}`
}

function refundDescription() {
  const item = data.charge.oldestRefund
  if (!item) {
    return '退费审核已清空'
  }
  return `${item.patientName || item.requestNo || '退费申请'} · 已申请 ${ageText(item.applyTime)}`
}

function dispenseDescription() {
  const item = data.pharmacy.oldest
  if (!item) {
    return '待发药处方已清空'
  }
  return `${item.patientName || '最早待取药患者'} · 已等待 ${ageText(item.createTime)}`
}

const allTasks = computed(() => {
  const tasks = []
  if (store.hasPerm('clinic:view') && ready.registrationQueue) {
    tasks.push({
      key: 'waiting',
      order: 10,
      title: '接诊候诊患者',
      count: data.registration.activeWaiting,
      unit: '人',
      description: waitingDescription(),
      path: '/clinic/queue',
      action: '进入候诊队列',
      tone: 'teal'
    })
  }
  if (store.hasPerm('charge:view') && ready.chargePending) {
    tasks.push({
      key: 'charge',
      order: 20,
      title: '完成待收费处方',
      count: data.charge.pending,
      unit: '张',
      description: chargeDescription(),
      path: '/charge?tab=pending',
      action: '打开收费台',
      tone: 'amber'
    })
  }
  if (store.hasPerm('pharmacy:view') && ready.pharmacyPending) {
    tasks.push({
      key: 'dispense',
      order: 30,
      title: '完成待发药处方',
      count: data.pharmacy.pending,
      unit: '张',
      description: dispenseDescription(),
      path: '/pharmacy/dispense',
      action: '打开发药台',
      tone: 'orange'
    })
  }
  if (store.hasPerm('charge:view') && ready.refundReviews) {
    tasks.push({
      key: 'refunds',
      order: 40,
      title: '审核退费申请',
      count: data.charge.pendingRefunds,
      unit: '笔',
      description: refundDescription(),
      path: '/charge?tab=refunds',
      action: '打开退费审核',
      tone: 'red'
    })
  }
  if (store.hasPerm('stock:view') && ready.stockAlerts) {
    tasks.push({
      key: 'stock',
      order: 50,
      title: '补充低库存药品',
      count: data.pharmacy.lowStock,
      unit: '种',
      description: data.pharmacy.lowStock ? '库存已低于预警值，请核对批次后补货' : '暂无低库存药品',
      path: '/pharmacy/stock',
      action: '查看药品库存',
      tone: 'blue'
    })
  }
  return tasks.sort((a, b) => a.order - b.order)
})

const pendingTasks = computed(() => allTasks.value.filter((task) => task.count > 0))
const clearedTasks = computed(() => allTasks.value.filter((task) => task.count === 0))
const primaryTask = computed(() => pendingTasks.value[0] || null)

const hasAnyData = computed(() => Object.values(ready).some(Boolean))

const roleLead = computed(() => {
  const copy = {
    admin: '跨岗位队列按患者流转的先后顺序排列。',
    doctor: '先处理候诊患者；今日接诊进度只作为节奏参考。',
    pharmacist: '先清待发药处方，再处理可能阻断发药的库存提醒。',
    cashier: '先完成收费队列，再处理需要人工判断的退费申请。'
  }
  return copy[store.user?.roleCode] || '这里只列出当前账号能够立即处理的工作。'
})

const primaryTitle = computed(() => {
  if (primaryTask.value) {
    return `现在先处理：${primaryTask.value.title}`
  }
  return pendingTasks.value.length ? `还有 ${pendingTasks.value.length} 类待办` : '当前待办已清空'
})

const contextStats = computed(() => {
  const stats = []
  if (store.hasPerm('reg:view') && ready.registrationSummary) {
    stats.push({
      label: '今日挂号',
      value: `${data.registration.todayTotal} 人次`
    })
  }
  if (store.hasPerm('clinic:view') && ready.registrationSummary) {
    const moved = Math.max(0, data.registration.todayTotal - data.registration.todayWaiting)
    stats.push({
      label: '今日已进入接诊或完成',
      value: `${moved} 人次`
    })
  }
  if (store.hasPerm('charge:view') && ready.chargeToday) {
    stats.push({
      label: '今日已收费',
      value: `${data.charge.todayCount} 笔 · ¥${data.charge.todayAmount.toFixed(2)}`
    })
  }
  return stats.slice(0, 3)
})

const canShowFlow = computed(() => {
  return [
    store.hasPerm('clinic:view') && ready.registrationQueue,
    store.hasPerm('charge:view') && ready.chargePending,
    store.hasPerm('pharmacy:view') && ready.pharmacyPending
  ].filter(Boolean).length === 3
})

const flowStages = computed(() => {
  if (!canShowFlow.value) {
    return []
  }
  return [
    {
      key: 'waiting',
      step: '01',
      label: '候诊待接诊',
      detail: '患者等待进入诊室',
      count: data.registration.activeWaiting,
      unit: '人',
      path: '/clinic/queue',
      action: '进入候诊队列'
    },
    {
      key: 'charge',
      step: '02',
      label: '处方待收费',
      detail: '已开方，尚未完成收费',
      count: data.charge.pending,
      unit: '张',
      path: '/charge?tab=pending',
      action: '打开收费台'
    },
    {
      key: 'dispense',
      step: '03',
      label: '处方待发药',
      detail: '已缴费，等待药房发药',
      count: data.pharmacy.pending,
      unit: '张',
      path: '/pharmacy/dispense',
      action: '打开发药台'
    }
  ]
})

const maxFlowCount = computed(() => Math.max(1, ...flowStages.value.map((stage) => stage.count)))

function flowWidth(count) {
  if (!count) {
    return '0%'
  }
  return `${Math.max(6, (count / maxFlowCount.value) * 100)}%`
}
</script>

<template>
  <div class="dashboard">
    <header class="dashboard-intro">
      <div>
        <p class="today-line">{{ todayLabel }} · {{ store.roleName || '当前岗位' }}</p>
        <h2 v-if="!loading && hasAnyData">{{ primaryTitle }}</h2>
        <h2 v-else>正在读取今日待办</h2>
        <p class="intro-copy">{{ roleLead }}</p>
      </div>

      <div class="update-area">
        <div class="update-copy">
          <span>待办每 5 分钟自动更新</span>
          <strong aria-live="polite">最近更新 {{ updatedTime }}</strong>
        </div>
        <button
          type="button"
          class="refresh-button"
          :disabled="loading || refreshing"
          :aria-label="refreshing ? '正在刷新工作台' : '立即刷新工作台'"
          @click="loadDashboard"
        >
          <svg :class="{ spinning: refreshing }" viewBox="0 0 20 20" aria-hidden="true">
            <path d="M16.2 7.2A6.8 6.8 0 1 0 16.7 12" />
            <path d="M16.2 3.8v3.6h-3.6" />
          </svg>
          <span>{{ refreshing ? '更新中' : '立即刷新' }}</span>
        </button>
      </div>
    </header>

    <div v-if="failedLabels.length" class="data-note" role="status">
      <span class="note-mark" aria-hidden="true">!</span>
      <span>
        {{ failedLabels.join('、') }}未更新，当前保留上次成功结果。可稍后再次刷新。
      </span>
    </div>

    <div v-if="loading" class="loading-grid" aria-label="正在加载工作台">
      <div class="loading-card primary-skeleton">
        <span />
        <strong />
        <i />
      </div>
      <div class="loading-card list-skeleton">
        <span />
        <strong />
        <i />
        <b />
      </div>
    </div>

    <template v-else-if="hasAnyData">
      <div class="decision-grid">
        <section class="primary-card" :class="primaryTask ? `tone-${primaryTask.tone}` : 'is-clear'">
          <template v-if="primaryTask">
            <div class="primary-top">
              <span class="primary-label">第一优先</span>
              <span class="unit-label">当前积压</span>
            </div>
            <h3>{{ primaryTask.title }}</h3>
            <div class="primary-count">
              <strong>{{ primaryTask.count }}</strong>
              <span>{{ primaryTask.unit }}</span>
            </div>
            <p>{{ primaryTask.description }}</p>
            <RouterLink :to="primaryTask.path" class="primary-action">
              <span>{{ primaryTask.action }}</span>
              <span aria-hidden="true">→</span>
            </RouterLink>

            <dl v-if="contextStats.length" class="context-stats">
              <div v-for="stat in contextStats" :key="stat.label">
                <dt>{{ stat.label }}</dt>
                <dd>{{ stat.value }}</dd>
              </div>
            </dl>
          </template>

          <template v-else>
            <span class="clear-mark" aria-hidden="true">
              <svg viewBox="0 0 24 24"><path d="m5.5 12.5 4.1 4.1 8.9-9.2" /></svg>
            </span>
            <h3>没有需要立即处理的任务</h3>
            <p>新任务出现后会进入这里。下一次自动更新时间为 5 分钟内。</p>
            <button type="button" class="primary-action clear-refresh" @click="loadDashboard">
              <span>重新读取待办</span>
              <span aria-hidden="true">↻</span>
            </button>
            <dl v-if="contextStats.length" class="context-stats">
              <div v-for="stat in contextStats" :key="stat.label">
                <dt>{{ stat.label }}</dt>
                <dd>{{ stat.value }}</dd>
              </div>
            </dl>
          </template>
        </section>

        <section class="todo-panel" aria-labelledby="todo-title">
          <div class="panel-heading">
            <div>
              <span class="section-kicker">TODO</span>
              <h3 id="todo-title">按业务顺序处理</h3>
            </div>
            <span class="pending-count">{{ pendingTasks.length }} 类未清空</span>
          </div>

          <ol v-if="pendingTasks.length" class="task-list">
            <li v-for="(task, index) in pendingTasks" :key="task.key">
              <RouterLink :to="task.path" class="task-row" :class="`tone-${task.tone}`">
                <span class="task-index">{{ String(index + 1).padStart(2, '0') }}</span>
                <span class="task-main">
                  <strong>{{ task.title }}</strong>
                  <small>{{ task.description }}</small>
                </span>
                <span class="task-count">
                  <strong>{{ task.count }}</strong>
                  <small>{{ task.unit }}</small>
                </span>
                <span class="task-arrow" aria-hidden="true">→</span>
              </RouterLink>
            </li>
          </ol>

          <div v-else class="todo-empty">
            <strong>待办列表为空</strong>
            <span>这里只显示当前账号有权处理的事项。</span>
          </div>

          <div v-if="clearedTasks.length" class="cleared-row">
            <span>已清空</span>
            <span v-for="task in clearedTasks" :key="task.key" class="cleared-item">
              <svg viewBox="0 0 16 16" aria-hidden="true"><path d="m3.5 8.2 2.7 2.7 6.3-6.1" /></svg>
              {{ task.title }}
            </span>
          </div>
        </section>
      </div>

      <section v-if="flowStages.length" class="flow-panel" aria-labelledby="flow-title">
        <div class="flow-heading">
          <div>
            <span class="section-kicker">当前流向</span>
            <h3 id="flow-title">患者与处方停在哪一步</h3>
            <p>横条表示当前积压量。点开积压最多的环节，直接进入对应工作台。</p>
          </div>
          <span class="flow-note">不含已完成与已取消记录</span>
        </div>

        <div class="flow-list">
          <RouterLink
            v-for="stage in flowStages"
            :key="stage.key"
            :to="stage.path"
            class="flow-row"
            :class="{ 'is-peak': stage.count > 0 && stage.count === maxFlowCount }"
            :aria-label="`${stage.label} ${stage.count} ${stage.unit}，${stage.action}`"
          >
            <span class="flow-step">{{ stage.step }}</span>
            <span class="flow-name">
              <strong>{{ stage.label }}</strong>
              <small>{{ stage.detail }}</small>
            </span>
            <span class="flow-track" aria-hidden="true">
              <span class="flow-fill" :style="{ width: flowWidth(stage.count) }" />
            </span>
            <span class="flow-value">
              <strong>{{ stage.count }}</strong>
              <small>{{ stage.unit }}</small>
            </span>
            <span class="peak-label">
              {{ stage.count > 0 && stage.count === maxFlowCount ? '积压最多' : stage.action }}
            </span>
            <span class="flow-arrow" aria-hidden="true">→</span>
          </RouterLink>
        </div>
      </section>
    </template>

    <section v-else class="unavailable-panel">
      <h3>暂时无法读取工作台数据</h3>
      <p>当前账号没有可用的待办数据，或接口暂时不可用。</p>
      <button type="button" class="secondary-refresh" @click="loadDashboard">重新读取</button>
    </section>
  </div>
</template>

<style scoped>
.dashboard {
  display: grid;
  gap: 18px;
  max-width: 1440px;
  margin: 0 auto;
}

.dashboard-intro {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 28px;
  padding: 4px 2px 8px;
}

.today-line,
.section-kicker {
  margin: 0;
  color: var(--accent);
  font-size: 11px;
  font-weight: 750;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

.dashboard-intro h2 {
  margin: 7px 0 0;
  color: var(--ink-primary);
  font-family: "Noto Serif SC", "Songti SC", "STSong", serif;
  font-size: clamp(23px, 2.5vw, 32px);
  font-weight: 650;
  letter-spacing: -0.025em;
  line-height: 1.25;
}

.intro-copy {
  max-width: 640px;
  margin: 8px 0 0;
  color: var(--ink-secondary);
  font-size: 13px;
  line-height: 1.65;
}

.update-area {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 12px;
  padding-bottom: 2px;
}

.update-copy {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 3px;
  color: var(--ink-muted);
  font-size: 11px;
}

.update-copy strong {
  color: var(--ink-secondary);
  font-size: 12px;
  font-weight: 650;
}

.refresh-button,
.secondary-refresh {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 40px;
  padding: 0 13px;
  color: var(--ink-primary);
  background: var(--bg-surface);
  border: 1px solid var(--line-strong);
  border-radius: 9px;
  font: inherit;
  font-size: 12px;
  font-weight: 650;
  cursor: pointer;
  transition: transform 0.16s ease, border-color 0.16s ease, background-color 0.16s ease;
}

.refresh-button:hover:not(:disabled),
.secondary-refresh:hover {
  background: var(--bg-accent-soft);
  border-color: #9abdb7;
  transform: translateY(-1px);
}

.refresh-button:disabled {
  cursor: wait;
  opacity: 0.65;
}

.refresh-button svg {
  width: 15px;
  height: 15px;
  fill: none;
  stroke: currentColor;
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-width: 1.6;
}

.spinning {
  animation: spin 0.8s linear infinite;
}

.data-note {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px 13px;
  color: #704b19;
  background: #fff8e9;
  border: 1px solid #ead4ae;
  border-radius: 10px;
  font-size: 12px;
  line-height: 1.5;
}

.note-mark {
  display: inline-grid;
  flex: 0 0 auto;
  width: 18px;
  height: 18px;
  color: #fff;
  background: #b46914;
  border-radius: 50%;
  font-size: 11px;
  font-weight: 800;
  place-items: center;
}

.decision-grid {
  display: grid;
  grid-template-columns: minmax(330px, 0.82fr) minmax(480px, 1.18fr);
  gap: 16px;
  align-items: stretch;
}

.primary-card {
  --card-accent: #f3c68b;
  display: flex;
  min-height: 346px;
  flex-direction: column;
  padding: 25px 27px 23px;
  color: #f7fbf9;
  background: #173f3a;
  border: 1px solid #173f3a;
  border-radius: 16px;
  box-shadow: 0 12px 28px rgba(19, 55, 50, 0.12);
}

.primary-card.tone-amber,
.primary-card.tone-orange {
  --card-accent: #f2bd78;
}

.primary-card.tone-red {
  --card-accent: #f2a89e;
}

.primary-card.tone-blue,
.primary-card.tone-teal {
  --card-accent: #9ed5cb;
}

.primary-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.primary-label {
  padding: 4px 8px;
  color: #153a35;
  background: var(--card-accent);
  border-radius: 999px;
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 0.05em;
}

.unit-label {
  color: #a9c7c2;
  font-size: 11px;
}

.primary-card h3 {
  max-width: 380px;
  margin: 23px 0 0;
  font-family: "Noto Serif SC", "Songti SC", "STSong", serif;
  font-size: clamp(22px, 2.2vw, 29px);
  font-weight: 650;
  letter-spacing: -0.02em;
  line-height: 1.25;
}

.primary-count {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-top: 5px;
}

.primary-count strong {
  color: var(--card-accent);
  font-size: clamp(56px, 6vw, 74px);
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  letter-spacing: -0.055em;
  line-height: 1;
}

.primary-count span {
  color: #d6e7e3;
  font-size: 14px;
  font-weight: 650;
}

.primary-card > p {
  max-width: 390px;
  margin: 10px 0 0;
  color: #bdd4d0;
  font-size: 13px;
  line-height: 1.6;
}

.primary-action {
  display: inline-flex;
  align-self: flex-start;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  min-height: 43px;
  margin-top: 18px;
  padding: 0 15px;
  color: #173f3a;
  background: #fffdf8;
  border: 0;
  border-radius: 9px;
  font: inherit;
  font-size: 13px;
  font-weight: 750;
  text-decoration: none;
  cursor: pointer;
  transition: transform 0.16s ease, background-color 0.16s ease;
}

.primary-action:hover {
  background: #f6ecdf;
  transform: translateY(-2px);
}

.primary-action:active {
  transform: translateY(0) scale(0.985);
}

.primary-action span:last-child {
  transition: transform 0.16s ease;
}

.primary-action:hover span:last-child {
  transform: translateX(3px);
}

.context-stats {
  display: flex;
  flex-wrap: wrap;
  gap: 13px 22px;
  margin: auto 0 0;
  padding-top: 21px;
  border-top: 1px solid rgba(230, 245, 241, 0.13);
}

.context-stats div {
  min-width: 100px;
}

.context-stats dt {
  color: #91b4ae;
  font-size: 10.5px;
}

.context-stats dd {
  margin: 4px 0 0;
  color: #f4faf8;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  font-weight: 650;
}

.primary-card.is-clear {
  --card-accent: #b5ddd4;
}

.clear-mark {
  display: inline-grid;
  width: 46px;
  height: 46px;
  color: #173f3a;
  background: #b5ddd4;
  border-radius: 50%;
  place-items: center;
}

.clear-mark svg {
  width: 24px;
  height: 24px;
  fill: none;
  stroke: currentColor;
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-width: 2;
}

.primary-card.is-clear h3 {
  margin-top: 18px;
}

.clear-refresh {
  align-self: flex-start;
}

.todo-panel,
.flow-panel,
.unavailable-panel {
  background: var(--bg-surface);
  border: 1px solid var(--line-hairline);
  border-radius: 16px;
  box-shadow: 0 5px 16px rgba(24, 45, 42, 0.035);
}

.todo-panel {
  display: flex;
  min-height: 346px;
  flex-direction: column;
  padding: 23px 24px 18px;
}

.panel-heading,
.flow-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 18px;
}

.panel-heading h3,
.flow-heading h3,
.unavailable-panel h3 {
  margin: 5px 0 0;
  color: var(--ink-primary);
  font-family: "Noto Serif SC", "Songti SC", "STSong", serif;
  font-size: 21px;
  font-weight: 650;
  letter-spacing: -0.018em;
}

.pending-count,
.flow-note {
  flex: 0 0 auto;
  padding: 4px 8px;
  color: var(--ink-secondary);
  background: var(--bg-subtle);
  border-radius: 999px;
  font-size: 10.5px;
  font-weight: 650;
}

.task-list {
  display: grid;
  gap: 3px;
  margin: 15px 0 0;
  padding: 0;
  list-style: none;
}

.task-row {
  --row-accent: var(--accent);
  display: grid;
  grid-template-columns: 30px minmax(0, 1fr) auto 20px;
  gap: 10px;
  align-items: center;
  min-height: 58px;
  padding: 7px 9px;
  color: inherit;
  border-radius: 10px;
  text-decoration: none;
  transition: background-color 0.16s ease, transform 0.16s ease;
}

.task-row:hover {
  background: #f4f8f6;
  transform: translateX(2px);
}

.task-row.tone-amber,
.task-row.tone-orange {
  --row-accent: #a86324;
}

.task-row.tone-red {
  --row-accent: #a94539;
}

.task-row.tone-blue {
  --row-accent: #417086;
}

.task-index {
  color: var(--row-accent);
  font-size: 10px;
  font-variant-numeric: tabular-nums;
  font-weight: 800;
  letter-spacing: 0.05em;
}

.task-main,
.task-count {
  display: flex;
  min-width: 0;
  flex-direction: column;
}

.task-main strong {
  overflow: hidden;
  color: var(--ink-primary);
  font-size: 13px;
  font-weight: 680;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.task-main small {
  margin-top: 3px;
  overflow: hidden;
  color: var(--ink-muted);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.task-count {
  align-items: flex-end;
  min-width: 40px;
}

.task-count strong {
  color: var(--ink-primary);
  font-size: 20px;
  font-variant-numeric: tabular-nums;
  line-height: 1;
}

.task-count small {
  margin-top: 3px;
  color: var(--ink-muted);
  font-size: 10px;
}

.task-arrow {
  color: var(--ink-muted);
  font-size: 16px;
  transition: color 0.16s ease, transform 0.16s ease;
}

.task-row:hover .task-arrow {
  color: var(--row-accent);
  transform: translateX(2px);
}

.todo-empty {
  display: flex;
  flex: 1;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 180px;
  color: var(--ink-secondary);
  text-align: center;
}

.todo-empty strong {
  color: var(--ink-primary);
  font-size: 14px;
}

.todo-empty span {
  margin-top: 5px;
  color: var(--ink-muted);
  font-size: 12px;
}

.cleared-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 7px 12px;
  margin-top: auto;
  padding: 13px 6px 0;
  color: var(--ink-muted);
  border-top: 1px solid var(--line-hairline);
  font-size: 10.5px;
}

.cleared-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--ink-secondary);
}

.cleared-item svg {
  width: 12px;
  height: 12px;
  fill: none;
  stroke: #42806f;
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-width: 1.8;
}

.flow-panel {
  padding: 22px 24px 18px;
}

.flow-heading p {
  margin: 7px 0 0;
  color: var(--ink-secondary);
  font-size: 12px;
  line-height: 1.55;
}

.flow-list {
  display: grid;
  gap: 4px;
  margin-top: 16px;
}

.flow-row {
  display: grid;
  grid-template-columns: 34px minmax(150px, 0.7fr) minmax(180px, 1.4fr) 58px minmax(78px, auto) 18px;
  gap: 12px;
  align-items: center;
  min-height: 58px;
  padding: 6px 9px;
  color: inherit;
  border-radius: 10px;
  text-decoration: none;
  transition: background-color 0.16s ease, transform 0.16s ease;
}

.flow-row:hover {
  background: #f4f8f6;
  transform: translateY(-1px);
}

.flow-step {
  color: var(--ink-muted);
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 0.05em;
}

.flow-name,
.flow-value {
  display: flex;
  min-width: 0;
  flex-direction: column;
}

.flow-name strong {
  color: var(--ink-primary);
  font-size: 13px;
  font-weight: 670;
}

.flow-name small {
  margin-top: 3px;
  color: var(--ink-muted);
  font-size: 10.5px;
}

.flow-track {
  height: 8px;
  overflow: hidden;
  background: #edf1ef;
  border-radius: 999px;
}

.flow-fill {
  display: block;
  height: 100%;
  background: #6d9f95;
  border-radius: inherit;
  transition: width 0.45s cubic-bezier(0.22, 1, 0.36, 1);
}

.flow-row.is-peak .flow-fill {
  background: #c87842;
}

.flow-value {
  align-items: flex-end;
}

.flow-value strong {
  color: var(--ink-primary);
  font-size: 20px;
  font-variant-numeric: tabular-nums;
  line-height: 1;
}

.flow-value small {
  margin-top: 3px;
  color: var(--ink-muted);
  font-size: 10px;
}

.peak-label {
  color: var(--ink-secondary);
  font-size: 10.5px;
  font-weight: 600;
  text-align: right;
}

.flow-row.is-peak .peak-label {
  color: #a25526;
}

.flow-arrow {
  color: var(--ink-muted);
  font-size: 15px;
  transition: transform 0.16s ease;
}

.flow-row:hover .flow-arrow {
  color: var(--accent);
  transform: translateX(2px);
}

.loading-grid {
  display: grid;
  grid-template-columns: minmax(330px, 0.82fr) minmax(480px, 1.18fr);
  gap: 16px;
}

.loading-card {
  display: flex;
  min-height: 346px;
  flex-direction: column;
  gap: 13px;
  padding: 26px;
  background: #fff;
  border: 1px solid var(--line-hairline);
  border-radius: 16px;
}

.primary-skeleton {
  background: #e5ecea;
  border-color: #dbe5e2;
}

.loading-card span,
.loading-card strong,
.loading-card i,
.loading-card b {
  display: block;
  height: 12px;
  background: #edf1ef;
  border-radius: 999px;
  animation: pulse 1.4s ease-in-out infinite alternate;
}

.loading-card span {
  width: 24%;
}

.loading-card strong {
  width: 58%;
  height: 28px;
  margin-top: 25px;
}

.loading-card i {
  width: 42%;
  height: 60px;
}

.loading-card b {
  width: 72%;
  margin-top: 24px;
}

.primary-skeleton span,
.primary-skeleton strong,
.primary-skeleton i {
  background: #cfddda;
}

.unavailable-panel {
  padding: 46px 24px;
  text-align: center;
}

.unavailable-panel p {
  margin: 8px 0 17px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.secondary-refresh {
  min-height: 40px;
}

.dashboard a:focus-visible,
.dashboard button:focus-visible {
  outline: 3px solid rgba(15, 118, 110, 0.32);
  outline-offset: 2px;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@keyframes pulse {
  to {
    opacity: 0.48;
  }
}

@media (max-width: 1040px) {
  .decision-grid,
  .loading-grid {
    grid-template-columns: 1fr;
  }

  .primary-card {
    min-height: 310px;
  }

  .todo-panel {
    min-height: 0;
  }

  .flow-row {
    grid-template-columns: 30px minmax(150px, 0.8fr) minmax(140px, 1fr) 52px 18px;
  }

  .peak-label {
    display: none;
  }
}

@media (max-width: 680px) {
  .dashboard {
    gap: 13px;
  }

  .dashboard-intro {
    align-items: flex-start;
    flex-direction: column;
    gap: 14px;
  }

  .update-area {
    width: 100%;
    justify-content: space-between;
  }

  .update-copy {
    align-items: flex-start;
  }

  .primary-card,
  .todo-panel,
  .flow-panel {
    padding: 19px;
    border-radius: 14px;
  }

  .primary-card {
    min-height: 330px;
  }

  .task-row {
    grid-template-columns: 25px minmax(0, 1fr) auto;
  }

  .task-arrow {
    display: none;
  }

  .task-main small {
    white-space: normal;
  }

  .flow-heading {
    align-items: flex-start;
    flex-direction: column;
    gap: 10px;
  }

  .flow-row {
    grid-template-columns: 26px minmax(0, 1fr) auto;
    gap: 8px 10px;
    padding-block: 10px;
  }

  .flow-track {
    grid-column: 2 / -1;
    grid-row: 2;
  }

  .flow-value {
    grid-column: 3;
    grid-row: 1;
  }

  .flow-arrow {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .spinning,
  .loading-card span,
  .loading-card strong,
  .loading-card i,
  .loading-card b {
    animation: none;
  }

  .refresh-button,
  .primary-action,
  .task-row,
  .flow-row,
  .flow-fill,
  .task-arrow,
  .flow-arrow {
    transition: none;
  }
}
</style>
