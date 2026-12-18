<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { hospitalApi } from '../../api/hospital'
import consultationPhoto from '../../assets/illustrations/hospital.webp'
import medicalTeamPhoto from '../../assets/illustrations/medical-team.webp'
import articleChronic from '../../assets/illustrations/article-chronic.webp'
import articleVaccine from '../../assets/illustrations/article-vaccine.webp'
import articleDiet from '../../assets/illustrations/article-diet.webp'
import articleExercise from '../../assets/illustrations/article-exercise.webp'
import AppEmptyState from '../../components/AppEmptyState.vue'
import bookingIcon from '../../assets/images/patient/booking.svg'
import appointmentsIcon from '../../assets/images/patient/appointments.svg'
import paymentIcon from '../../assets/images/patient/payment.svg'
import profileIcon from '../../assets/images/patient/profile.svg'

const router = useRouter()
const loading = ref(false)
const portal = ref({ info: null, announcements: [] })
const selectedNotice = ref(null)
const noticeVisible = ref(false)
const activeCategory = ref('全部')

const features = computed(() => {
  const value = portal.value.info?.features || ''
  return value
    .split(/[\n；;]+/)
    .map((item) => item.trim())
    .filter(Boolean)
})

const categories = computed(() => {
  const values = portal.value.announcements
    .map((notice) => notice.category)
    .filter(Boolean)
  return ['全部', ...new Set(values)]
})

const filteredAnnouncements = computed(() => {
  if (activeCategory.value === '全部') {
    return portal.value.announcements
  }
  return portal.value.announcements.filter(
    (notice) => notice.category === activeCategory.value
  )
})

const featuredNotice = computed(() => {
  const announcements = portal.value.announcements || []
  return announcements.find((notice) => notice.isTop === 1) || announcements[0] || null
})

const publicPhone = computed(() => {
  const value = portal.value.info?.phone || ''
  return value && !value.includes('请管理员') ? value : '请咨询服务台'
})

const publicEmergencyPhone = computed(() => {
  const value = portal.value.info?.emergencyPhone || ''
  return value && !value.includes('请管理员') ? value : ''
})

const remainingNotices = computed(() => {
  const first = featuredNotice.value
  if (!first) {
    return []
  }
  if (activeCategory.value === '全部') {
    return portal.value.announcements.filter((notice) => notice.id !== first.id)
  }
  return filteredAnnouncements.value.filter((notice) => notice.id !== first.id)
})

const showFeatured = computed(() => {
  const first = featuredNotice.value
  if (!first) {
    return false
  }
  return activeCategory.value === '全部' || activeCategory.value === first.category
})

const carePath = [
  {
    label: '第一步',
    title: '在线预约挂号',
    description: '先选择科室和日期，再确认仍有号源的医生时段。',
    action: '选择号源',
    path: '/patient/booking',
    icon: bookingIcon
  },
  {
    label: '第二步',
    title: '查看就诊安排',
    description: '在“我的挂号”核对时间、医生和当前候诊状态。',
    action: '我的挂号',
    path: '/patient/appointments',
    icon: appointmentsIcon
  },
  {
    label: '第三步',
    title: '缴费与查看处方',
    description: '线上缴费后查看取药进度，也能放大阅读完整处方笺。',
    action: '缴费取药',
    path: '/patient/prescriptions',
    icon: paymentIcon
  }
]

async function load() {
  loading.value = true
  try {
    portal.value = (await hospitalApi.portal()) || portal.value
  } catch {
    portal.value = portal.value || {}
  } finally {
    loading.value = false
  }
}

function openNotice(notice) {
  selectedNotice.value = notice
  noticeVisible.value = true
}

function selectCategory(category) {
  activeCategory.value = category
}

function formatDate(value) {
  return value ? String(value).slice(0, 10) : '—'
}

function formatMonthDay(value) {
  const date = formatDate(value)
  return date === '—' ? date : date.slice(5)
}

function articleCover(item) {
  const title = item?.title || ''
  if (/高血压|糖尿病|慢病|指标/.test(title)) return articleChronic
  if (/流感|疫苗|发热/.test(title)) return articleVaccine
  if (/饮食|营养/.test(title)) return articleDiet
  if (/腰痛|运动|保健/.test(title)) return articleExercise
  return [articleChronic, articleVaccine, articleDiet, articleExercise][Number(item?.id || 0) % 4]
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="hospital-page">
    <template v-if="portal.info">
      <section class="hospital-hero">
        <div class="hero-copy">
          <span class="hero-eyebrow">{{ portal.info.levelName || '社区医疗服务' }}</span>
          <h1>{{ portal.info.hospitalName }}</h1>
          <p class="hero-subtitle">{{ portal.info.subtitle }}</p>
          <p class="hero-description">
            面向社区居民提供常见病诊疗、健康管理、慢病随访与用药指导，把门诊、药房、收费和线上服务连成一条清楚的就医路径。
          </p>
          <div class="hero-actions">
            <el-button type="primary" size="large" @click="router.push('/patient/booking')">
              在线预约挂号
            </el-button>
            <el-button size="large" @click="router.push('/patient/prescriptions')">
              查看缴费取药
            </el-button>
          </div>
          <div class="hero-facts">
            <span><strong>{{ features.length }}</strong> 项服务特色</span>
            <span><strong>{{ portal.announcements.length }}</strong> 条服务公告</span>
            <span><strong>线上</strong> 全流程自助</span>
          </div>
        </div>
        <div class="hospital-main-photo">
          <img
            :src="consultationPhoto"
            alt="社区医院就医服务插画"
            width="1600"
            height="1066"
            loading="lazy"
            decoding="async"
          />
        </div>

      </section>

      <section class="quick-grid" aria-label="医院基本信息">
        <article class="quick-card">
          <span class="quick-index">01</span>
          <div>
            <small>医院地址</small>
            <strong>{{ portal.info.address || '请查看最新公告' }}</strong>
          </div>
        </article>
        <article class="quick-card">
          <span class="quick-index">02</span>
          <div>
            <small>门诊时间</small>
            <strong>{{ portal.info.serviceHours || '请咨询医院' }}</strong>
          </div>
        </article>
        <article class="quick-card">
          <span class="quick-index">03</span>
          <div>
            <small>咨询电话</small>
            <strong>{{ publicPhone }}</strong>
          </div>
        </article>
        <article class="quick-card">
          <span class="quick-index">04</span>
          <div>
            <small>挂号缴费</small>
            <strong>{{ portal.info.registrationHours || '请咨询服务台' }}</strong>
          </div>
        </article>
      </section>

      <section class="team-section" aria-labelledby="team-title">
        <div class="team-photo">
          <img
            :src="medicalTeamPhoto"
            alt="社区医院医护团队协作插画"
            width="1600"
            height="1066"
            loading="lazy"
            decoding="async"
          />
        </div>
        <div class="team-copy">
          <span>医护团队与科室协作</span>
          <h2 id="team-title">从首诊到随访，由同一支团队衔接</h2>
          <p>医生、药师、护理和收费人员围绕同一位居民协作，让检查、用药与复诊信息连续可查。</p>
          <ul v-if="features.length">
            <li v-for="item in features.slice(0, 4)" :key="item">{{ item }}</li>
          </ul>
        </div>
      </section>

      <section class="story-section">
        <div class="story-copy">
          <h2>家门口的连续性医疗服务</h2>
          <p class="story-introduction">
            {{ portal.info.introduction || '医院简介正在完善中。' }}
          </p>

          <div v-if="features.length" class="feature-list">
            <article v-for="(feature, index) in features" :key="feature" class="feature-item">
              <span>{{ String(index + 1).padStart(2, '0') }}</span>
              <strong>{{ feature }}</strong>
            </article>
          </div>

          <div class="story-actions">
            <el-button type="primary" @click="router.push('/patient/booking')">
              预约门诊
            </el-button>
            <button type="button" class="text-action" @click="router.push('/patient/profile')">
              完善个人健康资料 <span aria-hidden="true">→</span>
            </button>
          </div>
        </div>
      </section>

      <section class="care-section">
        <div class="section-heading">
          <div>
            <h2>到院前后，都能找到下一步</h2>
          </div>
          <p>预约、就诊和缴费分别对应患者端入口，进度发生变化时可以随时回来查看。</p>
        </div>

        <div class="care-grid">
          <button
            v-for="item in carePath"
            :key="item.path"
            type="button"
            class="care-card"
            @click="router.push(item.path)"
          >
            <span class="care-label">{{ item.label }}</span>
            <img :src="item.icon" alt="" />
            <span class="care-copy">
              <strong>{{ item.title }}</strong>
              <small>{{ item.description }}</small>
            </span>
            <span class="care-action">{{ item.action }} <i aria-hidden="true">→</i></span>
          </button>
        </div>
      </section>

      <section class="notice-section">
        <div class="notice-heading">
          <div>
            <h2>服务动态与就医提醒</h2>
            <p>门诊时间、就诊提醒和便民流程有调整时，会集中发布在这里。</p>
          </div>
          <div class="category-filter" aria-label="公告分类">
            <button
              v-for="category in categories"
              :key="category"
              type="button"
              :class="{ active: activeCategory === category }"
              @click="selectCategory(category)"
            >
              {{ category }}
            </button>
          </div>
        </div>

        <div class="notice-content">
          <button
            v-if="showFeatured && featuredNotice"
            type="button"
            class="featured-notice"
            @click="openNotice(featuredNotice)"
          >
            <span class="featured-label">
              <i>{{ featuredNotice.isTop === 1 ? '置顶提醒' : '最新公告' }}</i>
              {{ featuredNotice.category }}
            </span>
            <span class="featured-date">
              <strong>{{ formatMonthDay(featuredNotice.publishTime) }}</strong>
              <small>{{ formatDate(featuredNotice.publishTime).slice(0, 4) }}</small>
            </span>
            <span class="featured-copy">
              <strong>{{ featuredNotice.title }}</strong>
              <small>{{ featuredNotice.summary || featuredNotice.content }}</small>
            </span>
            <span class="featured-action">阅读公告 <i aria-hidden="true">↗</i></span>
          </button>

          <div v-if="remainingNotices.length" class="notice-list">
            <button
              v-for="notice in remainingNotices"
              :key="notice.id"
              type="button"
              class="notice-item"
              @click="openNotice(notice)"
            >
              <span class="notice-date">
                <strong>{{ formatMonthDay(notice.publishTime) }}</strong>
                <small>{{ formatDate(notice.publishTime).slice(0, 4) }}</small>
              </span>
              <span class="notice-copy">
                <span v-if="notice.category === '科普'" class="notice-cover">
                  <img :src="articleCover(notice)" :alt="`${notice.title}封面`" loading="lazy" decoding="async" />
                </span>
                <span class="notice-meta">
                  <el-tag v-if="notice.isTop === 1" type="danger" size="small">置顶</el-tag>
                  <span>{{ notice.category }}</span>
                </span>
                <strong>{{ notice.title }}</strong>
                <small>{{ notice.summary || notice.content }}</small>
              </span>
              <span class="notice-arrow" aria-hidden="true">→</span>
            </button>
          </div>

          <AppEmptyState
            v-if="!filteredAnnouncements.length"
            compact
            title="该分类暂无内容"
            description="可以切换其他分类查看医院动态和健康科普。"
          />
        </div>
      </section>

      <section class="guide-section">
        <div class="guide-heading">
          <h2>出发前，把这些信息看清楚</h2>
        </div>
        <div class="guide-grid">
          <article class="guide-card">
            <span class="guide-number">A</span>
            <small>门诊安排</small>
            <h3>先确认服务时间</h3>
            <p>{{ portal.info.serviceHours || '门诊时间请查看最新公告。' }}</p>
            <p>{{ portal.info.registrationHours || '挂号与缴费时间请咨询服务台。' }}</p>
          </article>
          <article class="guide-card">
            <span class="guide-number">B</span>
            <small>到院方式</small>
            <h3>按门诊入口进入</h3>
            <p>{{ portal.info.transport || '请从医院门诊入口进入。' }}</p>
            <p>{{ portal.info.address || '医院地址请查看最新公告。' }}</p>
          </article>
          <article class="guide-card">
            <span class="guide-number">C</span>
            <small>联系与协助</small>
            <h3>需要帮助时</h3>
            <p>咨询电话：{{ publicPhone }}</p>
            <p v-if="publicEmergencyPhone">
              值班电话：{{ publicEmergencyPhone }}
            </p>
            <el-button plain @click="router.push('/patient/profile')">检查个人资料</el-button>
          </article>
        </div>
      </section>
    </template>

    <el-dialog
      v-model="noticeVisible"
      title="医院公告"
      width="min(680px, calc(100vw - 28px))"
      append-to-body
    >
      <article v-if="selectedNotice" class="notice-detail">
        <div class="detail-meta">
          <el-tag v-if="selectedNotice.isTop === 1" type="danger" size="small">置顶公告</el-tag>
          <el-tag type="info" size="small">{{ selectedNotice.category }}</el-tag>
          <span>{{ selectedNotice.publishTime }}</span>
        </div>
        <h2>{{ selectedNotice.title }}</h2>
        <p v-if="selectedNotice.summary" class="detail-summary">{{ selectedNotice.summary }}</p>
        <div class="detail-content">{{ selectedNotice.content }}</div>
      </article>
      <template #footer>
        <el-button type="primary" @click="noticeVisible = false">我知道了</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.hospital-page {
  padding-bottom: 16px;
}

.hospital-hero {
  display: grid;
  grid-template-columns: minmax(0, 1.08fr) minmax(350px, 0.92fr);
  gap: clamp(28px, 5vw, 70px);
  align-items: center;
  min-height: 510px;
  padding: clamp(34px, 5vw, 64px);
  overflow: hidden;
  background: var(--patient-ink);
  border-radius: 28px;
  box-shadow: 0 22px 70px rgba(15, 58, 52, 0.16);
}

.hero-copy {
  position: relative;
  z-index: 1;
}

.hero-eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  color: #9bd5ca;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.08em;
}

.hero-eyebrow::before {
  width: 24px;
  height: 1px;
  background: var(--patient-orange);
  content: "";
}

.hero-copy h1 {
  max-width: 680px;
  margin: 20px 0 0;
  color: #ffffff;
  font-family: var(--patient-font-display);
  font-size: clamp(40px, 5vw, 66px);
  font-weight: 650;
  letter-spacing: -0.035em;
  line-height: 1.08;
}

.hero-subtitle {
  margin: 17px 0 0;
  color: #f5cfbd;
  font-family: var(--patient-font-display);
  font-size: 21px;
}

.hero-description {
  max-width: 590px;
  margin: 17px 0 0;
  color: #bcd4cf;
  font-size: 15px;
  line-height: 1.85;
}

.hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 27px;
}

.hero-actions :deep(.el-button) {
  min-height: 48px;
  margin-left: 0;
  border-radius: 12px;
}

.hero-actions :deep(.el-button--primary) {
  color: var(--patient-ink);
  background: #f3ad8f;
  border-color: #f3ad8f;
  box-shadow: none;
}

.hero-actions :deep(.el-button--default) {
  color: #fff;
  background: transparent;
  border-color: rgba(255, 255, 255, 0.25);
}

.hero-facts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 22px;
  margin-top: 29px;
  padding-top: 19px;
  color: #9bb8b2;
  border-top: 1px solid rgba(255, 255, 255, 0.12);
  font-size: 12px;
}

.hero-facts span {
  display: inline-flex;
  align-items: baseline;
  gap: 5px;
}

.hero-facts strong {
  color: #fff;
  font-size: 15px;
}

.hero-visual {
  position: relative;
  min-height: 380px;
}

.hero-photo {
  position: absolute;
  inset: 0 0 46px 0;
  overflow: hidden;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: var(--radius-hero);
}

.hero-photo > img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: 58% center;
}

.hero-card {
  position: absolute;
  z-index: 2;
  bottom: 0;
  left: -20px;
  width: min(330px, 86%);
  padding: 18px;
  color: var(--patient-ink);
  background: var(--patient-paper);
  border: 1px solid var(--line-strong);
  border-radius: var(--radius-card);
  box-shadow: 0 18px 44px rgba(0, 0, 0, 0.2);
}

.hero-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: var(--patient-teal);
  font-size: 12px;
  font-weight: 700;
}

.hero-card-head i {
  width: 7px;
  height: 7px;
  background: #64b7a7;
  border-radius: 50%;
  box-shadow: 0 0 0 4px #e1f2ed;
}

.hero-card > strong {
  display: block;
  margin-top: 10px;
  font-size: 13px;
  line-height: 1.55;
}

.hero-card p {
  margin: 7px 0 0;
  color: var(--patient-muted);
  font-size: 12px;
  line-height: 1.5;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-top: 16px;
}

.quick-card {
  display: flex;
  align-items: flex-start;
  gap: 13px;
  min-height: 106px;
  padding: 18px;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 17px;
}

.quick-index {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  width: 34px;
  height: 34px;
  color: var(--patient-teal);
  background: var(--patient-teal-wash);
  border-radius: 10px;
  font-family: var(--patient-font-display);
  font-size: 11px;
  font-weight: 700;
}

.quick-card div {
  min-width: 0;
}

.quick-card small {
  display: block;
  margin-bottom: 5px;
  color: var(--patient-muted);
  font-size: 12px;
}

.quick-card strong {
  display: block;
  color: var(--patient-ink);
  font-size: 13px;
  line-height: 1.55;
}

.story-section,
.care-section,
.notice-section,
.guide-section {
  margin-top: 82px;
}

.story-section {
  display: grid;
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.1fr);
  gap: clamp(26px, 5vw, 70px);
  align-items: center;
}

.story-visual {
  position: relative;
  min-height: 500px;
  overflow: hidden;
  border-radius: 22px 110px 22px 22px;
}

.story-visual > img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
  transition: transform 0.7s cubic-bezier(0.22, 1, 0.36, 1);
}

.story-visual:hover > img {
  transform: scale(1.025);
}

.story-seal {
  position: absolute;
  right: 20px;
  bottom: 20px;
  display: flex;
  min-width: 170px;
  flex-direction: column;
  padding: 15px 17px;
  color: #fff;
  background: rgba(18, 56, 50, 0.92);
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 13px;
  backdrop-filter: blur(10px);
}

.story-seal strong {
  font-family: var(--patient-font-display);
  font-size: 17px;
}

.story-seal span {
  margin-top: 4px;
  color: #b7d4cf;
  font-size: 12px;
}

.story-copy h2,
.section-heading h2,
.notice-heading h2,
.guide-heading h2 {
  margin: 0;
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: clamp(29px, 3.6vw, 44px);
  font-weight: 650;
  letter-spacing: -0.03em;
  line-height: 1.18;
  text-wrap: balance;
}

.story-introduction {
  margin: 22px 0 0;
  color: var(--patient-muted-strong);
  font-size: 15px;
  line-height: 2;
  white-space: pre-wrap;
}

.feature-list {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 9px;
  margin-top: 27px;
}

.feature-item {
  display: flex;
  align-items: center;
  gap: 11px;
  min-height: 60px;
  padding: 12px 14px;
  background: #eef3ee;
  border: 1px solid #d9e2da;
  border-radius: 13px;
}

.feature-item span {
  color: var(--patient-orange);
  font-family: var(--patient-font-display);
  font-size: 11px;
  font-weight: 700;
}

.feature-item strong {
  color: var(--patient-ink);
  font-size: 13px;
  line-height: 1.5;
}

.story-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 18px;
  margin-top: 25px;
}

.text-action {
  min-height: 44px;
  padding: 0;
  color: var(--patient-teal);
  background: transparent;
  border: 0;
  cursor: pointer;
  font: inherit;
  font-size: 13px;
  font-weight: 700;
}

.text-action span {
  display: inline-block;
  margin-left: 5px;
  transition: transform 0.18s ease;
}

.text-action:hover span {
  transform: translateX(3px);
}

.section-heading,
.notice-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 30px;
  margin-bottom: 24px;
}

.section-heading > p,
.notice-heading > div > p {
  max-width: 520px;
  margin: 0;
  color: var(--patient-muted);
  font-size: 14px;
  line-height: 1.75;
}

.care-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.care-card {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 15px;
  min-height: 205px;
  padding: 24px;
  color: inherit;
  text-align: left;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 20px;
  cursor: pointer;
  font: inherit;
  transition: border-color 0.2s ease, box-shadow 0.2s ease, transform 0.2s ease;
}

.care-card:hover {
  border-color: #9abdb4;
  box-shadow: 0 17px 38px rgba(11, 61, 145, 0.09);
  transform: translateY(-3px);
}

.care-label {
  position: absolute;
  opacity: 0;
  pointer-events: none;
}

.care-card img {
  width: 50px;
  height: 50px;
}

.care-copy {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.care-copy strong {
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: 19px;
}

.care-copy small {
  color: var(--patient-muted);
  font-size: 13px;
  line-height: 1.7;
}

.care-action {
  grid-column: 1 / -1;
  align-self: end;
  color: var(--patient-teal);
  font-size: 12px;
  font-weight: 700;
}

.care-action i {
  margin-left: 4px;
  font-style: normal;
}

.notice-section {
  padding: clamp(26px, 4vw, 48px);
  background: #eef5ff;
  border: 1px solid #d6e4f7;
  border-radius: 12px;
}

.notice-heading {
  align-items: flex-start;
}

.category-filter {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 7px;
}

.category-filter button {
  min-height: 44px;
  padding: 0 14px;
  color: var(--patient-muted-strong);
  background: rgba(255, 255, 255, 0.62);
  border: 1px solid #cfdef3;
  border-radius: 999px;
  cursor: pointer;
  font: inherit;
  font-size: 12px;
  font-weight: 650;
  transition: color 0.18s ease, background-color 0.18s ease, border-color 0.18s ease;
}

.category-filter button:hover,
.category-filter button.active {
  color: #fff;
  background: var(--patient-teal);
  border-color: var(--patient-teal);
}

.notice-content {
  display: grid;
  gap: 12px;
}

.featured-notice {
  display: grid;
  grid-template-columns: auto auto 1fr auto;
  gap: 21px;
  align-items: center;
  width: 100%;
  min-height: 150px;
  padding: 24px;
  color: inherit;
  text-align: left;
  background: var(--patient-ink);
  border: 0;
  border-radius: 12px;
  cursor: pointer;
  font: inherit;
  transition: box-shadow 0.2s ease, transform 0.2s ease;
}

.featured-notice:hover {
  box-shadow: 0 18px 40px rgba(13, 52, 47, 0.2);
  transform: translateY(-2px);
}

.featured-label {
  display: flex;
  max-width: 74px;
  flex-direction: column;
  gap: 8px;
  color: #bcd8fa;
  font-size: 11px;
}

.featured-label i {
  display: inline-flex;
  width: fit-content;
  padding: 5px 8px;
  color: var(--patient-ink);
  background: #b9d7ff;
  border-radius: 999px;
  font-style: normal;
  font-weight: 700;
}

.featured-date,
.notice-date {
  display: flex;
  align-items: center;
  flex-direction: column;
  justify-content: center;
}

.featured-date {
  width: 68px;
  height: 68px;
  color: #fff;
  border: 1px solid rgba(255, 255, 255, 0.15);
  border-radius: 14px;
}

.featured-date strong {
  font-size: 17px;
}

.featured-date small {
  margin-top: 2px;
  color: #a9c8ee;
  font-size: 11px;
}

.featured-copy {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 8px;
}

.featured-copy strong {
  color: #fff;
  font-family: var(--patient-font-display);
  font-size: 21px;
}

.featured-copy small {
  color: #c4dbf7;
  font-size: 12px;
  line-height: 1.65;
}

.featured-action {
  color: #8fc1ff;
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
}

.featured-action i {
  margin-left: 4px;
  font-style: normal;
}

.notice-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.notice-item {
  display: grid;
  grid-template-columns: auto 1fr auto;
  gap: 15px;
  align-items: center;
  min-height: 132px;
  padding: 19px;
  color: inherit;
  text-align: left;
  background: var(--patient-paper);
  border: 1px solid #dce6f3;
  border-radius: 17px;
  cursor: pointer;
  font: inherit;
  transition: border-color 0.2s ease, box-shadow 0.2s ease, transform 0.2s ease;
}

.notice-item:hover {
  border-color: #9ebdb6;
  box-shadow: 0 14px 30px rgba(11, 61, 145, 0.08);
  transform: translateY(-2px);
}

.notice-cover { display:block;height:112px;margin-bottom:11px;overflow:hidden;background:#e8f1ff;border-radius:9px }
.notice-cover img { display:block;width:100%;height:100%;object-fit:cover }

.notice-date {
  width: 58px;
  height: 58px;
  color: var(--patient-teal);
  background: var(--patient-teal-wash);
  border-radius: 13px;
}

.notice-date strong {
  font-size: 13px;
}

.notice-date small {
  margin-top: 2px;
  color: var(--patient-muted);
  font-size: 11px;
}

.notice-copy {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 6px;
}

.notice-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--patient-orange-deep);
  font-size: 12px;
  font-weight: 650;
}

.notice-copy > strong {
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: 16px;
}

.notice-copy > small {
  display: -webkit-box;
  overflow: hidden;
  color: var(--patient-muted);
  font-size: 12px;
  line-height: 1.55;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.notice-arrow {
  color: var(--patient-teal);
  font-size: 16px;
}

.guide-section {
  padding: clamp(28px, 4vw, 48px);
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 12px;
}

.guide-heading {
  margin-bottom: 24px;
}

.guide-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.guide-card {
  position: relative;
  min-height: 230px;
  padding: 23px;
  overflow: hidden;
  background: #f7faff;
  border: 1px solid #e3ebf5;
  border-radius: 12px;
}

.guide-number {
  position: absolute;
  top: 18px;
  right: 19px;
  color: #d8e3f1;
  font-family: var(--patient-font-display);
  font-size: 34px;
  font-weight: 700;
}

.guide-card > small {
  color: var(--accent);
  font-size: 12px;
  font-weight: 700;
}

.guide-card h3 {
  margin: 12px 0 15px;
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: 19px;
}

.guide-card p {
  margin: 8px 0 0;
  color: var(--patient-muted);
  font-size: 13px;
  line-height: 1.7;
}

.guide-card :deep(.el-button) {
  margin-top: 15px;
}

.detail-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  color: #909399;
  font-size: 12px;
}

.notice-detail h2 {
  margin: 18px 0 10px;
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: 24px;
  line-height: 1.45;
}

.detail-summary {
  margin: 0 0 18px;
  padding: 12px 14px;
  color: #52606d;
  background: var(--patient-teal-wash);
  border: 1px solid #c8ded7;
  border-radius: 10px;
  line-height: 1.7;
}

.detail-content {
  min-height: 120px;
  color: #4b5563;
  font-size: 15px;
  line-height: 2;
  white-space: pre-wrap;
}

@media (max-width: 1020px) {
  .hospital-hero,
  .story-section {
    grid-template-columns: 1fr;
  }

  .hero-visual {
    min-height: 360px;
  }

  .quick-grid {
    grid-template-columns: 1fr 1fr;
  }

  .story-visual {
    min-height: 380px;
  }

  .care-grid,
  .guide-grid {
    grid-template-columns: 1fr;
  }

  .care-card {
    min-height: 165px;
  }

  .section-heading,
  .notice-heading {
    align-items: flex-start;
    flex-direction: column;
  }

  .category-filter {
    justify-content: flex-start;
  }
}

@media (max-width: 700px) {
  .hospital-hero {
    min-height: auto;
    padding: 28px 21px 24px;
    border-radius: 22px;
  }

  .hero-copy h1 {
    font-size: 39px;
  }

  .hero-subtitle {
    font-size: 18px;
  }

  .hero-actions {
    display: grid;
  }

  .hero-actions :deep(.el-button) {
    width: 100%;
  }

  .hero-visual {
    min-height: 310px;
  }

  .hero-photo {
    border-radius: 80px 20px 20px 20px;
  }

  .hero-card {
    left: 8px;
    width: 88%;
  }

  .quick-grid {
    grid-template-columns: 1fr;
  }

  .quick-card {
    min-height: 86px;
  }

  .story-section,
  .care-section,
  .notice-section,
  .guide-section {
    margin-top: 56px;
  }

  .story-visual {
    min-height: 300px;
    border-radius: 20px 70px 20px 20px;
  }

  .feature-list {
    grid-template-columns: 1fr;
  }

  .story-actions {
    align-items: stretch;
    flex-direction: column;
  }

  .story-actions :deep(.el-button) {
    width: 100%;
  }

  .section-heading h2,
  .notice-heading h2,
  .story-copy h2,
  .guide-heading h2 {
    font-size: 29px;
  }

  .notice-section,
  .guide-section {
    padding: 23px 17px;
    border-radius: 21px;
  }

  .featured-notice {
    grid-template-columns: auto 1fr;
    gap: 15px;
    align-items: start;
  }

  .featured-label {
    grid-column: 1 / -1;
    max-width: none;
    flex-direction: row;
  }

  .featured-date {
    width: 58px;
    height: 58px;
  }

  .featured-action {
    grid-column: 1 / -1;
  }

  .notice-list {
    grid-template-columns: 1fr;
  }

  .notice-item {
    grid-template-columns: auto 1fr;
  }

  .notice-arrow {
    display: none;
  }

  .guide-card {
    min-height: 210px;
  }
}

@media (max-width: 390px) {
  .hero-copy h1 {
    font-size: 34px;
  }

  .hero-facts {
    display: grid;
    grid-template-columns: 1fr 1fr;
  }

  .featured-copy strong {
    font-size: 18px;
  }
}

/* New generated photography: image first, hospital identity below, team section separate. */
.hospital-hero {
  display: grid;
  grid-template-columns: 42% 58%;
  height: 330px;
  min-height: 0;
  padding: 0;
  overflow: hidden;
  color: var(--ink-primary);
  background: var(--patient-paper);
  border: 1px solid var(--line);
  border-radius: var(--radius-hero);
  box-shadow: none;
}

.hospital-main-photo {
  grid-row: 1;
  grid-column: 2;
  min-width: 0;
  height: 100%;
  overflow: hidden;
  background: var(--bg-subtle);
}

.hospital-main-photo > img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center 35%;
}

.hospital-hero .hero-copy {
  grid-row: 1;
  grid-column: 1;
  display: flex;
  min-width: 0;
  height: 100%;
  max-width: none;
  flex-direction: column;
  justify-content: center;
  margin: 0;
  padding: 22px 24px;
  overflow: hidden;
  color: var(--ink-primary);
  background: var(--patient-paper);
  border: 0;
  border-radius: 0;
}

.hospital-hero .hero-copy::before,
.hospital-hero .hero-copy::after,
.hospital-hero .hero-visual {
  display: none;
}

.hospital-hero .hero-copy h1 {
  color: var(--ink-primary);
  font-family: var(--patient-title-font);
  max-width: 100%;
  margin-top: 8px;
  font-size: clamp(25px, 2.4vw, 34px);
  line-height: 1.18;
}

.hospital-hero .hero-copy p,
.hospital-hero .hero-facts {
  color: var(--ink-secondary);
}

.hospital-hero .hero-facts {
  display: none;
}

.hospital-hero .hero-description {
  display: -webkit-box;
  margin: 8px 0 0;
  overflow: hidden;
  font-size: 14px;
  line-height: 1.5;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.hospital-hero .hero-subtitle {
  margin-top: 8px;
  font-size: 15px;
  line-height: 1.5;
}

.hospital-hero .hero-actions {
  margin-top: 16px;
  gap: 8px;
}

.hospital-hero .hero-actions .el-button {
  min-height: 40px;
  margin-left: 0;
}

.hospital-hero .hero-actions .el-button--primary {
  color: #fff;
  background: var(--accent);
  border-color: var(--accent);
}

.story-section {
  display: block;
}

.story-copy {
  max-width: none;
  padding: 24px;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
}

.story-copy .story-introduction {
  max-width: 860px;
}

.team-section {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 20px;
  align-items: center;
  margin-top: 24px;
  padding: 20px;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
}

.team-photo {
  overflow: hidden;
  border-radius: var(--radius-card);
  aspect-ratio: 16 / 9;
}

.team-photo > img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center 35%;
}

.team-copy > span {
  color: var(--accent);
  font-size: 13px;
  font-weight: 700;
}

.team-copy h2 {
  margin: 8px 0 0;
  color: var(--ink-primary);
  font-size: 24px;
}

.team-copy p {
  margin: 10px 0 0;
  color: var(--ink-secondary);
  font-size: 14px;
  line-height: 1.7;
}

.team-copy ul {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 14px 0 0;
  padding: 0;
  list-style: none;
}

.team-copy li {
  padding: 5px 9px;
  color: var(--accent);
  background: var(--bg-accent-soft);
  border-radius: 999px;
  font-size: 13px;
}

@media (max-width: 760px) {
  .hospital-hero {
    display: flex;
    height: auto;
    min-height: 0;
    flex-direction: column;
    border-radius: var(--radius-card);
  }

  .hospital-main-photo {
    order: -1;
    height: 200px;
  }

  .hospital-hero .hero-copy {
    height: auto;
    padding: 20px;
  }

  .hospital-hero .hero-copy h1 {
    font-size: 26px;
  }

  .hospital-hero .hero-actions {
    flex-wrap: wrap;
  }

  .team-section {
    grid-template-columns: 1fr;
  }
}
</style>
