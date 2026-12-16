<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { useUserStore } from '../../store/user'
import { useStaffBadgesStore } from '../../store/staffBadges'
import { registrationApi } from '../../api/registration'
import { pharmacyApi } from '../../api/pharmacy'
import { chargeApi } from '../../api/charge'
import { examApi } from '../../api/exam'

const AUTO_REFRESH_MS = 5 * 60 * 1000
const PAGE_SIZE = 20

const store = useUserStore()
const staffBadges = useStaffBadgesStore()
const loading = ref(true)
const refreshing = ref(false)
const hasLoaded = ref(false)
const lastUpdated = ref(null)
const failedLabels = ref([])
const now = ref(new Date())

const data = reactive({
  registration: {
    activeWaiting: 0,
    oldest: null
  },
  charge: {
    pending: 0,
    oldestPending: null,
    pendingRefunds: 0,
    oldestRefund: null
  },
  pharmacy: {
    pending: 0,
    oldest: null,
    lowStock: 0
  },
  exam: {
    waiting: 0,
    unpaid: 0,
    reported: 0,
    oldest: null
  }
})

const ready = reactive({
  registrationQueue: false,
  chargePending: false,
  refundReviews: false,
  pharmacyPending: false,
  stockAlerts: false,
  examWaiting: false
})

let refreshTimer
let clockTimer

function toTime(value) {
  if (!value) return 0
  const time = new Date(value).getTime()
  return Number.isFinite(time) ? time : 0
}

function oldestRecord(records = []) {
  return [...records].sort((a, b) => {
    const left = a.regTime || a.createTime || a.applyTime
    const right = b.regTime || b.createTime || b.applyTime
    return toTime(left) - toTime(right)
  })[0] || null
}

async function oldestFromNewestPage(fetcher, baseParams) {
  const first = await fetcher({ ...baseParams, page: 1, size: PAGE_SIZE })
  const total = Number(first?.total || 0)
  const pageCount = Math.max(1, Math.ceil(total / PAGE_SIZE))
  const result = pageCount === 1
    ? first
    : await fetcher({ ...baseParams, page: pageCount, size: PAGE_SIZE })
  return {
    total,
    oldest: oldestRecord(result?.records || [])
  }
}

async function loadRegistrationQueue() {
  const result = await oldestFromNewestPage(registrationApi.page, { visitStatus: 1 })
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

async function loadDashboard(force = false) {
  if (refreshing.value) return
  const initial = !hasLoaded.value
  if (initial) loading.value = true
  else refreshing.value = true

  if (store.user?.roleCode === 'examiner') {
    try {
      const rows = await examApi.workbench({}, { silent: true })
      data.exam.waiting = rows.filter(row => row.order.status === 2).length
      data.exam.unpaid = rows.filter(row => row.order.status === 1).length
      data.exam.reported = rows.filter(row => row.order.status === 4).length
      data.exam.oldest = rows.filter(row => row.order.status === 2)
        .sort((a, b) => toTime(a.order.orderedTime) - toTime(b.order.orderedTime))[0] || null
      ready.examWaiting = true
      failedLabels.value = []
      lastUpdated.value = new Date()
    } catch {
      ready.examWaiting = false
      failedLabels.value = ['检查队列']
    }
    hasLoaded.value = true
    loading.value = false
    refreshing.value = false
    return
  }

  await staffBadges.loadBadges({ force, withOldest: true })
  const counts = staffBadges.counts
  const oldest = staffBadges.oldest

  ready.registrationQueue = counts.waiting != null
  ready.chargePending = counts.pendingCharge != null
  ready.refundReviews = counts.pendingRefunds != null
  ready.pharmacyPending = counts.dispense != null
  ready.stockAlerts = counts.lowStock != null

  data.registration.activeWaiting = Number(counts.waiting || 0)
  data.registration.oldest = oldest.waiting
  data.charge.pending = Number(counts.pendingCharge || 0)
  data.charge.oldestPending = oldest.pendingCharge
  data.charge.pendingRefunds = Number(counts.pendingRefunds || 0)
  data.charge.oldestRefund = oldest.pendingRefunds
  data.pharmacy.pending = Number(counts.dispense || 0)
  data.pharmacy.oldest = oldest.dispense
  data.pharmacy.lowStock = Number(counts.lowStock || 0)

  failedLabels.value = [...staffBadges.failedLabels]
  if (hasAnyData.value) {
    lastUpdated.value = new Date()
    now.value = new Date()
  }
  hasLoaded.value = true
  loading.value = false
  refreshing.value = false
}

function refreshWhenVisible() {
  if (
    document.visibilityState === 'visible' &&
    lastUpdated.value &&
    Date.now() - lastUpdated.value.getTime() >= AUTO_REFRESH_MS
  ) {
    loadDashboard()
  }
}

onMounted(() => {
  loadDashboard()
  refreshTimer = window.setInterval(() => {
    if (document.visibilityState === 'visible') loadDashboard()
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

const todayLabel = computed(() => new Intl.DateTimeFormat('zh-CN', {
  month: 'long',
  day: 'numeric',
  weekday: 'long'
}).format(now.value))

const updatedTime = computed(() => {
  if (!lastUpdated.value) return '尚未更新'
  return new Intl.DateTimeFormat('zh-CN', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  }).format(lastUpdated.value)
})

function ageMinutes(value) {
  const time = toTime(value)
  return time ? Math.max(0, Math.floor((now.value.getTime() - time) / 60000)) : 0
}

function ageText(value) {
  const minutes = ageMinutes(value)
  if (!toTime(value)) return '等待时长待刷新'
  if (minutes < 1) return '不到 1 分钟'
  if (minutes < 60) return `${minutes} 分钟`
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  if (hours < 24) return rest ? `${hours} 小时 ${rest} 分钟` : `${hours} 小时`
  const days = Math.floor(hours / 24)
  return hours % 24 ? `${days} 天 ${hours % 24} 小时` : `${days} 天`
}

function oldestText(prefix, item, timeField, fallback) {
  if (!item) return fallback
  const who = item.patientName || item.requestNo || '最早记录'
  return `${prefix}：${who} · 已等待 ${ageText(item[timeField])}`
}

const allTasks = computed(() => {
  const tasks = []
  if (store.hasPerm('exam:execute') && ready.examWaiting) {
    tasks.push({
      key: 'exam',
      order: 5,
      title: '处理待检查项目',
      actionTitle: '现在开始检查并录入报告',
      listTitle: '处理待检查项目',
      count: data.exam.waiting,
      unit: '张',
      oldestAt: data.exam.oldest?.order?.orderedTime,
      description: data.exam.oldest
        ? `最早待检查：${data.exam.oldest.patientName} · 已等待 ${ageText(data.exam.oldest.order.orderedTime)}`
        : '待检查队列已清空',
      path: '/exam/workbench',
      action: '进入检查工作台'
    })
  }
  if (store.hasPerm('clinic:view') && ready.registrationQueue) {
    tasks.push({
      key: 'waiting',
      order: 10,
      title: '接诊候诊患者',
      actionTitle: '现在先接诊候诊患者',
      listTitle: '接诊候诊患者',
      count: data.registration.activeWaiting,
      unit: '人',
      oldestAt: data.registration.oldest?.regTime,
      description: oldestText('最早候诊', data.registration.oldest, 'regTime', '候诊队列已清空'),
      path: '/clinic/queue',
      action: '开始接诊队列'
    })
  }
  if (store.hasPerm('charge:view') && ready.chargePending) {
    tasks.push({
      key: 'charge',
      order: 20,
      title: '完成待收费处方',
      actionTitle: '现在先完成待收费处方',
      listTitle: '完成待收费处方',
      count: data.charge.pending,
      unit: '张',
      oldestAt: data.charge.oldestPending?.createTime,
      description: oldestText('最早待收费', data.charge.oldestPending, 'createTime', '待收费处方已清空'),
      path: '/charge?tab=pending',
      action: '打开收费台'
    })
  }
  if (store.hasPerm('pharmacy:view') && ready.pharmacyPending) {
    tasks.push({
      key: 'dispense',
      order: 30,
      title: '完成待发药处方',
      actionTitle: '现在先完成待发药处方',
      listTitle: '完成待发药处方',
      count: data.pharmacy.pending,
      unit: '张',
      oldestAt: data.pharmacy.oldest?.createTime,
      description: oldestText('最早待发药', data.pharmacy.oldest, 'createTime', '待发药处方已清空'),
      path: '/pharmacy/dispense',
      action: '打开发药台'
    })
  }
  if (store.hasPerm('charge:view') && ready.refundReviews) {
    tasks.push({
      key: 'refunds',
      order: 40,
      title: '审核退费申请',
      actionTitle: '现在先审核退费申请',
      listTitle: '审核退费申请',
      count: data.charge.pendingRefunds,
      unit: '笔',
      oldestAt: data.charge.oldestRefund?.applyTime,
      description: oldestText('最早退费申请', data.charge.oldestRefund, 'applyTime', '退费审核已清空'),
      path: '/charge?tab=refunds',
      action: '审核退费'
    })
  }
  if (store.hasPerm('stock:view') && ready.stockAlerts) {
    tasks.push({
      key: 'stock',
      order: 50,
      title: '处理库存预警',
      actionTitle: '现在先处理库存预警',
      listTitle: '处理库存预警',
      count: data.pharmacy.lowStock,
      unit: '种',
      oldestAt: null,
      description: data.pharmacy.lowStock
        ? '药品库存低于预警值，发药前先核对可用批次'
        : '库存预警已清空',
      path: '/pharmacy/stock',
      action: '查看库存预警'
    })
  }
  return tasks.sort((a, b) => a.order - b.order)
})

const pendingTasks = computed(() => allTasks.value.filter((task) => task.count > 0))
const hasAnyData = computed(() => Object.values(ready).some(Boolean))

const adminPrimary = computed(() => {
  const tasks = pendingTasks.value
  if (!tasks.length) return null
  const aged = tasks.filter((task) => ageMinutes(task.oldestAt) > 0)
  if (aged.length) {
    const task = [...aged].sort((a, b) => {
      const age = ageMinutes(b.oldestAt) - ageMinutes(a.oldestAt)
      return age || b.count - a.count
    })[0]
    return {
      task,
      reason: `等待最久：已等待 ${ageText(task.oldestAt)}`
    }
  }
  const task = [...tasks].sort((a, b) => b.count - a.count)[0]
  return {
    task,
    reason: `积压最多：当前 ${task.count} ${task.unit}`
  }
})

const primaryDecision = computed(() => {
  const role = store.user?.roleCode
  if (role === 'admin') return adminPrimary.value

  const priority = {
    doctor: ['waiting'],
    cashier: ['charge', 'refunds'],
    pharmacist: ['dispense', 'stock'],
    examiner: ['exam']
  }[role] || []
  const task = priority
    .map((key) => pendingTasks.value.find((item) => item.key === key))
    .find(Boolean)
  if (!task) return null

  const previousCleared = pendingTasks.value.some((item) =>
    priority.indexOf(item.key) < priority.indexOf(task.key)
  )
  const reasons = {
    waiting: '候诊队列优先',
    charge: previousCleared ? '待收费已清空，接着审核退费' : '待收费优先',
    dispense: '待发药优先',
    refunds: '候诊和待收费已清空，接着审核退费',
    stock: '待发药已清空，先处理库存预警'
    ,exam: '待检查队列优先'
  }
  return {
    task,
    reason: reasons[task.key] || '本岗位优先事项'
  }
})

const primaryTask = computed(() => primaryDecision.value?.task || null)
const primaryReason = computed(() => primaryDecision.value?.reason || '')

const orderedPendingTasks = computed(() => {
  if (!primaryTask.value) return []
  const rest = pendingTasks.value.filter((task) => task.key !== primaryTask.value.key)
  const role = store.user?.roleCode
  if (role === 'admin') {
    rest.sort((a, b) => {
      const age = ageMinutes(b.oldestAt) - ageMinutes(a.oldestAt)
      return age || b.count - a.count || a.order - b.order
    })
  } else {
    const priority = {
      doctor: ['waiting'],
      cashier: ['charge', 'refunds'],
      pharmacist: ['dispense', 'stock']
    }[role] || []
    rest.sort((a, b) => priority.indexOf(a.key) - priority.indexOf(b.key))
  }
  return [primaryTask.value, ...rest]
})

const singleTaskOverview = computed(() => {
  const items = []
  if (ready.examWaiting) {
    items.push({ label: '待检查', value: `${data.exam.waiting} 张` })
    items.push({ label: '未缴费', value: `${data.exam.unpaid} 张` })
    items.push({ label: '今日已出报告', value: `${data.exam.reported} 张` })
  }
  if (ready.registrationQueue) items.push({ label: '候诊队列', value: `${data.registration.activeWaiting} 人` })
  if (ready.chargePending) items.push({ label: '待收费处方', value: `${data.charge.pending} 张` })
  if (ready.refundReviews) items.push({ label: '待审核退费', value: `${data.charge.pendingRefunds} 笔` })
  if (ready.pharmacyPending) items.push({ label: '待发药处方', value: `${data.pharmacy.pending} 张` })
  if (ready.stockAlerts) items.push({ label: '库存预警', value: `${data.pharmacy.lowStock} 种` })
  return items
})

const roleShortcuts = computed(() => {
  const role = store.user?.roleCode
  const candidates = {
    doctor: [
      { label: '查看候诊队列', path: '/clinic/queue', permission: 'clinic:view' },
      { label: '查看今日排班', path: '/schedule', permission: 'schedule:view' }
    ],
    cashier: [
      { label: '现场挂号', path: '/registration', permission: 'reg:add' },
      { label: '打开收费台', path: '/charge', permission: 'charge:view' }
    ],
    pharmacist: [
      { label: '发药队列', path: '/pharmacy/dispense', permission: 'pharmacy:view' },
      { label: '库存管理', path: '/pharmacy/stock', permission: 'stock:view' }
    ],
    admin: [
      { label: '挂号台', path: '/registration', permission: 'reg:view' },
      { label: '统计报表', path: '/report', permission: 'report:view' }
    ],
    examiner: [
      { label: '进入检查工作台', path: '/exam/workbench', permission: 'exam:execute' }
    ]
  }[role] || []
  return candidates.filter((item) => store.hasPerm(item.permission))
})

const pharmacistStockAlert = computed(() => {
  return store.user?.roleCode === 'pharmacist' &&
    ready.stockAlerts &&
    data.pharmacy.lowStock > 0
})
</script>

<template>
  <div class="dashboard">
    <header class="dashboard-meta">
      <span>{{ todayLabel }} · {{ store.roleName || '当前岗位' }}</span>
      <div class="meta-actions">
        <small aria-live="polite">最近更新 {{ updatedTime }} · 每 5 分钟自动更新</small>
        <button
          type="button"
          class="refresh-button"
          :disabled="loading || refreshing"
          aria-label="立即刷新工作台"
          @click="loadDashboard(true)"
        >
          <svg :class="{ spinning: refreshing }" viewBox="0 0 20 20" aria-hidden="true">
            <path d="M16.2 7.2A6.8 6.8 0 1 0 16.7 12" />
            <path d="M16.2 3.8v3.6h-3.6" />
          </svg>
          <span>{{ refreshing ? '更新中' : '刷新' }}</span>
        </button>
      </div>
    </header>

    <div v-if="failedLabels.length" class="data-note" role="status">
      <strong>部分数据未更新</strong>
      <span>{{ failedLabels.join('、') }}未更新，页面保留上次成功结果，不会把失败显示为 0。</span>
    </div>

    <div v-if="loading" class="loading-grid" aria-label="正在加载工作台">
      <div class="skeleton-card primary-skeleton" />
      <div class="skeleton-card list-skeleton" />
    </div>

    <template v-else-if="hasAnyData">
      <section v-if="store.user?.roleCode === 'examiner'" class="examiner-metrics">
        <article><span>待检查</span><strong>{{ data.exam.waiting }}</strong><small>当前可录入结果</small></article>
        <article><span>未缴费</span><strong>{{ data.exam.unpaid }}</strong><small>等待患者或窗口缴费</small></article>
        <article><span>今日已出报告</span><strong>{{ data.exam.reported }}</strong><small>已完成检查报告</small></article>
      </section>
      <div class="decision-grid">
      <section class="primary-card" :class="{ 'is-clear': !primaryTask }">
        <template v-if="primaryTask">
          <span class="primary-kicker">第一优先</span>
          <h2>{{ primaryTask.actionTitle }}</h2>
          <div class="primary-count">
            <strong>{{ primaryTask.count }}</strong>
            <span>{{ primaryTask.unit }}</span>
          </div>
          <p class="oldest-copy">{{ primaryTask.description }}</p>
          <p class="decision-reason">{{ primaryReason }}</p>
          <RouterLink :to="primaryTask.path" class="primary-action">
            <span>{{ primaryTask.action }}</span>
            <span aria-hidden="true">→</span>
          </RouterLink>

          <div v-if="pharmacistStockAlert" class="stock-alert">
            <div>
              <strong>发药前先核对库存</strong>
              <span>{{ data.pharmacy.lowStock }} 种药品低于预警值，可能影响后续处方发药。</span>
            </div>
            <RouterLink to="/pharmacy/stock">查看库存预警 →</RouterLink>
          </div>
        </template>

        <template v-else>
          <span class="primary-kicker">待办已清空</span>
          <h2>当前没有待处理任务</h2>
          <p class="empty-copy">从本岗位常用入口继续工作。</p>
          <div v-if="roleShortcuts.length" class="shortcut-list">
            <RouterLink
              v-for="(item, index) in roleShortcuts"
              :key="item.path"
              :to="item.path"
              :class="index === 0 ? 'primary-action' : 'secondary-action'"
            >
              <span>{{ item.label }}</span>
              <span aria-hidden="true">→</span>
            </RouterLink>
          </div>
          <p v-else class="empty-copy">当前账号没有可进入的本岗位快捷入口。</p>
        </template>
      </section>

      <section class="todo-panel" aria-labelledby="todo-title">
        <div class="panel-heading">
          <div>
            <span>待办</span>
            <h2 id="todo-title">{{ pendingTasks.length > 1 ? '处理顺序' : '快捷入口与概览' }}</h2>
            <p v-if="pendingTasks.length > 1" class="sort-note">
              {{ store.user?.roleCode === 'admin' ? '按等待时长与积压量排序' : '按本岗位处理优先级排序' }}
            </p>
          </div>
          <strong>{{ pendingTasks.length }} 项</strong>
        </div>

        <ol v-if="pendingTasks.length > 1" class="task-list">
          <li v-for="(task, index) in orderedPendingTasks" :key="task.key">
            <RouterLink :to="task.path" class="task-row">
              <span class="task-index">{{ String(index + 1).padStart(2, '0') }}</span>
              <span class="task-main">
                <strong>{{ task.listTitle }}</strong>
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

        <div v-else-if="pendingTasks.length === 1" class="single-task-panel">
          <div class="single-shortcuts">
            <RouterLink
              v-for="item in roleShortcuts"
              :key="item.path"
              :to="item.path"
              class="secondary-action"
            >
              <span>{{ item.label }}</span>
              <span aria-hidden="true">→</span>
            </RouterLink>
          </div>
          <div v-if="singleTaskOverview.length" class="single-overview">
            <span>当前概览</span>
            <dl>
              <div v-for="item in singleTaskOverview" :key="item.label">
                <dt>{{ item.label }}</dt>
                <dd>{{ item.value }}</dd>
              </div>
            </dl>
          </div>
        </div>

        <div v-else class="todo-empty">
          <span aria-hidden="true">✓</span>
          <strong>本岗位待办已清空</strong>
          <p>新任务出现后会按优先级显示。</p>
        </div>
      </section>
      </div>
    </template>

    <section v-else class="unavailable-panel">
      <h2>暂时无法读取工作台数据</h2>
      <p>当前账号没有可读取的待办数据，或接口暂时不可用。</p>
      <button type="button" class="secondary-action button-reset" @click="loadDashboard">重新读取</button>
    </section>
  </div>
</template>

<style scoped>
.dashboard {
  display: grid;
  gap: 16px;
  max-width: 1440px;
  margin: 0 auto;
}

.dashboard-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.examiner-metrics {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.examiner-metrics article {
  display: grid;
  gap: 4px;
  padding: 16px 18px;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
}

.examiner-metrics span,
.examiner-metrics small {
  color: var(--ink-secondary);
  font-size: 13px;
}

.examiner-metrics strong {
  color: var(--accent);
  font-size: 30px;
  font-variant-numeric: tabular-nums;
}

@media (max-width: 680px) {
  .examiner-metrics {
    grid-template-columns: 1fr;
  }
}

.meta-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.meta-actions small {
  color: var(--ink-muted);
  font-size: 12px;
}

.refresh-button,
.primary-action,
.secondary-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 40px;
  padding: 0 14px;
  border-radius: 9px;
  font: inherit;
  font-size: 13px;
  font-weight: 680;
  text-decoration: none;
  cursor: pointer;
  transition: transform 0.15s ease, background-color 0.15s ease, border-color 0.15s ease;
}

.refresh-button {
  color: var(--ink-secondary);
  background: var(--bg-surface);
  border: 1px solid var(--line-strong);
}

.refresh-button:hover:not(:disabled) {
  color: var(--accent);
  background: var(--bg-accent-soft);
  border-color: #93b9b2;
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
  gap: 10px;
  padding: 12px 14px;
  color: #6e431e;
  background: #fff6e9;
  border: 1px solid #e4c7a5;
  border-radius: 10px;
  font-size: 13px;
  line-height: 1.5;
}

.data-note strong {
  flex: 0 0 auto;
}

.decision-grid {
  display: grid;
  grid-template-columns: minmax(360px, 0.92fr) minmax(440px, 1.08fr);
  gap: 16px;
  align-items: start;
}

.primary-card {
  display: flex;
  min-height: 300px;
  flex-direction: column;
  align-items: flex-start;
  padding: 24px 28px;
  color: #f7fbf9;
  background: #173f3a;
  border-radius: 14px;
  box-shadow: 0 8px 20px rgba(23, 63, 58, 0.12);
}

.primary-kicker {
  padding: 4px 9px;
  color: #173f3a;
  background: #aad9cf;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 750;
}

.primary-card h2 {
  max-width: 420px;
  margin: 18px 0 0;
  overflow-wrap: anywhere;
  font-family: var(--el-font-family);
  font-size: clamp(25px, 2.7vw, 34px);
  font-weight: 700;
  letter-spacing: -0.025em;
  line-height: 1.25;
}

.primary-count {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-top: 6px;
}

.primary-count strong {
  color: #b6dfd6;
  font-size: clamp(58px, 6.4vw, 72px);
  font-variant-numeric: tabular-nums;
  font-weight: 720;
  letter-spacing: -0.05em;
  line-height: 1;
}

.primary-count span {
  color: #d5e6e2;
  font-size: 14px;
  font-weight: 650;
}

.oldest-copy,
.decision-reason,
.empty-copy {
  margin: 12px 0 0;
  color: #bed4d0;
  font-size: 14px;
  line-height: 1.55;
}

.decision-reason {
  margin-top: 8px;
  color: #d7e7e4;
  font-size: 13px;
}

.primary-action {
  color: #173f3a;
  background: #fffdf8;
  border: 1px solid #fffdf8;
}

.primary-action:hover {
  background: #eef5f2;
  border-color: #eef5f2;
  transform: translateY(-1px);
}

.primary-card > .primary-action {
  margin-top: 20px;
}

.secondary-action {
  color: var(--accent);
  background: transparent;
  border: 1px solid #99bab5;
}

.secondary-action:hover {
  background: var(--bg-accent-soft);
  border-color: var(--accent);
  transform: translateY(-1px);
}

.stock-alert {
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 14px;
  padding: 11px 12px;
  color: #74441b;
  background: #fff2df;
  border: 1px solid #e7bd8d;
  border-radius: 9px;
}

.stock-alert div {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
}

.stock-alert strong {
  font-size: 13px;
}

.stock-alert span {
  color: #6b4a2c;
  font-size: 12px;
}

.stock-alert a {
  flex: 0 0 auto;
  min-height: 40px;
  color: #7d4318;
  font-size: 13px;
  font-weight: 700;
  line-height: 40px;
  text-decoration: none;
}

.primary-card.is-clear {
  background: #f8faf9;
  border: 1px solid var(--line-hairline);
  color: var(--ink-primary);
  box-shadow: none;
}

.is-clear .primary-kicker {
  color: #12633f;
  background: #e6f2eb;
}

.is-clear h2 {
  color: var(--ink-primary);
}

.is-clear .empty-copy {
  color: var(--ink-secondary);
}

.shortcut-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 24px;
}

.is-clear .secondary-action {
  color: var(--accent);
  background: #fff;
  border-color: #9abcb6;
}

.is-clear .primary-action {
  color: #fff;
  background: var(--accent);
  border-color: var(--accent);
}

.is-clear .primary-action:hover {
  background: var(--accent-hover);
  border-color: var(--accent-hover);
}

.todo-panel {
  min-height: 390px;
  padding: 24px;
  background: var(--bg-surface);
  border: 1px solid var(--line-hairline);
  border-radius: 14px;
  box-shadow: var(--shadow-card);
}

.panel-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.panel-heading span {
  color: var(--accent);
  font-size: 12px;
  font-weight: 750;
  letter-spacing: 0.08em;
}

.panel-heading h2 {
  margin: 4px 0 0;
  color: var(--ink-primary);
  font-family: var(--el-font-family);
  font-size: 21px;
  font-weight: 700;
}

.panel-heading > strong {
  padding: 5px 9px;
  color: var(--ink-secondary);
  background: var(--bg-subtle);
  border-radius: 999px;
  font-size: 12px;
}

.sort-note {
  margin: 4px 0 0;
  color: var(--ink-secondary);
  font-size: 13px;
}

.single-task-panel {
  display: grid;
  gap: 20px;
  margin-top: 18px;
}

.single-shortcuts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.single-overview {
  padding-top: 16px;
  border-top: 1px solid var(--line-hairline);
}

.single-overview > span {
  color: var(--ink-secondary);
  font-size: 13px;
  font-weight: 650;
}

.single-overview dl {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(110px, 1fr));
  gap: 8px;
  margin: 10px 0 0;
}

.single-overview dl div {
  padding: 10px 12px;
  background: var(--bg-page);
  border-radius: 9px;
}

.single-overview dt {
  color: var(--ink-secondary);
  font-size: 12px;
}

.single-overview dd {
  margin: 4px 0 0;
  color: var(--ink-primary);
  font-size: 15px;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
}

.task-list {
  display: grid;
  gap: 4px;
  margin: 16px 0 0;
  padding: 0;
  list-style: none;
}

.task-row {
  display: grid;
  grid-template-columns: 32px minmax(0, 1fr) auto 20px;
  gap: 10px;
  align-items: center;
  min-height: 66px;
  padding: 8px 10px;
  color: inherit;
  border-radius: 10px;
  text-decoration: none;
  transition: background-color 0.15s ease, transform 0.15s ease;
}

.task-row:hover {
  background: #f3f7f5;
  transform: translateX(2px);
}

.task-index {
  color: var(--accent);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  font-weight: 750;
}

.task-main,
.task-count {
  display: flex;
  min-width: 0;
  flex-direction: column;
}

.task-main strong {
  overflow-wrap: anywhere;
  color: var(--ink-primary);
  font-size: 14px;
  font-weight: 680;
}

.task-main small {
  margin-top: 4px;
  color: var(--ink-secondary);
  font-size: 13px;
  line-height: 1.4;
}

.task-count {
  align-items: flex-end;
}

.task-count strong {
  color: var(--ink-primary);
  font-size: 23px;
  font-variant-numeric: tabular-nums;
  line-height: 1;
}

.task-count small {
  margin-top: 3px;
  color: var(--ink-secondary);
  font-size: 12px;
}

.task-arrow {
  color: var(--accent);
  font-size: 17px;
}

.todo-empty {
  display: flex;
  min-height: 270px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: var(--ink-secondary);
  text-align: center;
}

.todo-empty span {
  display: grid;
  width: 44px;
  height: 44px;
  color: #16794f;
  background: #e6f2eb;
  border-radius: 50%;
  font-size: 20px;
  place-items: center;
}

.todo-empty strong {
  margin-top: 12px;
  color: var(--ink-primary);
  font-size: 15px;
}

.todo-empty p {
  margin: 5px 0 0;
  font-size: 13px;
}

.loading-grid {
  display: grid;
  grid-template-columns: minmax(360px, 0.92fr) minmax(440px, 1.08fr);
  gap: 16px;
}

.skeleton-card {
  min-height: 390px;
  background: #e9eeec;
  border-radius: 14px;
  animation: pulse 1.2s ease-in-out infinite alternate;
}

.skeleton-card.list-skeleton {
  background: #f0f3f1;
}

.unavailable-panel {
  padding: 48px 24px;
  background: var(--bg-surface);
  border: 1px solid var(--line-hairline);
  border-radius: 14px;
  text-align: center;
}

.unavailable-panel h2 {
  margin: 0;
  color: var(--ink-primary);
  font-size: 22px;
}

.unavailable-panel p {
  margin: 8px 0 18px;
  color: var(--ink-secondary);
  font-size: 14px;
}

.button-reset {
  margin-top: 16px;
}

.dashboard a:focus-visible,
.dashboard button:focus-visible {
  outline: 3px solid rgba(15, 118, 110, 0.32);
  outline-offset: 2px;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

@keyframes pulse {
  to { opacity: 0.48; }
}

@media (max-width: 980px) {
  .decision-grid,
  .loading-grid {
    grid-template-columns: 1fr;
  }

  .primary-card,
  .todo-panel {
    min-height: 320px;
  }
}

@media (max-width: 680px) {
  .dashboard-meta {
    align-items: flex-start;
    flex-direction: column;
  }

  .meta-actions {
    width: 100%;
    justify-content: space-between;
  }

  .primary-card,
  .todo-panel {
    padding: 20px;
  }

  .primary-card {
    min-height: 360px;
  }

  .task-row {
    grid-template-columns: 27px minmax(0, 1fr) auto;
  }

  .task-arrow {
    display: none;
  }

  .stock-alert {
    align-items: flex-start;
    flex-direction: column;
  }

  .shortcut-list {
    width: 100%;
    flex-direction: column;
  }

  .shortcut-list > a {
    width: 100%;
    min-height: 44px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .spinning,
  .skeleton-card {
    animation: none;
  }

  .refresh-button,
  .primary-action,
  .secondary-action,
  .task-row {
    transition: none;
  }
}
</style>
