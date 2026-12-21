<script setup>
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { patientApi } from '../../api/patient'
import { useUserStore } from '../../store/user'
import serviceHallPhoto from '../../assets/illustrations/home-hero.webp'
import healthManagementPhoto from '../../assets/illustrations/health-management.webp'
import aiIllustration from '../../assets/illustrations/ai-assistant.webp'
import bookingIcon from '../../assets/images/patient/booking.svg'
import appointmentsIcon from '../../assets/images/patient/appointments.svg'
import prescriptionIcon from '../../assets/images/patient/prescription.svg'
import paymentIcon from '../../assets/images/patient/payment.svg'
import { experienceApi } from '../../api/experience'
import ArticlePreviewDialog from '../../components/ArticlePreviewDialog.vue'
import { assignArticleCovers } from '../../utils/articleCover'
import { formatVisitTime } from '../../utils/schedule'

const store = useUserStore()
const summary = ref(null)
const recent = ref(null)
const summaryLoading = ref(true)
const recentLoading = ref(true)
const summaryError = ref('')
const recentError = ref('')
const articles = ref([])
const recommendedDoctors = ref([])
const selectedArticle = ref(null)
const articleDialogVisible = ref(false)
const articleCards = computed(() => assignArticleCovers(articles.value))

const REG_STATUS = {
  1: { text: '待接诊', tone: 'pending' },
  2: { text: '接诊中', tone: 'pending' },
  3: { text: '接诊中', tone: 'pending' },
  8: { text: '接诊中', tone: 'pending' },
  4: { text: '已完成', tone: 'success' },
  5: { text: '已退号', tone: 'neutral' },
  6: { text: '已退费', tone: 'neutral' }
}

function localDateKey(date = new Date()) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

const todayKey = localDateKey()
const todayLabel = new Intl.DateTimeFormat('zh-CN', {
  month: 'long',
  day: 'numeric',
  weekday: 'long'
}).format(new Date())

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 11) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

function displayName(name) {
  const value = String(name || '朋友').trim()
  return value.length > 16 ? `${value.slice(0, 15)}…` : value
}

async function loadSummary() {
  summaryLoading.value = true
  summaryError.value = ''
  try {
    const result = await patientApi.summary()
    if (!result || typeof result !== 'object' || !('pendingChargeCount' in result)) {
      throw new Error('摘要数据为空')
    }
    summary.value = result
  } catch {
    summary.value = null
    summaryError.value = '暂时无法读取待办摘要，请重试。'
  } finally {
    summaryLoading.value = false
  }
}

async function loadRecent() {
  recentLoading.value = true
  recentError.value = ''
  try {
    const page = await patientApi.registrations({ page: 1, size: 1 })
    recent.value = page?.records?.[0] || null
  } catch {
    recent.value = null
    recentError.value = '最近挂号暂时无法读取，请重试。'
  } finally {
    recentLoading.value = false
  }
}

async function loadArticles() {
  try { articles.value = (await experienceApi.articles()).slice(0, 3) } catch { articles.value = [] }
}

function openArticle(article) {
  selectedArticle.value = article
  articleDialogVisible.value = true
}

async function loadRecommendedDoctors() {
  try {
    const departments = (await patientApi.departments()) || []
    const tomorrow = new Date()
    tomorrow.setDate(tomorrow.getDate() + 1)
    const date = localDateKey(tomorrow)
    const results = await Promise.allSettled(departments.slice(0, 5).map(async department => {
      const rows = await patientApi.schedules({ deptId: department.id, date })
      const doctor = rows.find(row => row.slots?.some(slot => slot.status === 1 && slot.remainNum > 0))
      return doctor ? { ...doctor, deptName: department.name, date } : null
    }))
    recommendedDoctors.value = results
      .filter(result => result.status === 'fulfilled' && result.value)
      .map(result => result.value)
      .slice(0, 3)
  } catch {
    recommendedDoctors.value = []
  }
}

onMounted(() => {
  Promise.allSettled([loadSummary(), loadRecent(), loadArticles(), loadRecommendedDoctors()])
})

const appointmentIsToday = computed(() => {
  return summary.value?.nextRegistration?.workDate === todayKey
})

const appointmentStatus = computed(() => {
  return REG_STATUS[summary.value?.nextRegistration?.visitStatus] || REG_STATUS[1]
})

const pendingTotal = computed(() => {
  return Number(summary.value?.pendingChargeCount || 0)
})

const pendingAmount = computed(() => {
  const value = Number(summary.value?.pendingChargeAmount || 0)
  return Number.isFinite(value) ? value : 0
})

const readyPickup = computed(() => Number(summary.value?.readyPickupCount || 0))

const nextStep = computed(() => {
  const value = summary.value
  if (!value) return null

  if (pendingTotal.value > 0) {
    return {
      type: 'pending',
      kicker: '优先处理',
      title: `有 ${pendingTotal.value} 笔费用待处理`,
      amount: `¥${pendingAmount.value.toFixed(2)}`,
      description: '完成缴费后，处方会进入取药队列。',
      primaryLabel: '立即缴费',
      primaryPath: '/patient/prescriptions',
      secondaryLabel: '查看处方单',
      secondaryPath: '/patient/slips'
    }
  }

  const appointment = value.nextRegistration
  if (appointment) {
    return {
      type: 'appointment',
      kicker: appointmentIsToday.value ? '今日就诊' : '后续安排',
      title: appointmentIsToday.value
        ? (appointment.visitStatus === 2 ? '今日接诊中' : '今日有就诊安排')
        : '下一次就诊',
      department: appointment.deptName || '科室待确认',
      doctor: appointment.doctorName || '医生待确认',
      visitTime: formatVisitTime(appointment.workDate, appointment.timeSlot),
      status: appointmentStatus.value.text,
      statusTone: appointmentStatus.value.tone,
      primaryLabel: '查看就诊安排',
      primaryPath: '/patient/appointments',
      secondaryLabel: '',
      secondaryPath: ''
    }
  }

  if (readyPickup.value > 0) {
    return {
      type: 'pickup',
      kicker: '取药提醒',
      title: `有 ${readyPickup.value} 张处方待取药`,
      description: '费用已缴清，可到药房出示处方信息取药。',
      primaryLabel: '查看取药状态',
      primaryPath: '/patient/prescriptions',
      secondaryLabel: '',
      secondaryPath: ''
    }
  }

  return {
    type: 'empty',
    kicker: '开始就诊',
    title: '需要看诊时，先预约一个时段',
    description: '选择科室、医生和号源后，挂号会出现在“我的挂号”中。',
    primaryLabel: '在线预约挂号',
    primaryPath: '/patient/booking',
    secondaryLabel: '',
    secondaryPath: ''
  }
})

const quickActions = computed(() => {
  const value = summary.value
  const prescriptionBadge = value
    ? Number(value.pendingChargeCount || 0) + Number(value.readyPickupCount || 0)
    : 0
  return [
    {
      key: 'booking',
      title: '在线挂号',
      description: '选择科室、医生与时段',
      path: '/patient/booking',
      icon: bookingIcon,
      badge: 0
    },
    {
      key: 'appointments',
      title: '缴费',
      description: '处方与检查费用一站处理',
      path: '/patient/prescriptions',
      icon: paymentIcon,
      badge: value ? Number(value.waitingCount || 0) : 0
    },
    {
      key: 'prescriptions',
      title: '报告',
      description: '预约检查并查看结果解读',
      path: '/patient/exams',
      icon: prescriptionIcon,
      badge: prescriptionBadge
    },
    {
      key: 'slips',
      title: '我的',
      description: '就诊人、健康档案与个人设置',
      path: '/patient/profile',
      icon: appointmentsIcon,
      badge: 0
    }
  ]
})

function recentStatus(record) {
  return REG_STATUS[record?.visitStatus] || { text: '状态待确认', tone: 'neutral' }
}
</script>

<template>
  <div class="patient-home">
    <section class="home-hero" aria-labelledby="home-title">
      <img :src="serviceHallPhoto" alt="社区医疗在线挂号与健康管理插画" class="hero-image" width="1600" height="685" loading="eager" decoding="async" />
      <div class="hero-mask" aria-hidden="true" />
      <div class="hero-copy">
        <p class="hero-date">{{ todayLabel }}</p>
        <h1 id="home-title">{{ greeting }}，{{ displayName(store.displayName) }}</h1>
        <p class="hero-lead">待办、缴费和就诊安排都集中在这里，先看下一步要处理什么。</p>
      </div>
    </section>

    <section
      v-if="summaryLoading"
      class="next-step-card is-loading"
      aria-label="正在读取下一步安排"
    >
      <div class="skeleton-line short" />
      <div class="skeleton-line title" />
      <div class="skeleton-line medium" />
      <div class="skeleton-button" />
    </section>

    <section v-else-if="summaryError" class="next-step-card is-error" role="alert">
      <div>
        <span class="step-kicker">下一步暂不可用</span>
        <h2>待办信息没有成功加载</h2>
        <p>{{ summaryError }} 页面不会把接口失败当作“没有待办”。</p>
      </div>
      <button type="button" class="primary-action button-reset" @click="loadSummary">重新读取</button>
    </section>

    <section
      v-else-if="nextStep"
      class="next-step-card"
      :class="`is-${nextStep.type}`"
      aria-labelledby="next-step-title"
    >
      <div class="step-main">
        <span class="step-kicker">{{ nextStep.kicker }}</span>
        <h2 id="next-step-title">{{ nextStep.title }}</h2>

        <template v-if="nextStep.type === 'pending'">
          <strong class="pending-amount">{{ nextStep.amount }}</strong>
          <p>{{ nextStep.description }}</p>
        </template>

        <template v-else-if="nextStep.type === 'appointment'">
          <div class="appointment-summary">
            <strong>{{ nextStep.department }} · {{ nextStep.doctor }}</strong>
            <span>{{ nextStep.visitTime }}</span>
            <em :class="`status-tone-${nextStep.statusTone}`">{{ nextStep.status }}</em>
          </div>
        </template>

        <template v-else>
          <p>{{ nextStep.description }}</p>
        </template>
      </div>

      <div class="step-actions">
        <RouterLink :to="nextStep.primaryPath" class="primary-action">
          <span>{{ nextStep.primaryLabel }}</span>
          <span aria-hidden="true">→</span>
        </RouterLink>
        <RouterLink
          v-if="nextStep.secondaryPath"
          :to="nextStep.secondaryPath"
          class="secondary-action"
        >
          {{ nextStep.secondaryLabel }}
        </RouterLink>
      </div>
    </section>

    <section class="quick-section" aria-labelledby="quick-title">
      <div class="section-heading">
        <h2 id="quick-title">常用入口</h2>
        <span>只用这四个入口完成日常就诊</span>
      </div>

      <div class="quick-grid">
        <RouterLink
          v-for="item in quickActions"
          :key="item.key"
          :to="item.path"
          class="quick-card"
        >
          <span class="quick-icon"><img :src="item.icon" alt="" /></span>
          <span class="quick-copy">
            <strong>{{ item.title }}</strong>
            <small>{{ item.description }}</small>
          </span>
          <span v-if="item.badge > 0" class="quick-badge" :aria-label="`${item.badge} 项待处理`">
            {{ item.badge > 99 ? '99+' : item.badge }}
          </span>
          <span class="quick-arrow" aria-hidden="true">→</span>
        </RouterLink>
      </div>
    </section>

    <div class="home-lower">
      <section class="recent-card" aria-labelledby="recent-title">
        <div class="section-heading recent-heading">
          <div>
            <h2 id="recent-title">最近一次挂号</h2>
            <p v-if="summary && Number(summary.completedCount || 0) > 0" class="completed-note">
              已完成 {{ summary.completedCount }} 次就诊
            </p>
          </div>
          <RouterLink to="/patient/appointments" class="text-link">查看全部挂号 →</RouterLink>
        </div>

        <div v-if="recentLoading" class="recent-loading" aria-label="正在读取最近挂号">
          <span />
          <div>
            <i />
            <b />
          </div>
        </div>

        <div v-else-if="recentError" class="recent-state is-error" role="alert">
          <div>
            <strong>最近挂号没有更新</strong>
            <p>{{ recentError }}</p>
          </div>
          <button type="button" class="secondary-action button-reset" @click="loadRecent">重试</button>
        </div>

        <div v-else-if="!recent" class="recent-state">
          <div>
            <strong>还没有挂号记录</strong>
            <p>选择方便的时间，预约后再来查看就诊安排。</p>
          </div>
          <RouterLink to="/patient/booking" class="secondary-action">开始预约</RouterLink>
        </div>

        <article v-else class="recent-record">
          <div class="record-date">
            <span>最近预约</span>
            <strong>{{ formatVisitTime(recent.workDate, recent.timeSlot) }}</strong>
          </div>
          <div class="record-main">
            <strong>{{ recent.deptName || '科室待确认' }} · {{ recent.doctorName || '医生待确认' }}</strong>
            <span>挂号单号 {{ recent.regNo || '暂缺' }}</span>
          </div>
          <span class="record-status" :class="`status-tone-${recentStatus(recent).tone}`">
            {{ recentStatus(recent).text }}
          </span>
          <RouterLink to="/patient/appointments" class="record-link" aria-label="查看这次挂号">
            →
          </RouterLink>
        </article>
      </section>

      <aside class="doctor-recommendations" aria-labelledby="doctor-recommend-title">
        <div class="recommend-head">
          <h2 id="doctor-recommend-title">医生推荐</h2>
          <RouterLink to="/patient/booking">更多医生 →</RouterLink>
        </div>
        <div v-if="recommendedDoctors.length" class="recommend-list">
          <article v-for="doctor in recommendedDoctors" :key="doctor.doctorId">
            <span class="doctor-avatar">{{ doctor.doctorName.slice(0, 1) }}</span>
            <div><strong>{{ doctor.doctorName }} <small>{{ doctor.title }}</small></strong><span>{{ doctor.deptName }} · {{ doctor.specialty || '常见病与健康管理' }}</span><em>明日可约</em></div>
            <RouterLink :to="{ path: '/patient/booking', query: { deptName: doctor.deptName, doctorName: doctor.doctorName } }">预约</RouterLink>
          </article>
        </div>
        <p v-else class="recommend-empty">明日排班更新中，可进入挂号页查看全部医生。</p>
      </aside>
    </div>

    <RouterLink to="/patient/ai" class="ai-entry-card">
      <span class="ai-entry-mark" aria-hidden="true">AI</span>
      <span class="ai-entry-copy">
        <small>NEW · 智能健康服务</small>
        <strong>AI 健康助手</strong>
        <span>解读报告、查待缴费、说明药品用法，并帮你找到合适的科室。</span>
      </span>
      <img class="ai-entry-image" :src="aiIllustration" alt="AI 健康助手插画" loading="lazy" decoding="async" />
      <b>开始咨询 →</b>
    </RouterLink>

    <section class="health-services" aria-labelledby="health-service-title">
      <div class="section-heading"><h2 id="health-service-title">健康服务</h2><span>从自查到复诊，把服务向前延伸一步</span></div>
      <div class="service-grid">
        <RouterLink to="/patient/triage"><span>01</span><h3>症状自查</h3><p>按部位选择症状，获得科室建议与急症提醒。</p></RouterLink>
        <RouterLink to="/patient/self-exam"><span>02</span><h3>自助开单</h3><p>常规复查不挂号，选择项目后直接缴费。</p></RouterLink>
        <RouterLink to="/patient/consultation"><span>03</span><h3>在线复诊</h3><p>向 180 天内面诊过的医生继续咨询。</p></RouterLink>
        <RouterLink to="/patient/archive"><span>04</span><h3>健康档案</h3><p>聚合就诊时间轴、居家血压血糖趋势。</p></RouterLink>
      </div>
    </section>

    <section v-if="articleCards.length" class="science-section">
      <div class="section-heading"><h2>健康科普</h2><RouterLink to="/patient/hospital">查看全部科普 →</RouterLink></div>
      <div class="science-grid">
        <button
          v-for="item in articleCards"
          :key="item.id"
          type="button"
          class="science-card"
          @click="openArticle(item)"
        >
          <figure class="science-cover"><img :src="item.coverUrl" :alt="`${item.title}封面`" loading="lazy" decoding="async" /></figure>
          <span>健康科普</span><h3>{{ item.title }}</h3><p>{{ item.summary }}</p><b>阅读全文 →</b>
        </button>
      </div>
    </section>

    <section class="health-management-card" aria-labelledby="health-management-title">
      <img
        :src="healthManagementPhoto"
        alt="社区慢病健康管理插画"
        width="1600"
        height="1066"
        loading="lazy"
        decoding="async"
      />
      <div class="health-management-copy">
        <span>社区健康服务</span>
        <h2 id="health-management-title">慢病健康管理</h2>
        <p>血压、血糖定期随访，让异常变化更早被发现。</p>
        <RouterLink to="/patient/hospital" class="secondary-action">了解健康服务</RouterLink>
      </div>
    </section>
    <ArticlePreviewDialog
      v-model="articleDialogVisible"
      :article="selectedArticle"
      :load-detail="experienceApi.article"
    />
  </div>
</template>

<style scoped>
.patient-home {
  padding-bottom: 12px;
}

.doctor-recommendations{margin-top:-20px;padding:22px;background:#fff;border:1px solid var(--patient-line);border-radius:12px;box-shadow:var(--shadow-card)}
.recommend-head{display:flex;align-items:center;justify-content:space-between;gap:10px;margin-bottom:10px}
.recommend-head h2{margin:0;font-size:18px}.recommend-head a{color:var(--accent);font-size:13px;text-decoration:none}
.recommend-list{display:grid}.recommend-list article{display:grid;grid-template-columns:42px minmax(0,1fr) auto;gap:10px;align-items:center;padding:12px 0;border-top:1px solid var(--patient-line)}
.recommend-list .doctor-avatar{display:grid;width:40px;height:40px;place-items:center;color:#0b5cad;background:#e8f1ff;border-radius:50%;font-weight:750}
.recommend-list article>div{display:flex;min-width:0;flex-direction:column;gap:3px}.recommend-list strong{font-size:14px}.recommend-list strong small{color:var(--patient-muted);font-weight:500}.recommend-list span{overflow:hidden;color:var(--patient-muted);font-size:12px;text-overflow:ellipsis;white-space:nowrap}.recommend-list em{color:#16794f;font-size:11px;font-style:normal}
.recommend-list a{display:inline-flex;align-items:center;min-height:34px;padding:0 13px;color:var(--accent);text-decoration:none;border:1px solid var(--accent);border-radius:99px;font-size:13px;font-weight:700}
.recommend-empty{margin:18px 0 0;color:var(--patient-muted);line-height:1.7}
.health-services,.science-section { margin-top:28px; }
.ai-entry-card {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto auto;
  gap: 16px;
  align-items: center;
  margin-top: 28px;
  padding: 22px 24px;
  color: #fff;
  text-decoration: none;
  background: linear-gradient(120deg, #0b5cad, #1677ff 55%, #22c3d6);
  border-radius: 17px;
  box-shadow: 0 12px 28px rgba(11, 61, 145, 0.16);
}
.ai-entry-mark {
  display: grid;
  width: 52px;
  height: 52px;
  place-items: center;
  color: #0b5cad;
  background: #fff;
  border-radius: 16px;
  font-weight: 850;
}
.ai-entry-copy { display: flex; min-width: 0; flex-direction: column; }
.ai-entry-copy small { color: #cde8ff; font-size: 12px; font-weight: 750; }
.ai-entry-copy strong { margin: 4px 0; font-size: 20px; }
.ai-entry-copy span { color: #e4f2ff; line-height: 1.6; }
.ai-entry-card > b { color: #fff; font-size: 14px; white-space: nowrap; }
.ai-entry-image { display:block;width:126px;height:76px;object-fit:contain;border-radius:12px;background:rgba(255,255,255,.12) }
.service-grid { display:grid; grid-template-columns:repeat(4,1fr); gap:14px; }
.service-grid a,.science-card { display:block; padding:22px; color:inherit; text-decoration:none; background:var(--patient-paper); border:1px solid var(--patient-line); border-radius:15px; }
.service-grid span,.science-grid span { color:var(--patient-teal); font-size:12px; font-weight:800; letter-spacing:.1em; }
.service-grid h3,.science-grid h3 { margin:10px 0 7px; font-size:17px; }
.service-grid p,.science-grid p { margin:0; color:var(--patient-muted); line-height:1.65; }
.science-grid { display:grid; grid-template-columns:repeat(3,1fr); gap:14px; }
.science-grid b { display:block; margin-top:14px; color:var(--patient-teal); font-size:13px; }
.science-card { width:100%;overflow:hidden;padding:0;text-align:left;cursor:pointer;font:inherit }
.science-card>span,.science-card>h3,.science-card>p,.science-card>b { margin-left:18px;margin-right:18px }
.science-card:hover { box-shadow:var(--shadow-card);transform:translateY(-2px) }
.science-card:focus-visible { outline:3px solid rgba(22,119,255,.28);outline-offset:3px }
.science-cover { height:150px;margin:0 0 15px;overflow:hidden;background:#e8f1ff }
.science-cover img { display:block;width:100%;height:100%;object-fit:cover }
:global(.patient-shell.is-elder) .health-services,
:global(.patient-shell.is-elder) .science-section,
:global(.patient-shell.is-elder) .ai-entry-card,
:global(.patient-shell.is-elder) .home-lower { display:none; }
:global(.patient-shell.is-elder) .quick-grid { grid-template-columns:repeat(2,1fr); }
@media(max-width:760px){.service-grid{grid-template-columns:repeat(2,1fr)}.science-grid{grid-template-columns:1fr}.ai-entry-card{grid-template-columns:auto minmax(0,1fr);padding:18px}.ai-entry-card>b{grid-column:2}.ai-entry-image{display:none}}

.home-hero {
  position: relative;
  height: 300px;
  overflow: hidden;
  color: #fff;
  background: #0b3d91;
  border-radius: 16px;
}

.hero-image,
.hero-mask {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}

.hero-image {
  object-fit: cover;
  object-position: center 32%;
}

.hero-mask {
  right: auto;
  width: min(62%, 780px);
  background: linear-gradient(90deg, rgba(6, 50, 132, 0.82), rgba(22, 119, 255, 0.38) 62%, transparent);
}

.hero-copy {
  position: relative;
  z-index: 1;
  display: flex;
  max-width: 760px;
  height: 100%;
  flex-direction: column;
  justify-content: center;
  padding: 32px 40px 64px;
}

.hero-date {
  margin: 0;
  color: #d8eaff;
  font-size: 13px;
  font-weight: 650;
}

.hero-copy h1 {
  margin: 10px 0 0;
  overflow-wrap: anywhere;
  font-family: var(--patient-title-font);
  font-size: clamp(34px, 3.2vw, 40px);
  font-weight: 650;
  letter-spacing: -0.03em;
  line-height: 1.18;
}

.hero-lead {
  max-width: 620px;
  margin: 12px 0 0;
  color: #e8f2ff;
  font-size: 14px;
  line-height: 1.65;
}

.next-step-card {
  position: relative;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 32px;
  width: calc(100% - 48px);
  min-height: 218px;
  margin: -48px auto 0;
  padding: 28px 32px;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 14px;
  box-shadow: 0 10px 28px rgba(17, 55, 50, 0.09);
}

.next-step-card.is-pending {
  border-color: #cddffa;
}

.step-main {
  min-width: 0;
  flex: 1;
}

.step-kicker {
  color: var(--patient-teal);
  font-size: 13px;
  font-weight: 750;
}

.is-pending .step-kicker {
  color: var(--accent);
}

.step-main h2 {
  margin: 6px 0 0;
  overflow-wrap: anywhere;
  color: var(--patient-ink);
  font-size: clamp(23px, 2.2vw, 30px);
  font-weight: 720;
  letter-spacing: -0.025em;
  line-height: 1.25;
}

.step-main p {
  max-width: 680px;
  margin: 10px 0 0;
  color: var(--patient-muted);
  font-size: 14px;
  line-height: 1.65;
}

.pending-amount {
  display: block;
  margin-top: 4px;
  color: #0b3d91;
  font-size: 28px;
  font-variant-numeric: tabular-nums;
  font-weight: 750;
  line-height: 1.25;
}

.appointment-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  margin-top: 12px;
  color: var(--patient-muted);
}

.appointment-summary strong {
  max-width: 100%;
  overflow-wrap: anywhere;
  color: var(--patient-ink);
  font-size: 15px;
  font-weight: 680;
}

.appointment-summary span,
.appointment-summary em {
  font-size: 13px;
}

.appointment-summary em,
.record-status {
  padding: 4px 10px;
  border-radius: 999px;
  font-style: normal;
  font-weight: 650;
}

.status-tone-pending {
  color: #8f4827;
  background: var(--patient-orange-wash);
}

.status-tone-success {
  color: #12633f;
  background: #e6f2eb;
}

.status-tone-neutral {
  color: var(--ink-secondary);
  background: #edf0ee;
}

.step-actions {
  display: flex;
  flex: 0 0 auto;
  flex-direction: column;
  align-items: stretch;
  gap: 10px;
  min-width: 180px;
}

.primary-action,
.secondary-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  min-height: 46px;
  padding: 0 18px;
  border-radius: 999px;
  font: inherit;
  font-size: 14px;
  font-weight: 700;
  text-decoration: none;
  cursor: pointer;
  transition: transform 0.16s ease, background-color 0.16s ease, border-color 0.16s ease;
}

.primary-action {
  color: #fff;
  background: var(--patient-teal);
  border: 1px solid var(--patient-teal);
}

.primary-action:hover {
  background: var(--accent-hover);
  border-color: var(--accent-hover);
  transform: translateY(-1px);
}

.secondary-action {
  color: var(--patient-teal);
  background: transparent;
  border: 1px solid #9abcb6;
}

.secondary-action:hover {
  background: var(--patient-teal-wash);
  border-color: var(--patient-teal);
  transform: translateY(-1px);
}

.button-reset {
  align-self: flex-start;
}

.is-error {
  align-items: center;
  border-color: #dfc8bf;
}

.is-error h2 {
  margin: 6px 0 0;
  color: var(--patient-ink);
  font-size: 24px;
}

.is-error p {
  margin: 8px 0 0;
  color: var(--patient-muted);
  font-size: 14px;
}

.next-step-card.is-loading {
  display: block;
}

.skeleton-line,
.skeleton-button,
.recent-loading span,
.recent-loading i,
.recent-loading b {
  background: #e7ece8;
  border-radius: 999px;
  animation: pulse 1.2s ease-in-out infinite alternate;
}

.skeleton-line {
  height: 14px;
  margin-bottom: 13px;
}

.skeleton-line.short {
  width: 90px;
}

.skeleton-line.title {
  width: min(440px, 72%);
  height: 28px;
}

.skeleton-line.medium {
  width: min(560px, 86%);
}

.skeleton-button {
  width: 150px;
  height: 44px;
  margin-top: 18px;
}

.quick-section {
  margin-top: 28px;
}

.section-heading {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 12px;
}

.section-heading h2 {
  margin: 0;
  color: var(--patient-ink);
  font-size: 20px;
  font-weight: 700;
  letter-spacing: -0.015em;
}

.section-heading > span {
  color: var(--patient-muted);
  font-size: 13px;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.quick-card {
  position: relative;
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  gap: 12px;
  align-items: center;
  min-height: 112px;
  padding: 16px;
  color: inherit;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 14px;
  text-decoration: none;
  transition: transform 0.16s ease, border-color 0.16s ease;
}

.quick-card:hover {
  border-color: #8fbaff;
  box-shadow: var(--shadow-card);
  transform: translateY(-2px);
}

.quick-icon {
  display: grid;
  width: 44px;
  height: 44px;
  background: var(--patient-teal-wash);
  border-radius: 50%;
  place-items: center;
}

.quick-icon img {
  width: 30px;
  height: 30px;
}

.quick-copy {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 4px;
}

.quick-copy strong {
  overflow-wrap: anywhere;
  color: var(--patient-ink);
  font-size: 15px;
  font-weight: 700;
}

.quick-copy small {
  color: var(--patient-muted);
  font-size: 13px;
  line-height: 1.45;
}

.quick-badge {
  position: absolute;
  top: 10px;
  right: 10px;
  display: inline-grid;
  min-width: 24px;
  height: 24px;
  padding: 0 6px;
  color: #fff;
  background: var(--patient-orange);
  border-radius: 999px;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  font-weight: 750;
  place-items: center;
}

.quick-arrow {
  color: var(--patient-teal);
  font-size: 18px;
  transition: transform 0.16s ease;
}

.quick-card:hover .quick-arrow {
  transform: translateX(2px);
}

.home-lower {
  display: grid;
  grid-template-columns: minmax(0, 1.25fr) minmax(300px, 0.75fr);
  gap: 12px;
  margin-top: 24px;
}

.recent-card,
.hospital-guide {
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 14px;
}

.recent-card {
  min-width: 0;
  padding: 20px 24px;
}

.recent-heading {
  margin-bottom: 14px;
}

.completed-note {
  margin: 4px 0 0;
  color: var(--patient-muted);
  font-size: 13px;
}

.text-link {
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  color: var(--patient-teal);
  font-size: 14px;
  font-weight: 650;
  text-decoration: none;
}

.recent-record {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto 40px;
  gap: 16px;
  align-items: center;
  min-height: 92px;
  padding: 14px 12px;
  background: #f5f8fc;
  border-radius: 12px;
}

.record-date,
.record-main {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 4px;
}

.record-date {
  padding-right: 16px;
  border-right: 1px solid var(--patient-line);
}

.record-date span,
.record-main span {
  color: var(--patient-muted);
  font-size: 13px;
}

.record-date strong,
.record-main strong {
  overflow-wrap: anywhere;
  color: var(--patient-ink);
  font-size: 15px;
  font-weight: 700;
}

.record-link {
  display: inline-grid;
  width: 40px;
  height: 40px;
  color: var(--patient-teal);
  border: 1px solid #9abcb6;
  border-radius: 9px;
  font-size: 18px;
  font-weight: 700;
  text-decoration: none;
  place-items: center;
}

.record-link:hover {
  background: var(--patient-teal-wash);
}

.recent-state {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  min-height: 92px;
  padding: 16px;
  background: #f5f8fc;
  border-radius: 12px;
}

.recent-state strong {
  color: var(--patient-ink);
  font-size: 15px;
}

.recent-state p {
  margin: 5px 0 0;
  color: var(--patient-muted);
  font-size: 14px;
}

.recent-loading {
  display: flex;
  align-items: center;
  gap: 16px;
  min-height: 92px;
  padding: 16px;
  background: #f5f8fc;
  border-radius: 12px;
}

.recent-loading > span {
  width: 110px;
  height: 46px;
  flex: 0 0 auto;
}

.recent-loading div {
  display: grid;
  flex: 1;
  gap: 10px;
}

.recent-loading i,
.recent-loading b {
  display: block;
  width: 64%;
  height: 14px;
}

.recent-loading b {
  width: 42%;
}

.hospital-guide {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 12px 14px;
  align-content: center;
  padding: 20px 24px;
}

.guide-icon {
  display: grid;
  width: 44px;
  height: 44px;
  color: var(--patient-teal);
  background: var(--patient-teal-wash);
  border-radius: 12px;
  place-items: center;
}

.guide-icon svg {
  width: 24px;
  height: 24px;
  fill: none;
  stroke: currentColor;
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-width: 1.7;
}

.hospital-guide h2 {
  margin: 2px 0 0;
  color: var(--patient-ink);
  font-size: 18px;
  font-weight: 700;
}

.hospital-guide p {
  margin: 6px 0 0;
  color: var(--patient-muted);
  font-size: 14px;
  line-height: 1.55;
}

.hospital-guide .secondary-action {
  grid-column: 2;
  justify-self: start;
}

.health-management-card {
  position: relative;
  display: flex;
  min-height: 250px;
  margin-top: 24px;
  overflow: hidden;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: var(--radius-card);
  aspect-ratio: 21 / 9;
}

.health-management-card > img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: 72% center;
}

.health-management-copy {
  position: relative;
  z-index: 1;
  display: flex;
  width: 48%;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  padding: 28px 32px;
  background: linear-gradient(90deg, rgba(255, 255, 255, 0.97), rgba(255, 255, 255, 0.8) 72%, transparent);
}

.health-management-copy > span {
  color: var(--accent);
  font-size: 13px;
  font-weight: 700;
}

.health-management-copy h2 {
  margin: 6px 0 0;
  color: var(--ink-primary);
  font-size: 24px;
}

.health-management-copy p {
  margin: 8px 0 16px;
  color: var(--ink-secondary);
  font-size: 14px;
  line-height: 1.6;
}

.patient-home a:focus-visible,
.patient-home button:focus-visible {
  outline: 3px solid rgba(22, 119, 255, 0.34);
  outline-offset: 2px;
}

@keyframes pulse {
  to {
    opacity: 0.48;
  }
}

@media (max-width: 1040px) {
  .quick-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .home-lower {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 680px) {
  .home-hero {
    height: 256px;
    border-radius: 16px;
  }

  .hero-mask {
    width: 82%;
  }

  .hero-copy {
    padding: 24px 20px 48px;
  }

  .hero-copy h1 {
    font-size: clamp(28px, 8vw, 32px);
  }

  .hero-lead {
    font-size: 14px;
  }

  .next-step-card {
    align-items: stretch;
    width: calc(100% - 24px);
    min-height: 0;
    flex-direction: column;
    gap: 18px;
    margin-top: -36px;
    padding: 20px;
  }

  .step-actions {
    min-width: 0;
    flex-direction: row;
    flex-wrap: wrap;
  }

  .step-actions > * {
    min-height: 44px;
  }

  .primary-action {
    flex: 1 1 170px;
  }

  .quick-section {
    margin-top: 24px;
  }

  .section-heading {
    align-items: flex-start;
    flex-direction: column;
    gap: 4px;
  }

  .quick-grid {
    gap: 8px;
  }

  .quick-card {
    grid-template-columns: 40px minmax(0, 1fr) auto;
    grid-template-rows: auto auto;
    gap: 8px 10px;
    min-height: 0;
    padding: 14px;
  }

  .quick-icon {
    position: static;
    grid-row: 1;
    grid-column: 1;
    width: 40px;
    height: 40px;
  }

  .quick-copy {
    grid-row: 2;
    grid-column: 1 / -1;
  }

  .quick-arrow {
    position: static;
    grid-row: 1;
    grid-column: 3;
    align-self: center;
  }

  .quick-badge {
    top: 10px;
    right: 42px;
  }

  .recent-card,
  .hospital-guide {
    padding: 18px;
  }

  .health-management-card {
    min-height: 0;
    flex-direction: column;
    aspect-ratio: auto;
  }

  .health-management-card > img {
    position: static;
    width: 100%;
    aspect-ratio: 4 / 3;
  }

  .health-management-copy {
    width: 100%;
    padding: 20px;
    background: var(--patient-paper);
  }

  .recent-record {
    grid-template-columns: minmax(0, 1fr) auto 40px;
    gap: 10px;
  }

  .record-date {
    grid-column: 1 / -1;
    flex-direction: row;
    align-items: baseline;
    padding: 0 0 8px;
    border-right: 0;
    border-bottom: 1px solid var(--patient-line);
  }

  .recent-state {
    align-items: flex-start;
    flex-direction: column;
  }
}

@media (max-width: 420px) {
  .hero-copy h1 {
    font-size: 29px;
  }

  .step-actions {
    flex-direction: column;
  }

  .step-actions > * {
    width: 100%;
  }

  .step-actions .primary-action {
    flex: 0 0 auto;
  }
}

@media (prefers-reduced-motion: reduce) {
  .skeleton-line,
  .skeleton-button,
  .recent-loading span,
  .recent-loading i,
  .recent-loading b {
    animation: none;
  }

  .primary-action,
  .secondary-action,
  .quick-card,
  .quick-arrow {
    transition: none;
  }
}
</style>
