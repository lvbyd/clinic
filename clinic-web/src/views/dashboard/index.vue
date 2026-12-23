<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { dashboardApi } from '../../api/dashboard'
import { useUserStore } from '../../store/user'

const ROLE_CARDS = {
  admin: [
    ['admin-registrations-today', '今日挂号量'],
    ['admin-revenue-today', '今日营收'],
    ['admin-exceptions', '待处理异常'],
    ['admin-departments', '科室数量'],
    ['admin-employees', '在职职工数量'],
    ['admin-visit-trend', '近 7 天就诊趋势']
  ],
  doctor: [
    ['doctor-waiting', '待接诊（今日及已签到）'],
    ['doctor-in-progress', '接诊中'],
    ['doctor-no-show', '爽约未到'],
    ['doctor-report-reminders', '报告已出待查看'],
    ['doctor-followups-today', '今日复诊安排'],
    ['doctor-schedule', '我的排班']
  ],
  examiner: [
    ['examiner-waiting', '待检查'],
    ['examiner-reported-today', '今日已出报告'],
    ['examiner-overdue', '超时未出报告']
  ],
  pharmacist: [
    ['pharmacist-dispense-pending', '待发药'],
    ['pharmacist-stock-alerts', '库存预警'],
    ['pharmacist-dispensed-today', '今日已发药']
  ],
  cashier: [
    ['cashier-pending-registration', '待收挂号费'],
    ['cashier-pending-exam', '待收费检查'],
    ['cashier-pending-prescription', '待收费药品'],
    ['cashier-collected-today', '今日已收费'],
    ['cashier-refunds-pending', '待退费'],
    ['registrar-checkin-pending', '今日待签到'],
    ['registrar-tight-departments', '号源紧张时段'],
    ['registrar-cancellations-pending', '退号待处理']
  ]
}

const AUTO_REFRESH_MS = 5 * 60 * 1000
const store = useUserStore()
const refreshing = ref(false)
const lastUpdated = ref(null)
const cards = reactive((ROLE_CARDS[store.user?.roleCode] || []).map(([key, title]) => ({
  key,
  title,
  loading: true,
  data: null,
  error: ''
})))

const todayLabel = computed(() => new Intl.DateTimeFormat('zh-CN', {
  month: 'long', day: 'numeric', weekday: 'long'
}).format(new Date()))
const updatedTime = computed(() => lastUpdated.value
  ? new Intl.DateTimeFormat('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false }).format(lastUpdated.value)
  : '尚未更新')

async function loadCard(card) {
  card.loading = true
  card.error = ''
  try {
    const firstLoad = !card.data
    card.data = await dashboardApi.card(card.key, {
      pageError: firstLoad,
      silent: !firstLoad
    })
    lastUpdated.value = new Date()
  } catch (error) {
    card.error = error?.message || '数据读取失败'
  } finally {
    card.loading = false
  }
}

async function refreshAll() {
  if (refreshing.value) return
  refreshing.value = true
  try {
    await Promise.allSettled(cards.map(card => loadCard(card)))
  } finally {
    refreshing.value = false
  }
}

function trendPoints(trend = []) {
  if (!trend.length) return ''
  const values = trend.map(item => Number(item.value || 0))
  const max = Math.max(1, ...values)
  return trend.map((item, index) => {
    const x = trend.length === 1 ? 90 : 8 + index * (164 / (trend.length - 1))
    const y = 46 - (Number(item.value || 0) / max) * 34
    return `${x},${y}`
  }).join(' ')
}

let timer
function refreshWhenVisible() {
  if (document.visibilityState === 'visible') refreshAll()
}

onMounted(() => {
  refreshAll()
  timer = window.setInterval(() => {
    if (document.visibilityState === 'visible') refreshAll()
  }, AUTO_REFRESH_MS)
  document.addEventListener('visibilitychange', refreshWhenVisible)
})

onBeforeUnmount(() => {
  window.clearInterval(timer)
  document.removeEventListener('visibilitychange', refreshWhenVisible)
})
</script>

<template>
  <div class="dashboard">
    <header class="dashboard-heading">
      <div>
        <span>{{ todayLabel }} · {{ store.roleName || '当前岗位' }}</span>
        <h1>我现在要处理什么</h1>
        <p>每张卡片使用独立查询；某一项失败时只重试该项。</p>
      </div>
      <div class="refresh-area">
        <small aria-live="polite">最近更新 {{ updatedTime }} · 每 5 分钟自动刷新</small>
        <button type="button" :disabled="refreshing" @click="refreshAll">
          {{ refreshing ? '刷新中…' : '刷新全部' }}
        </button>
      </div>
    </header>

    <div v-if="!cards.length" class="no-role-cards">
      <strong>当前角色暂无工作台待办</strong>
      <p>权限调整后刷新登录即可看到本岗位的工作卡片。</p>
    </div>

    <section v-else class="card-grid" aria-label="岗位待办与运营概览">
      <template v-for="card in cards" :key="card.key">
        <article v-if="card.loading && !card.data" class="metric-card skeleton" aria-label="正在加载">
          <span class="skeleton-line short" />
          <span class="skeleton-line value" />
          <span class="skeleton-line" />
        </article>

        <article v-else-if="card.error" class="metric-card failed">
          <span class="metric-title">{{ card.data?.title || card.title }}</span>
          <div class="failure-copy">
            <strong>这一项暂时读取失败</strong>
            <span>其他卡片不受影响。</span>
          </div>
          <button type="button" @click="loadCard(card)">重试</button>
        </article>

        <RouterLink
          v-else
          :to="card.data.path"
          class="metric-card"
          :class="[`tone-${card.data.tone}`, { 'is-empty': card.data.empty }]"
          :aria-label="`${card.data.title}，${card.data.value}${card.data.unit || ''}，${card.data.subtitle}`"
        >
          <div class="metric-top">
            <span class="metric-title">{{ card.data.title }}</span>
            <span class="metric-arrow" aria-hidden="true">→</span>
          </div>
          <div class="metric-value">
            <strong>{{ card.data.value }}</strong>
            <small v-if="card.data.unit && !String(card.data.value).startsWith('¥')">{{ card.data.unit }}</small>
          </div>
          <p>{{ card.data.subtitle }}</p>

          <div v-if="card.data.trend?.length" class="trend-chart" aria-label="近 7 天就诊趋势小图">
            <svg viewBox="0 0 180 52" role="img">
              <polyline :points="trendPoints(card.data.trend)" />
              <circle
                v-for="(point, index) in card.data.trend"
                :key="point.label"
                :cx="card.data.trend.length === 1 ? 90 : 8 + index * (164 / (card.data.trend.length - 1))"
                :cy="46 - (Number(point.value || 0) / Math.max(1, ...card.data.trend.map(item => Number(item.value || 0)))) * 34"
                r="2.6"
              />
            </svg>
            <div>
              <span v-for="point in card.data.trend" :key="point.label">{{ point.label }}</span>
            </div>
          </div>

          <div v-if="card.data.breakdown?.length" class="breakdown">
            <span v-for="item in card.data.breakdown" :key="item.label">
              {{ item.label }} <b>{{ item.count }}</b>
            </span>
          </div>
        </RouterLink>
      </template>
    </section>
  </div>
</template>

<style scoped>
.dashboard { display: grid; gap: 18px; padding-bottom: 28px; }
.dashboard-heading { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; padding: 4px 2px; }
.dashboard-heading span { color: #2d67ad; font-size: 13px; font-weight: 700; }
.dashboard-heading h1 { margin: 5px 0 0; color: #17253a; font-size: clamp(25px, 3vw, 34px); font-weight: 760; letter-spacing: -.03em; }
.dashboard-heading p { margin: 7px 0 0; color: #66768a; font-size: 14px; }
.refresh-area { display: flex; align-items: center; gap: 10px; color: #6c7b8f; font-size: 12px; }
.refresh-area button { min-height: 38px; padding: 0 14px; color: #215eae; cursor: pointer; background: #fff; border: 1px solid #9cbce8; border-radius: 9px; font: inherit; font-weight: 700; }
.refresh-area button:disabled { cursor: wait; opacity: .65; }
.card-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; }
.metric-card { position: relative; display: flex; min-height: 190px; flex-direction: column; padding: 18px; color: #1b2b41; text-align: left; text-decoration: none; background: #fff; border: 1px solid #dbe5f1; border-radius: 15px; box-shadow: 0 5px 18px rgba(31, 72, 129, .06); transition: transform .16s ease, border-color .16s ease, box-shadow .16s ease; }
a.metric-card:hover, a.metric-card:focus-visible { border-color: #5e91df; box-shadow: 0 10px 25px rgba(31, 91, 170, .14); outline: none; transform: translateY(-2px); }
.metric-top { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.metric-title { color: #516279; font-size: 14px; font-weight: 690; }
.metric-arrow { color: #2c6fc7; font-size: 18px; }
.metric-value { display: flex; align-items: baseline; gap: 6px; margin-top: 16px; }
.metric-value strong { color: #172a44; font-size: 34px; font-variant-numeric: tabular-nums; letter-spacing: -.035em; line-height: 1; }
.metric-value small { color: #66768a; font-size: 13px; font-weight: 600; }
.metric-card p { margin: 10px 0 0; color: #68798e; font-size: 13px; line-height: 1.5; }
.metric-card.tone-warning { border-top: 3px solid #e4a236; }
.metric-card.tone-danger { border-top: 3px solid #d95c4d; }
.metric-card.tone-success { border-top: 3px solid #45a275; }
.metric-card.tone-info { border-top: 3px solid #4b87d8; }
.metric-card.is-empty { background: #fbfdff; }
.metric-card.is-empty .metric-value strong { color: #698097; }
.breakdown { display: flex; flex-wrap: wrap; gap: 6px; margin-top: auto; padding-top: 12px; }
.breakdown span { padding: 4px 7px; color: #53657b; background: #edf3fa; border-radius: 999px; font-size: 11px; }
.breakdown b { color: #234f88; }
.trend-chart { margin-top: auto; padding-top: 10px; }
.trend-chart svg { display: block; width: 100%; height: 52px; overflow: visible; }
.trend-chart polyline { fill: none; stroke: #2d70cc; stroke-linecap: round; stroke-linejoin: round; stroke-width: 2.5; }
.trend-chart circle { fill: #fff; stroke: #2d70cc; stroke-width: 2; }
.trend-chart div { display: flex; justify-content: space-between; color: #7b899b; font-size: 9px; }
.skeleton { background: #edf1f6; animation: pulse 1.1s ease-in-out infinite alternate; }
.skeleton-line { display: block; width: 70%; height: 13px; margin-top: 13px; background: #dbe3ed; border-radius: 6px; }
.skeleton-line.short { width: 38%; margin-top: 0; }
.skeleton-line.value { width: 48%; height: 34px; }
.failed { border-color: #e4b8b3; background: #fff8f7; }
.failure-copy { display: flex; flex: 1; flex-direction: column; justify-content: center; gap: 4px; }
.failure-copy strong { color: #94372f; }
.failure-copy span { color: #7c6865; font-size: 13px; }
.failed button { align-self: flex-start; min-height: 36px; padding: 0 14px; color: #fff; cursor: pointer; background: #b54940; border: 0; border-radius: 8px; font: inherit; }
.no-role-cards { padding: 48px 24px; text-align: center; background: #fff; border: 1px solid #dbe5f1; border-radius: 14px; }
.no-role-cards strong { color: #26384f; font-size: 18px; }
.no-role-cards p { margin: 7px 0 0; color: #718096; }
@keyframes pulse { to { opacity: .55; } }
@media (max-width: 1050px) { .card-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 680px) {
  .dashboard-heading, .refresh-area { align-items: flex-start; flex-direction: column; }
  .card-grid { grid-template-columns: 1fr; }
  .metric-card { min-height: 165px; }
}
</style>
