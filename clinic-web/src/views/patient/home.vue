<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { patientApi } from '../../api/patient'
import { useUserStore } from '../../store/user'
import PhotoCarousel from '../../components/PhotoCarousel.vue'
import careTeamPhoto from '../../assets/images/generated/care-team.jpg'
import consultationPhoto from '../../assets/images/generated/consultation.jpg'
import pharmacyPhoto from '../../assets/images/generated/pharmacy.jpg'
import serviceHallPhoto from '../../assets/images/generated/service-hall.jpg'
import bookingIcon from '../../assets/images/patient/booking.svg'
import appointmentsIcon from '../../assets/images/patient/appointments.svg'
import prescriptionIcon from '../../assets/images/patient/prescription.svg'
import paymentIcon from '../../assets/images/patient/payment.svg'
import hospitalIcon from '../../assets/images/patient/hospital.svg'
import profileIcon from '../../assets/images/patient/profile.svg'

const router = useRouter()
const store = useUserStore()
const summary = ref({
  waitingCount: 0,
  pendingChargeCount: 0,
  pendingChargeAmount: 0,
  completedCount: 0
})
const recent = ref([])
const loading = ref(false)

const STATUS = {
  1: { text: '待接诊', type: 'warning' },
  2: { text: '接诊中', type: 'primary' },
  3: { text: '已开方', type: 'success' },
  4: { text: '已完成', type: 'info' },
  5: { text: '已退号', type: 'danger' },
  6: { text: '已退费', type: 'danger' }
}

const journeyItems = [
  {
    step: '01',
    title: '预约挂号',
    description: '按日期选择科室、医生和仍有号源的时段。',
    path: '/patient/booking',
    icon: bookingIcon,
    action: '选择号源'
  },
  {
    step: '02',
    title: '到院就诊',
    description: '在“我的挂号”查看就诊时间和当前诊疗状态。',
    path: '/patient/appointments',
    icon: appointmentsIcon,
    action: '查看安排'
  },
  {
    step: '03',
    title: '缴费取药',
    description: '线上完成缴费，再查看药房取药与退费进度。',
    path: '/patient/prescriptions',
    icon: paymentIcon,
    action: '处理缴费'
  }
]

const serviceItems = [
  {
    title: '医生处方单',
    description: '放大查看完整处方笺与用药明细',
    path: '/patient/slips',
    icon: prescriptionIcon
  },
  {
    title: '医院信息',
    description: '门诊时间、到院指引与最新公告',
    path: '/patient/hospital',
    icon: hospitalIcon
  },
  {
    title: '个人中心',
    description: '维护联系方式、过敏史与账号设置',
    path: '/patient/profile',
    icon: profileIcon
  }
]

const homeSlides = [
  {
    src: consultationPhoto,
    alt: '全科医生在诊室与老年患者平和交流',
    position: '74% center'
  },
  {
    src: careTeamPhoto,
    alt: '社区医院医护团队走过明亮走廊',
    position: '58% center'
  },
  {
    src: serviceHallPhoto,
    alt: '护士在门诊服务台协助患者查看资料',
    position: '64% center'
  },
  {
    src: pharmacyPhoto,
    alt: '药师在整洁的社区医院药房整理药品',
    position: '76% center'
  }
]

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 11) {
    return '上午好'
  }
  if (hour < 14) {
    return '中午好'
  }
  if (hour < 18) {
    return '下午好'
  }
  return '晚上好'
})

const todayLabel = new Intl.DateTimeFormat('zh-CN', {
  month: 'long',
  day: 'numeric',
  weekday: 'long'
}).format(new Date())

const heroFact = computed(() => {
  if (summary.value.waitingCount > 0) {
    return `当前有 ${summary.value.waitingCount} 个待就诊或接诊中的安排`
  }
  if (summary.value.pendingChargeCount > 0) {
    return `还有 ${summary.value.pendingChargeCount} 笔费用等待处理`
  }
  return '在线选择科室与医生，预约完成后会自动进入我的挂号'
})

onMounted(async () => {
  loading.value = true
  try {
    const [s, page] = await Promise.all([
      patientApi.summary(),
      patientApi.registrations({ page: 1, size: 5 })
    ])
    summary.value = s || summary.value
    recent.value = page?.records || []
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div v-loading="loading" class="patient-home">
    <section class="home-hero" data-enter>
      <div class="hero-photo">
        <PhotoCarousel
          :slides="homeSlides"
          :interval="5200"
          label="患者首页主视觉图片"
        />
      </div>
      <div class="hero-copy">
        <div class="hero-message">
          <span class="hero-date"><i />{{ todayLabel }}</span>
          <h1>
            {{ greeting }}，{{ store.displayName || '朋友' }}
            <span>今天也从容一点。</span>
          </h1>
          <p>
            预约、候诊、缴费和取药，都可以从这里找到入口。需要时再来，不必一直守着页面。
          </p>
        </div>
        <div class="hero-controls">
          <div class="hero-actions">
            <el-button type="primary" size="large" @click="router.push('/patient/booking')">
              在线预约挂号
            </el-button>
            <el-button size="large" @click="router.push('/patient/appointments')">
              查看我的挂号
            </el-button>
          </div>
          <button
            type="button"
            class="hero-fact"
            @click="router.push(summary.waitingCount ? '/patient/appointments' : '/patient/booking')"
          >
            <span class="fact-dot" aria-hidden="true" />
            <span>{{ heroFact }}</span>
            <strong>前往查看 <span aria-hidden="true">→</span></strong>
          </button>
        </div>
      </div>
    </section>

    <section class="overview-section">
      <div class="status-column">
        <button type="button" class="status-card teal" @click="router.push('/patient/appointments')">
          <span>待就诊</span>
          <strong>{{ summary.waitingCount }}</strong>
          <small>待接诊与接诊中的挂号</small>
          <i aria-hidden="true">查看挂号 →</i>
        </button>
        <button type="button" class="status-card orange" @click="router.push('/patient/prescriptions')">
          <span>待缴费</span>
          <strong>{{ summary.pendingChargeCount }}</strong>
          <small>合计 ¥{{ Number(summary.pendingChargeAmount || 0).toFixed(2) }}</small>
          <i aria-hidden="true">前往处理 →</i>
        </button>
        <button type="button" class="status-card pale" @click="router.push('/patient/appointments')">
          <span>已完成就诊</span>
          <strong>{{ summary.completedCount }}</strong>
          <small>含已完成发药的挂号</small>
          <i aria-hidden="true">查看记录 →</i>
        </button>
      </div>

      <div class="recent-panel">
        <div class="panel-heading">
          <div>
            <h2>最近挂号</h2>
          </div>
          <el-button link type="primary" @click="router.push('/patient/appointments')">
            查看全部挂号
          </el-button>
        </div>

        <div v-if="!recent.length" class="recent-empty">
          <img :src="bookingIcon" alt="" />
          <div>
            <strong>还没有挂号记录</strong>
            <p>选择方便的时间，预约后再来查看就诊安排。</p>
          </div>
          <el-button type="primary" @click="router.push('/patient/booking')">开始预约</el-button>
        </div>

        <template v-else>
          <div class="recent-mobile-list">
            <button
              v-for="row in recent"
              :key="row.regId"
              type="button"
              class="recent-mobile-item"
              @click="router.push('/patient/appointments')"
            >
              <span>
                <strong>{{ row.deptName }} · {{ row.doctorName }}</strong>
                <small>{{ row.workDate }} {{ row.timeSlot }}</small>
              </span>
              <el-tag :type="STATUS[row.visitStatus]?.type" size="small">
                {{ STATUS[row.visitStatus]?.text }}
              </el-tag>
            </button>
          </div>

          <el-table class="recent-table" :data="recent" size="large">
            <el-table-column prop="deptName" label="科室" min-width="90" />
            <el-table-column prop="doctorName" label="医生" min-width="90" />
            <el-table-column label="就诊时间" min-width="165">
              <template #default="{ row }">{{ row.workDate }} {{ row.timeSlot }}</template>
            </el-table-column>
            <el-table-column prop="regNo" label="挂号单号" min-width="160" />
            <el-table-column label="状态" width="92">
              <template #default="{ row }">
                <el-tag :type="STATUS[row.visitStatus]?.type" size="small">
                  {{ STATUS[row.visitStatus]?.text }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </div>
    </section>

    <section class="journey-section">
      <div class="section-heading">
        <div>
          <h2>从预约到取药，一次就找对入口</h2>
        </div>
        <RouterLink to="/patient/hospital" class="text-link">先看去院指引 <span>→</span></RouterLink>
      </div>

      <div class="journey-grid">
        <button
          v-for="item in journeyItems"
          :key="item.path"
          type="button"
          class="journey-card"
          @click="router.push(item.path)"
        >
          <span class="journey-number">{{ item.step }}</span>
          <img :src="item.icon" alt="" class="journey-icon" />
          <span class="journey-copy">
            <strong>{{ item.title }}</strong>
            <small>{{ item.description }}</small>
          </span>
          <span class="journey-action">{{ item.action }} <i aria-hidden="true">→</i></span>
        </button>
      </div>
    </section>

    <section class="service-section">
      <div class="section-heading">
        <div>
          <h2>常用服务</h2>
          <p class="section-description">其他需要，也都近一步。</p>
        </div>
      </div>
      <div class="service-grid">
        <button
          v-for="item in serviceItems"
          :key="item.path"
          type="button"
          class="service-card"
          @click="router.push(item.path)"
        >
          <img :src="item.icon" alt="" />
          <span>
            <strong>{{ item.title }}</strong>
            <small>{{ item.description }}</small>
          </span>
          <i aria-hidden="true">↗</i>
        </button>
      </div>
    </section>

    <section class="hospital-banner">
      <div class="hospital-photo">
        <img
          :src="serviceHallPhoto"
          alt="护士在门诊服务台协助患者查看资料"
          loading="lazy"
          decoding="async"
        />
      </div>
      <div class="hospital-copy">
        <h2>门诊安排、交通指引和公告，先看清再出发。</h2>
        <p>医院信息页汇集门诊时间、到院路线与最新停诊、服务调整通知。</p>
        <el-button type="primary" @click="router.push('/patient/hospital')">
          查看医院信息
        </el-button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.patient-home {
  padding-bottom: 12px;
}

.home-hero {
  position: relative;
  display: flex;
  align-items: flex-end;
  min-height: 580px;
  overflow: hidden;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 28px;
  box-shadow: 0 22px 70px rgba(21, 68, 61, 0.08);
}

.home-hero::after {
  position: absolute;
  z-index: 1;
  inset: 0;
  background: rgba(7, 39, 35, 0.63);
  content: "";
  pointer-events: none;
}

.hero-photo {
  position: absolute;
  z-index: 0;
  inset: 0;
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: #193e39;
}

.hero-copy {
  position: relative;
  z-index: 2;
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(340px, 0.65fr);
  gap: clamp(28px, 5vw, 72px);
  align-items: end;
  width: 100%;
  padding: clamp(42px, 5vw, 68px) clamp(32px, 4.5vw, 58px);
  color: #fff;
}

.hero-controls {
  display: flex;
  min-width: 0;
  flex-direction: column;
  align-items: stretch;
  padding-bottom: 2px;
}

.hero-message {
  min-width: 0;
}

.hero-message > .hero-date {
  min-height: 28px;
}

.hero-message > h1 {
  max-width: 760px;
}

.hero-message > p {
  max-width: 650px;
  margin: 20px 0 0;
  color: #d5e5e2;
  font-size: 16px;
  line-height: 1.85;
}

.hero-date {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  color: #c3e1dc;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.06em;
}

.hero-date i {
  width: 8px;
  height: 8px;
  background: var(--patient-orange);
  border-radius: 50%;
  box-shadow: 0 0 0 5px rgba(244, 177, 151, 0.18);
}

.hero-copy h1 {
  max-width: 660px;
  margin: 20px 0 0;
  color: #fff;
  font-family: var(--patient-font-display);
  font-size: clamp(38px, 5vw, 68px);
  font-weight: 650;
  letter-spacing: -0.035em;
  line-height: 1.08;
}

.hero-copy h1 span {
  display: block;
  margin-top: 8px;
  color: #f4b296;
}

.hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 0;
}

.hero-actions :deep(.el-button) {
  min-height: 48px;
  padding-inline: 22px;
  border-radius: 12px;
}

.patient-home .home-hero .hero-copy .hero-actions :deep(.el-button.el-button--primary) {
  --el-button-text-color: var(--patient-ink);
  --el-button-bg-color: #f3ad90;
  --el-button-border-color: #f3ad90;
  --el-button-hover-text-color: var(--patient-ink);
  --el-button-hover-bg-color: #ffc1a8;
  --el-button-hover-border-color: #ffc1a8;
  color: var(--patient-ink);
  background: #f3ad90;
  border-color: #f3ad90;
  box-shadow: none;
}

.hero-actions :deep(.el-button--default) {
  color: #fff;
  background: rgba(8, 43, 39, 0.45);
  border-color: rgba(255, 255, 255, 0.48);
}

.hero-fact {
  display: grid;
  grid-template-columns: auto 1fr auto;
  align-items: center;
  gap: 10px;
  width: 100%;
  max-width: none;
  margin-top: 16px;
  padding: 13px 15px;
  color: #e0eeeb;
  text-align: left;
  background: rgba(8, 43, 39, 0.7);
  border: 1px solid rgba(255, 255, 255, 0.22);
  border-radius: 13px;
  cursor: pointer;
  font: inherit;
  font-size: 12px;
  transition: border-color 0.18s ease, transform 0.18s ease;
}

.hero-fact:hover {
  border-color: var(--patient-teal);
  transform: translateY(-2px);
}

.hero-fact strong {
  color: #f5b498;
  font-size: 12px;
  white-space: nowrap;
}

.fact-dot {
  width: 8px;
  height: 8px;
  background: #f4b296;
  border-radius: 50%;
}

.home-hero :deep(.carousel-arrow) {
  top: 84px;
  transform: none;
}

.home-hero :deep(.carousel-arrow:hover) {
  transform: scale(1.05);
}

.home-hero :deep(.carousel-arrow.previous) {
  right: 72px;
  left: auto;
}

.home-hero :deep(.carousel-arrow.next) {
  right: 20px;
}

.journey-section,
.overview-section,
.service-section,
.hospital-banner {
  margin-top: 72px;
}

.section-heading,
.panel-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 22px;
}

.section-heading h2,
.panel-heading h2,
.hospital-copy h2 {
  margin: 0;
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: clamp(24px, 3vw, 36px);
  font-weight: 650;
  letter-spacing: -0.035em;
  line-height: 1.22;
  text-wrap: balance;
}

.section-description {
  max-width: 560px;
  margin: 8px 0 0;
  color: var(--patient-muted);
  font-size: 14px;
  line-height: 1.7;
}

.text-link {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 7px;
  min-height: 44px;
  color: var(--patient-teal);
  font-size: 13px;
  font-weight: 700;
  text-decoration: none;
}

.text-link span {
  transition: transform 0.18s ease;
}

.text-link:hover span {
  transform: translateX(3px);
}

.journey-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.journey-card {
  position: relative;
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 16px;
  min-height: 190px;
  padding: 24px;
  overflow: hidden;
  color: inherit;
  text-align: left;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 20px;
  cursor: pointer;
  font: inherit;
  transition: transform 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease;
}

.journey-card:hover {
  border-color: #a8c6be;
  box-shadow: 0 17px 38px rgba(19, 63, 56, 0.09);
  transform: translateY(-3px);
}

.journey-number {
  position: absolute;
  top: 18px;
  right: 20px;
  color: #d8dfda;
  font-family: var(--patient-font-display);
  font-size: 36px;
  font-weight: 700;
}

.journey-icon {
  width: 52px;
  height: 52px;
}

.journey-copy {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding-right: 28px;
}

.journey-copy strong {
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: 20px;
}

.journey-copy small {
  color: var(--patient-muted);
  font-size: 13px;
  line-height: 1.7;
}

.journey-action {
  grid-column: 1 / -1;
  align-self: end;
  color: var(--patient-teal);
  font-size: 12px;
  font-weight: 700;
}

.journey-action i {
  margin-left: 4px;
  font-style: normal;
}

.overview-section {
  display: grid;
  grid-template-columns: 250px minmax(0, 1fr);
  gap: 16px;
  align-items: stretch;
}

.status-column {
  display: grid;
  gap: 10px;
}

.status-card {
  display: flex;
  min-height: 132px;
  flex-direction: column;
  align-items: flex-start;
  padding: 18px;
  color: inherit;
  text-align: left;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 18px;
  cursor: pointer;
  font: inherit;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.status-card:hover {
  box-shadow: 0 15px 32px rgba(19, 63, 56, 0.09);
  transform: translateY(-2px);
}

.status-card.teal {
  color: #fff;
  background: var(--patient-teal);
  border-color: var(--patient-teal);
}

.status-card.orange {
  background: var(--patient-orange-wash);
  border-color: #efd3c3;
}

.status-card.pale {
  background: #eef1e9;
}

.status-card > span {
  font-size: 12px;
  font-weight: 650;
  opacity: 0.78;
}

.status-card strong {
  margin-top: 3px;
  font-size: 31px;
  line-height: 1;
  font-variant-numeric: tabular-nums;
}

.status-card small {
  margin-top: 5px;
  font-size: 12px;
  line-height: 1.45;
  opacity: 0.82;
}

.status-card i {
  margin-top: auto;
  font-size: 12px;
  font-style: normal;
  font-weight: 700;
}

.recent-panel {
  min-width: 0;
  padding: 24px;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 20px;
  box-shadow: 0 10px 34px rgba(19, 59, 53, 0.05);
}

.panel-heading {
  align-items: center;
  margin-bottom: 16px;
}

.panel-heading h2 {
  font-size: 28px;
}

.recent-empty {
  display: flex;
  align-items: center;
  gap: 15px;
  min-height: 260px;
  padding: 28px;
  background: #f5f7f2;
  border: 1px dashed #cbd9d4;
  border-radius: 15px;
}

.recent-empty img {
  width: 54px;
  height: 54px;
}

.recent-empty div {
  flex: 1;
}

.recent-empty strong {
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: 18px;
}

.recent-empty p {
  margin: 6px 0 0;
  color: var(--patient-muted);
  font-size: 13px;
}

.recent-mobile-list {
  display: none;
}

.recent-table :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.service-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.service-card {
  display: flex;
  align-items: center;
  gap: 14px;
  min-height: 104px;
  padding: 18px;
  color: inherit;
  text-align: left;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 17px;
  cursor: pointer;
  font: inherit;
  transition: border-color 0.2s ease, transform 0.2s ease, box-shadow 0.2s ease;
}

.service-card:hover {
  border-color: #a8c6be;
  box-shadow: 0 14px 30px rgba(19, 63, 56, 0.08);
  transform: translateY(-2px);
}

.service-card img {
  flex: 0 0 auto;
  width: 48px;
  height: 48px;
}

.service-card > span {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 5px;
}

.service-card strong {
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: 17px;
}

.service-card small {
  color: var(--patient-muted);
  font-size: 12px;
  line-height: 1.5;
}

.service-card > i {
  color: var(--patient-teal);
  font-size: 18px;
  font-style: normal;
}

.hospital-banner {
  display: grid;
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.1fr);
  height: 360px;
  min-height: 360px;
  overflow: hidden;
  background: #e8ede5;
  border: 1px solid #d8e0d8;
  border-radius: 24px;
}

.hospital-photo {
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.hospital-photo img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: 70% center;
  transition: transform 0.7s cubic-bezier(0.22, 1, 0.36, 1);
}

.hospital-banner:hover .hospital-photo img {
  transform: scale(1.025);
}

.hospital-copy {
  align-self: center;
  padding: clamp(28px, 5vw, 58px);
}

.hospital-copy h2 {
  max-width: 620px;
}

.hospital-copy p {
  max-width: 560px;
  margin: 16px 0 22px;
  color: var(--patient-muted-strong);
  font-size: 14px;
  line-height: 1.8;
}

@media (max-width: 980px) {
  .hero-copy {
    grid-template-columns: 1fr;
    gap: 24px;
  }

  .journey-grid,
  .service-grid {
    grid-template-columns: 1fr;
  }

  .journey-card {
    min-height: 160px;
  }

  .overview-section {
    grid-template-columns: 1fr;
  }

  .status-column {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 760px) {
  .home-hero {
    min-height: 640px;
    border-radius: 22px;
  }

  .hero-copy {
    gap: 20px;
    padding: 30px 20px 24px;
  }

  .hero-copy h1 {
    font-size: 39px;
  }

  .hero-actions {
    display: grid;
  }

  .hero-actions :deep(.el-button) {
    width: 100%;
    margin-left: 0;
  }

  .hero-fact {
    grid-template-columns: auto 1fr;
  }

  .hero-fact strong {
    grid-column: 2;
  }

  .hero-photo {
    height: 100%;
  }

  .journey-section,
  .overview-section,
  .service-section,
  .hospital-banner {
    margin-top: 52px;
  }

  .section-heading {
    align-items: flex-start;
    flex-direction: column;
    gap: 4px;
  }

  .section-heading h2 {
    font-size: 27px;
  }

  .status-column {
    grid-template-columns: 1fr;
  }

  .status-card {
    min-height: 116px;
  }

  .recent-panel {
    padding: 18px;
  }

  .recent-table {
    display: none;
  }

  .recent-mobile-list {
    display: grid;
    gap: 8px;
  }

  .recent-mobile-item {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    min-height: 68px;
    padding: 12px;
    color: inherit;
    text-align: left;
    background: #f5f7f2;
    border: 1px solid var(--patient-line);
    border-radius: 12px;
    cursor: pointer;
    font: inherit;
  }

  .recent-mobile-item > span {
    display: flex;
    min-width: 0;
    flex: 1;
    flex-direction: column;
    gap: 5px;
  }

  .recent-mobile-item strong,
  .recent-mobile-item small {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .recent-mobile-item small {
    overflow: visible;
    line-height: 1.5;
    text-overflow: clip;
    white-space: normal;
  }

  .recent-mobile-item strong {
    color: var(--patient-ink);
    font-size: 13px;
  }

  .recent-mobile-item small {
    color: var(--patient-muted);
    font-size: 12px;
  }

  .recent-empty {
    align-items: flex-start;
    min-height: 220px;
    flex-direction: column;
  }

  .recent-empty :deep(.el-button) {
    width: 100%;
  }

  .hospital-banner {
    grid-template-columns: 1fr;
    height: auto;
    min-height: 0;
  }

  .hospital-photo {
    height: 240px;
    min-height: 0;
  }

  .hospital-copy {
    padding: 28px 22px;
  }

  .hospital-copy :deep(.el-button) {
    width: 100%;
  }
}

@media (max-width: 420px) {
  .hero-copy h1 {
    font-size: 34px;
  }

  .hero-message > p {
    font-size: 14px;
  }

  .hero-photo {
    height: 100%;
  }
}
</style>
