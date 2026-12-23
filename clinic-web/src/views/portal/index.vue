<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { publicPortalApi } from '../../api/publicPortal'
import { useUserStore } from '../../store/user'
import { restorePortalScroll } from '../../utils/portalScroll'
import PortalShell from '../../components/PortalShell.vue'
import ArticlePreviewDialog from '../../components/ArticlePreviewDialog.vue'
import AppEmptyState from '../../components/AppEmptyState.vue'
import portalHero from '../../assets/illustrations/portal-hero.webp'
import portalReception from '../../assets/illustrations/portal-reception.webp'
import portalTeam from '../../assets/illustrations/portal-team.webp'
import hospitalFallback from '../../assets/illustrations/hospital.webp'
import teamFallback from '../../assets/illustrations/medical-team.webp'
import bubuAvatar from '../../assets/illustrations/bubu-doctor-avatar.jpg'
import {
  ARTICLE_CATEGORIES,
  SERVICE_PILLS,
  buildArticleQueryParams,
  buildBookingTarget,
  formatShortDate,
  initialChar,
  publicText,
  selectFeaturedArticles,
  selectFeaturedDepartments,
  selectFeaturedDoctors,
  useImageFallback
} from './portalRules'
import { assignArticleCovers } from '../../utils/articleCover'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const hospital = ref(null)
const departments = ref([])
const doctors = ref([])
const articles = ref([])

const loadingHospital = ref(true)
const loadingDepartments = ref(true)
const loadingDoctors = ref(true)
const loadingArticles = ref(true)

const hospitalError = ref(false)
const departmentsError = ref(false)
const doctorsError = ref(false)
const articlesError = ref(false)

const activeCategory = ref('全部')
const selectedArticle = ref(null)
const articleDialogVisible = ref(false)

const onHeroError = useImageFallback(hospitalFallback)
const onReceptionError = useImageFallback(hospitalFallback)
const onTeamError = useImageFallback(teamFallback)

const quickEntries = [
  {
    title: '预约挂号',
    description: '按科室与医生选择就诊时段',
    target: '/patient/booking',
    paths: ['M5 5h14a2 2 0 0 1 2 2v12H3V7a2 2 0 0 1 2-2Z', 'M7 3v4M17 3v4M3 10h18M8 14h3M13 14h3']
  },
  {
    title: '检查报告',
    description: '在线查看本人已出检查结果',
    target: '/patient/exams',
    paths: ['M6 3h9l3 3v15H6z', 'M9 8h6M9 12h6M9 16h4', 'M4 7v12']
  },
  {
    title: '我的病历',
    description: '查阅历次门诊与归档病历',
    target: '/patient/records',
    paths: ['M5 4h14v16H5z', 'M9 4v3h6V4', 'M9 11h6M9 15h6']
  },
  {
    title: '布布导诊助手',
    description: '布布陪你挂号、看报告、查费用',
    target: '/patient/ai',
    avatar: true,
    paths: ['M4 5h16v12H8l-4 3z', 'M9 9h6M9 13h4']
  }
]

const visitSteps = [
  { step: '01', title: '在线挂号', desc: '选择科室、医生与可约时段，提交挂号单' },
  { step: '02', title: '到院签到', desc: '就诊日按时签到，进入医生候诊队列' },
  { step: '03', title: '缴费确认', desc: '线上完成挂号与处方缴费，费用清晰可查' },
  { step: '04', title: '取药复诊', desc: '凭处方取药，查看检查报告与复诊安排' }
]

const visitNotes = [
  '提前签到说明：未到号源日期且未签到的挂号暂不能提前接诊，请在就诊日当天或之后按时签到候诊。',
  '缴费与有效期：正价挂号保留 30 分钟缴费时限，超时自动取消并释放号源；缴费成功后激活 7 天有效期（号源日 + 6 天 23:59:59），未缴挂号不生效。',
  '爽约改期规则：有效期内原号源日期已过且未签到的爽约挂号，可在原科室未来号源改期，每个挂号最多改期 2 次；已签到或未缴挂号不可改期。'
]

const hospitalName = computed(() => hospital.value?.hospitalName || '社区医院')
const infoCards = computed(() => [
  { index: '01', label: '医院地址', value: publicText(hospital.value?.address) },
  { index: '02', label: '门诊时间', value: publicText(hospital.value?.serviceHours) },
  { index: '03', label: '咨询电话', value: publicText(hospital.value?.phone) },
  { index: '04', label: '挂号缴费时间', value: publicText(hospital.value?.registrationHours) }
])

const featuredDepartments = computed(() => selectFeaturedDepartments(departments.value))
const featuredDoctors = computed(() => selectFeaturedDoctors(doctors.value, departments.value))
const departmentCount = computed(() => departments.value.length)
const doctorCount = computed(() => doctors.value.length)
const visibleArticles = computed(() =>
  assignArticleCovers(selectFeaturedArticles(articles.value, activeCategory.value))
)

function enterProtected(target) {
  if (store.token) {
    router.push(store.isPatient ? target : store.homePath)
    return
  }
  router.push({ path: '/login', query: { redirect: target } })
}

function scrollToGuide() {
  const el = document.getElementById('visit-guide')
  if (el) {
    el.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }
}

async function loadHospital() {
  loadingHospital.value = true
  hospitalError.value = false
  try {
    hospital.value = await publicPortalApi.hospital()
  } catch {
    hospital.value = null
    hospitalError.value = true
  } finally {
    loadingHospital.value = false
  }
}

async function loadDepartments() {
  loadingDepartments.value = true
  departmentsError.value = false
  try {
    const data = await publicPortalApi.departments()
    departments.value = Array.isArray(data) ? data : []
  } catch {
    departments.value = []
    departmentsError.value = true
  } finally {
    loadingDepartments.value = false
  }
}

async function loadDoctors() {
  loadingDoctors.value = true
  doctorsError.value = false
  try {
    const data = await publicPortalApi.doctors()
    doctors.value = Array.isArray(data) ? data : []
  } catch {
    doctors.value = []
    doctorsError.value = true
  } finally {
    loadingDoctors.value = false
  }
}

let articleReqSeq = 0

async function loadArticles(category = activeCategory.value) {
  const reqId = ++articleReqSeq
  loadingArticles.value = true
  articlesError.value = false
  try {
    const params = buildArticleQueryParams(category)
    const data = await publicPortalApi.articles({ params })
    if (reqId !== articleReqSeq) return
    articles.value = Array.isArray(data) ? data : []
  } catch {
    if (reqId !== articleReqSeq) return
    articles.value = []
    articlesError.value = true
  } finally {
    if (reqId === articleReqSeq) {
      loadingArticles.value = false
    }
  }
}

function selectArticleCategory(tab) {
  if (activeCategory.value === tab && !articlesError.value) return
  activeCategory.value = tab
  loadArticles(tab)
}

function openArticle(article) {
  selectedArticle.value = article
  articleDialogVisible.value = true
}

let preloadLink = null
let observer = null

function revealSectionsAbove(scrollTop) {
  const cutoff = scrollTop + window.innerHeight + 120
  document.querySelectorAll('.reveal-section').forEach((node) => {
    const rectTop = node.getBoundingClientRect().top + window.scrollY
    if (rectTop <= cutoff) {
      node.classList.add('is-visible')
      observer?.unobserve(node)
    }
  })
}

onMounted(async () => {
  // 预加载 Hero 大图，加快首屏渲染
  preloadLink = document.createElement('link')
  preloadLink.rel = 'preload'
  preloadLink.as = 'image'
  preloadLink.href = portalHero
  document.head.appendChild(preloadLink)

  const revealNodes = document.querySelectorAll('.reveal-section')
  if ('IntersectionObserver' in window && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add('is-visible')
            observer?.unobserve(entry.target)
          }
        })
      },
      { threshold: 0.08 }
    )
    revealNodes.forEach(node => observer.observe(node))
  } else {
    revealNodes.forEach(node => node.classList.add('is-visible'))
  }

  await Promise.allSettled([
    loadHospital(),
    loadDepartments(),
    loadDoctors(),
    loadArticles()
  ])
  await restorePortalScroll(route.fullPath, {
    onBeforeRestore: revealSectionsAbove
  })
})

onBeforeUnmount(() => {
  if (preloadLink && preloadLink.parentNode) {
    preloadLink.parentNode.removeChild(preloadLink)
  }
  if (observer) {
    observer.disconnect()
  }
})
</script>

<template>
  <PortalShell :hospital="hospital">
    <div class="portal-home">
      <!-- Hero 区 -->
      <section class="hero-band">
        <div class="container hero-grid">
          <div class="hero-copy">
            <span class="hero-tag">基层医疗卫生机构</span>
            <h1>{{ hospitalName }}</h1>
            <p class="hero-subtitle">
              {{ hospital?.subtitle || '居民身边的连续性社区医疗与健康服务' }}
            </p>
            <p class="hero-desc">
              {{ hospital?.introduction || '提供常见病诊疗、慢病健康管理、用药指导与线上自助挂号缴费服务，让社区就医清晰省心。' }}
            </p>
            <div class="hero-actions">
              <el-button type="primary" size="large" @click="enterProtected('/patient/booking')">
                在线预约挂号
              </el-button>
              <el-button size="large" @click="scrollToGuide">
                查看就诊指南
              </el-button>
            </div>
            <div v-if="hospitalError && !loadingHospital" class="inline-retry">
              <span>医院基础信息暂时无法加载</span>
              <button type="button" class="retry-btn" @click="loadHospital">重试</button>
            </div>
          </div>

          <figure class="hero-media">
            <img
              :src="portalHero"
              alt="社区医院现代化明亮门诊环境"
              width="1200"
              height="800"
              loading="eager"
              fetchpriority="high"
              decoding="async"
              @error="onHeroError"
            />
          </figure>
        </div>
      </section>

      <!-- 01-04 信息条 -->
      <section class="container info-strip" aria-label="医院基本信息">
        <article v-for="item in infoCards" :key="item.index" class="info-card">
          <span class="info-index">{{ item.index }}</span>
          <div class="info-body">
            <small>{{ item.label }}</small>
            <strong>{{ item.value }}</strong>
          </div>
        </article>
      </section>

      <!-- 快捷服务 -->
      <section class="container home-section reveal-section" aria-labelledby="quick-title">
        <div class="section-head compact-head">
          <div>
            <h2 id="quick-title">快捷服务</h2>
            <p>常用就医事项一键直达，未登录时先完成身份验证</p>
          </div>
        </div>
        <div class="quick-grid">
          <button
            v-for="item in quickEntries"
            :key="item.title"
            type="button"
            class="quick-card"
            :aria-label="item.title"
            @click="enterProtected(item.target)"
          >
            <span
              class="quick-icon"
              :class="{ 'quick-icon-avatar': item.avatar }"
              :aria-hidden="!item.avatar"
            >
              <img
                v-if="item.avatar"
                :src="bubuAvatar"
                alt="布布导诊助手"
                loading="lazy"
                decoding="async"
              />
              <svg v-else viewBox="0 0 24 24">
                <path v-for="path in item.paths" :key="path" :d="path" />
              </svg>
            </span>
            <span class="quick-copy">
              <strong>{{ item.title }}</strong>
              <small>{{ item.description }}</small>
            </span>
            <span class="card-arrow" aria-hidden="true">→</span>
          </button>
        </div>
      </section>

      <!-- 图文分栏一 -->
      <section class="container home-section split-band reveal-section">
        <div class="split-media">
          <img
            :src="portalReception"
            alt="社区医院门诊接待与服务场景"
            width="960"
            height="640"
            loading="lazy"
            decoding="async"
            @error="onReceptionError"
          />
        </div>
        <div class="split-copy">
          <h2>家门口的连续性医疗服务</h2>
          <p>
            {{ hospital?.introduction || '围绕社区居民日常健康需求，将门诊挂号、检查检验、慢病随访与药房服务串联成清晰高效的就医流程。' }}
          </p>
          <div class="pill-list">
            <span v-for="pill in SERVICE_PILLS" :key="pill" class="service-pill">{{ pill }}</span>
          </div>
          <router-link class="section-link" to="/portal/articles">了解医院 →</router-link>
        </div>
      </section>

      <!-- 精选临床科室 -->
      <section id="departments" class="container home-section reveal-section" aria-labelledby="departments-title">
        <div class="section-head">
          <div>
            <h2 id="departments-title">临床科室</h2>
            <p v-if="loadingDepartments">正在读取当前可挂号临床科室…</p>
            <p v-else-if="departmentsError">当前可挂号临床科室暂不可用</p>
            <p v-else>当前可挂号临床科室 {{ departmentCount }} 个（启用且开放挂号）</p>
          </div>
          <router-link class="section-link" to="/portal/departments">全部科室 →</router-link>
        </div>

        <div v-if="loadingDepartments && !departments.length" class="state-box">
          <el-skeleton :rows="3" animated />
        </div>
        <div v-else-if="departmentsError" class="state-box">
          <AppEmptyState compact title="科室信息加载失败" description="请检查网络后重试。">
            <el-button type="primary" @click="loadDepartments">重试</el-button>
          </AppEmptyState>
        </div>
        <div v-else-if="featuredDepartments.length" class="dept-grid">
          <button
            v-for="dept in featuredDepartments"
            :key="dept.id"
            type="button"
            class="dept-card"
            @click="enterProtected(buildBookingTarget({ dept }))"
          >
            <span class="dept-mark" aria-hidden="true">{{ initialChar(dept.name, '科') }}</span>
            <span class="dept-body">
              <strong>{{ dept.name }}</strong>
              <small>{{ dept.location || '门诊位置以院内指引为准' }}</small>
              <em>{{ dept.doctorCount || 0 }} 名医生</em>
            </span>
            <span class="card-arrow" aria-hidden="true">→</span>
          </button>
        </div>
        <AppEmptyState
          v-else
          compact
          title="暂无公开临床科室"
          description="科室信息发布后会展示在这里。"
        />
      </section>

      <!-- 图文分栏二 -->
      <section class="container home-section split-band reverse reveal-section">
        <div class="split-copy">
          <h2>从首诊到随访，由同一支团队衔接</h2>
          <p>
            医生、药师、护理与收费人员协同配合，围绕同一位居民提供连贯的诊疗记录、处方查询与健康随访支持。
          </p>
          <div class="pill-list">
            <span v-for="pill in SERVICE_PILLS" :key="pill" class="service-pill">{{ pill }}</span>
          </div>
        </div>
        <div class="split-media">
          <img
            :src="portalTeam"
            alt="社区医院医护团队协作服务场景"
            width="960"
            height="640"
            loading="lazy"
            decoding="async"
            @error="onTeamError"
          />
        </div>
      </section>

      <!-- 专家推荐 -->
      <section id="doctors" class="container home-section reveal-section" aria-labelledby="doctors-title">
        <div class="section-head">
          <div>
            <h2 id="doctors-title">专家推荐</h2>
            <p v-if="loadingDoctors">正在读取临床医生团队…</p>
            <p v-else-if="doctorsError">临床医生团队暂不可用</p>
            <p v-else>当前展示 {{ doctorCount }} 名临床医生</p>
          </div>
          <router-link class="section-link" to="/portal/doctors">全部医生 →</router-link>
        </div>

        <div v-if="loadingDoctors && !doctors.length" class="state-box">
          <el-skeleton :rows="3" animated />
        </div>
        <div v-else-if="doctorsError" class="state-box">
          <AppEmptyState compact title="医生信息加载失败" description="请检查网络后重试。">
            <el-button type="primary" @click="loadDoctors">重试</el-button>
          </AppEmptyState>
        </div>
        <div v-else-if="featuredDoctors.length" class="doctor-grid">
          <button
            v-for="doctor in featuredDoctors"
            :key="doctor.id"
            type="button"
            class="doctor-card"
            @click="enterProtected(buildBookingTarget({ doctor }))"
          >
            <div class="doctor-top">
              <span class="doctor-avatar" aria-hidden="true">{{ initialChar(doctor.name, '医') }}</span>
              <div class="doctor-meta">
                <strong>{{ doctor.name }}</strong>
                <span class="doctor-title-pill">{{ doctor.title || '医师' }}</span>
              </div>
            </div>
            <div class="doctor-dept">{{ doctor.empNo }} · {{ doctor.deptName }}</div>
            <p class="doctor-specialty">{{ doctor.specialty || '常见病诊疗与慢病健康管理' }}</p>
          </button>
        </div>
        <AppEmptyState
          v-else
          compact
          title="暂无公开医生信息"
          description="医生团队信息发布后会展示在这里。"
        />
      </section>

      <!-- 服务动态与就医提醒 -->
      <section id="health" class="container home-section reveal-section" aria-labelledby="news-title">
        <div class="section-head news-head">
          <div>
            <h2 id="news-title">服务动态与就医提醒</h2>
            <div class="category-tabs" role="tablist" aria-label="文章分类筛选">
              <button
                v-for="tab in ARTICLE_CATEGORIES"
                :key="tab"
                type="button"
                role="tab"
                :aria-selected="activeCategory === tab"
                :class="{ active: activeCategory === tab }"
                @click="selectArticleCategory(tab)"
              >
                {{ tab }}
              </button>
            </div>
          </div>
          <router-link class="section-link" to="/portal/articles">更多 →</router-link>
        </div>

        <div v-if="loadingArticles && !articles.length" class="state-box">
          <el-skeleton :rows="3" animated />
        </div>
        <div v-else-if="articlesError" class="state-box">
          <AppEmptyState compact title="动态内容加载失败" description="请检查网络后重试。">
            <el-button type="primary" @click="loadArticles(activeCategory)">重试</el-button>
          </AppEmptyState>
        </div>
        <div v-else-if="visibleArticles.length" class="article-grid">
          <button
            v-for="article in visibleArticles"
            :key="article.id"
            type="button"
            class="article-card"
            @click="openArticle(article)"
          >
            <img
              :src="article.coverUrl"
              :alt="`${article.title}配图`"
              loading="lazy"
              decoding="async"
            />
            <div class="article-body">
              <div class="article-meta">
                  <span class="article-labels">
                    <span class="article-tag">{{ article.category || '科普' }}</span>
                    <span v-if="article.isTop === 1" class="pinned-tag">置顶</span>
                  </span>
                <time>{{ formatShortDate(article.publishTime) }}</time>
              </div>
              <strong>{{ article.title }}</strong>
              <small>{{ article.summary || '点击查看全文内容' }}</small>
              <em>阅读全文 <span aria-hidden="true">→</span></em>
            </div>
          </button>
        </div>
        <div v-else class="state-box">
          <AppEmptyState
            compact
            :title="activeCategory === '全部' ? '暂无公开动态与科普' : `「${activeCategory}」分类暂无内容`"
            :description="activeCategory === '全部' ? '内容发布后会集中展示在这里。' : '可切换其他分类或点击「更多」浏览全部内容。'"
          />
        </div>
      </section>

      <!-- 就诊须知 -->
      <section id="visit-guide" class="container home-section reveal-section" aria-labelledby="guide-title">
        <div class="guide-box">
          <div class="section-head compact-head">
            <div>
              <h2 id="guide-title">就诊须知</h2>
              <p>到院前了解就诊流程与预约规则，顺利完成挂号与就诊</p>
            </div>
          </div>

          <div class="steps-grid">
            <article v-for="item in visitSteps" :key="item.step" class="step-card">
              <span class="step-num">{{ item.step }}</span>
              <h3>{{ item.title }}</h3>
              <p>{{ item.desc }}</p>
            </article>
          </div>

          <ul class="guide-notes">
            <li v-for="(note, idx) in visitNotes" :key="idx">{{ note }}</li>
          </ul>
        </div>
      </section>
    </div>
    <ArticlePreviewDialog
      v-model="articleDialogVisible"
      :article="selectedArticle"
      :load-detail="publicPortalApi.article"
    />
  </PortalShell>
</template>

<style scoped>
.portal-home {
  padding-bottom: 12px;
}

.container {
  width: min(1200px, calc(100% - 40px));
  margin-inline: auto;
}

/* Hero */
.hero-band {
  background: linear-gradient(135deg, #f0f5fc 0%, #e7f0ff 100%);
  border-bottom: 1px solid var(--line);
  padding: 36px 0 42px;
}

.hero-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(360px, 0.95fr);
  gap: clamp(24px, 4vw, 52px);
  align-items: center;
}

.hero-tag {
  display: inline-flex;
  align-items: center;
  padding: 5px 12px;
  color: var(--accent-hover);
  background: #fff;
  border: 1px solid #cce0fb;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}

.hero-copy h1 {
  margin: 14px 0 0;
  color: var(--ink-primary);
  font-size: clamp(32px, 4.2vw, 48px);
  font-weight: 750;
  line-height: 1.15;
  letter-spacing: -0.025em;
}

.hero-subtitle {
  margin: 12px 0 0;
  color: var(--accent-hover);
  font-size: clamp(16px, 1.8vw, 20px);
  font-weight: 650;
}

.hero-desc {
  display: -webkit-box;
  margin: 12px 0 0;
  max-width: 560px;
  overflow: hidden;
  color: var(--ink-secondary);
  font-size: 15px;
  line-height: 1.7;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 22px;
}

.hero-actions :deep(.el-button) {
  min-height: 46px;
  margin-left: 0;
  padding-inline: 22px;
  border-radius: var(--radius-control);
  font-weight: 600;
}

.inline-retry {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 14px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.retry-btn {
  min-height: 36px;
  padding: 0 12px;
  color: var(--accent);
  background: #fff;
  border: 1px solid var(--accent);
  border-radius: var(--radius-control);
  cursor: pointer;
  font: inherit;
  font-weight: 600;
}

.hero-media {
  margin: 0;
  overflow: hidden;
  border-radius: 16px;
  background: #fff;
  box-shadow: 0 14px 36px rgba(11, 61, 145, 0.12);
  aspect-ratio: 16 / 10;
}

.hero-media img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
}

/* Info strip */
.info-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-top: -20px;
  position: relative;
  z-index: 2;
}

.info-card {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  min-height: 88px;
  padding: 15px 16px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
}

.info-index {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  width: 34px;
  height: 34px;
  color: var(--accent);
  background: var(--accent-soft);
  border-radius: 10px;
  font-size: 12px;
  font-weight: 700;
}

.info-body {
  min-width: 0;
}

.info-body small {
  display: block;
  color: var(--ink-muted);
  font-size: 12px;
}

.info-body strong {
  display: block;
  margin-top: 4px;
  color: var(--ink-primary);
  font-size: 13px;
  line-height: 1.45;
  word-break: break-word;
}

/* Sections */
.home-section {
  margin-top: 44px;
  scroll-margin-top: 84px;
}

.reveal-section {
  opacity: 0;
  transform: translateY(14px);
  transition: opacity 0.45s ease, transform 0.45s ease;
}

.reveal-section.is-visible {
  opacity: 1;
  transform: translateY(0);
}

.section-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
}

.section-head h2 {
  margin: 0;
  color: var(--ink-primary);
  font-size: clamp(22px, 2.4vw, 28px);
  font-weight: 700;
  line-height: 1.25;
}

.section-head p {
  margin: 5px 0 0;
  color: var(--ink-secondary);
  font-size: 14px;
}

.compact-head {
  margin-bottom: 14px;
}

.section-link {
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  color: var(--accent);
  font-size: 14px;
  font-weight: 650;
  text-decoration: none;
  white-space: nowrap;
}

.section-link:hover {
  color: var(--accent-hover);
}

/* Quick services */
.quick-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.quick-card {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 82px;
  padding: 15px 16px;
  color: inherit;
  text-align: left;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
  cursor: pointer;
  font: inherit;
  transition: transform 0.2s ease, box-shadow 0.2s ease, border-color 0.2s ease;
}

.quick-card:hover,
.quick-card:focus-visible {
  transform: translateY(-3px);
  border-color: #a9c8ee;
  box-shadow: var(--shadow-lift);
}

.quick-icon {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  width: 44px;
  height: 44px;
  color: var(--accent);
  background: var(--accent-soft);
  border-radius: 12px;
}

.quick-icon svg {
  width: 22px;
  height: 22px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.quick-icon-avatar {
  padding: 0;
  overflow: hidden;
  background: #fff;
  border-radius: 50%;
  box-shadow: 0 5px 14px rgba(11, 61, 145, 0.14);
}

.quick-icon-avatar img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
}

.quick-copy {
  display: flex;
  flex: 1;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.quick-copy strong {
  font-size: 15px;
  color: var(--ink-primary);
}

.quick-copy small {
  color: var(--ink-secondary);
  font-size: 12px;
  line-height: 1.4;
}

.card-arrow {
  flex: 0 0 auto;
  color: var(--accent);
  font-size: 16px;
}

/* Split bands */
.split-band {
  display: grid;
  grid-template-columns: minmax(0, 0.95fr) minmax(0, 1.05fr);
  gap: clamp(24px, 4vw, 48px);
  align-items: center;
  padding: 24px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-hero);
  box-shadow: var(--shadow-card);
}

.split-band.reverse {
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
}

.split-media {
  overflow: hidden;
  border-radius: var(--radius-card);
  background: var(--bg-subtle);
  aspect-ratio: 16 / 10;
}

.split-media img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.split-copy h2 {
  margin: 0;
  font-size: clamp(22px, 2.5vw, 28px);
  font-weight: 700;
  line-height: 1.28;
}

.split-copy p {
  margin: 12px 0 0;
  color: var(--ink-secondary);
  font-size: 14px;
  line-height: 1.8;
}

.pill-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 16px;
}

.service-pill {
  display: inline-flex;
  align-items: center;
  padding: 6px 12px;
  color: var(--accent-hover);
  background: var(--accent-soft);
  border-radius: 999px;
  font-size: 13px;
  font-weight: 600;
}

.split-copy .section-link {
  margin-top: 10px;
}

/* Departments */
.dept-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.dept-card {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  min-width: 0;
  min-height: 98px;
  padding: 15px 16px;
  color: inherit;
  text-align: left;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
  cursor: pointer;
  font: inherit;
  transition: transform 0.2s ease, box-shadow 0.2s ease, border-color 0.2s ease;
}

.dept-card:hover,
.dept-card:focus-visible {
  transform: translateY(-2px);
  border-color: #a9c8ee;
  box-shadow: var(--shadow-lift);
}

.dept-mark {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  width: 42px;
  height: 42px;
  color: var(--accent);
  background: var(--accent-soft);
  border-radius: 11px;
  font-size: 17px;
  font-weight: 750;
}

.dept-body {
  display: flex;
  flex: 1;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.dept-body strong {
  font-size: 15px;
  color: var(--ink-primary);
}

.dept-body small {
  color: var(--ink-secondary);
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dept-body em {
  margin-top: 2px;
  color: var(--accent-hover);
  font-size: 12px;
  font-style: normal;
  font-weight: 650;
}

/* Doctors */
.doctor-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.doctor-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
  padding: 16px;
  color: inherit;
  text-align: left;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
  cursor: pointer;
  font: inherit;
  transition: transform 0.2s ease, box-shadow 0.2s ease, border-color 0.2s ease;
}

.doctor-card:hover,
.doctor-card:focus-visible {
  transform: translateY(-2px);
  border-color: #a9c8ee;
  box-shadow: var(--shadow-lift);
}

.doctor-top {
  display: flex;
  align-items: center;
  gap: 10px;
}

.doctor-avatar {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  width: 42px;
  height: 42px;
  color: #fff;
  background: var(--accent-hover);
  border-radius: 50%;
  font-size: 16px;
  font-weight: 700;
}

.doctor-meta {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  min-width: 0;
}

.doctor-meta strong {
  font-size: 15px;
  color: var(--ink-primary);
}

.doctor-title-pill {
  padding: 2px 8px;
  color: var(--accent-hover);
  background: var(--accent-soft);
  border-radius: 999px;
  font-size: 11px;
  font-weight: 650;
}

.doctor-dept {
  color: var(--ink-primary);
  font-size: 13px;
  font-weight: 600;
}

.doctor-specialty {
  display: -webkit-box;
  margin: 0;
  overflow: hidden;
  color: var(--ink-secondary);
  font-size: 12px;
  line-height: 1.55;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

/* News & articles */
.news-head {
  align-items: flex-start;
}

.category-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.category-tabs button {
  min-height: 40px;
  padding: 0 14px;
  color: var(--ink-secondary);
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 999px;
  cursor: pointer;
  font: inherit;
  font-size: 13px;
  font-weight: 600;
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.category-tabs button.active {
  color: #fff;
  background: var(--accent);
  border-color: var(--accent);
}

.article-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.article-card {
  display: flex;
  width: 100%;
  padding: 0;
  flex-direction: column;
  overflow: hidden;
  color: inherit;
  text-align: left;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
  cursor: pointer;
  font: inherit;
  text-decoration: none;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.article-card:hover,
.article-card:focus-visible {
  transform: translateY(-2px);
  box-shadow: var(--shadow-lift);
}

.article-card:focus-visible {
  outline: 3px solid rgba(22, 119, 255, 0.28);
  outline-offset: 3px;
}

.article-card img {
  display: block;
  width: 100%;
  aspect-ratio: 16 / 9;
  object-fit: cover;
}

.article-body {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 6px;
  padding: 13px 14px 15px;
}

.article-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.article-labels {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.article-tag {
  padding: 2px 8px;
  color: var(--accent-hover);
  background: var(--accent-soft);
  border-radius: 999px;
  font-size: 11px;
  font-weight: 650;
}

.pinned-tag {
  padding: 2px 7px;
  color: #a35414;
  background: var(--warning-soft);
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
}

.article-meta time {
  color: var(--ink-muted);
  font-size: 12px;
}

.article-body strong {
  display: -webkit-box;
  overflow: hidden;
  color: var(--ink-primary);
  font-size: 15px;
  line-height: 1.4;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.article-body small {
  display: -webkit-box;
  overflow: hidden;
  color: var(--ink-secondary);
  font-size: 12px;
  line-height: 1.55;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.article-body em {
  margin-top: auto;
  padding-top: 7px;
  color: var(--accent);
  font-size: 13px;
  font-style: normal;
  font-weight: 650;
}

/* Visit guide */
.guide-box {
  padding: 26px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-hero);
  box-shadow: var(--shadow-card);
}

.steps-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.step-card {
  padding: 16px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
}

.step-num {
  display: inline-grid;
  place-items: center;
  width: 30px;
  height: 30px;
  color: #fff;
  background: var(--accent);
  border-radius: 8px;
  font-size: 12px;
  font-weight: 700;
}

.step-card h3 {
  margin: 10px 0 0;
  font-size: 15px;
  color: var(--ink-primary);
}

.step-card p {
  margin: 5px 0 0;
  color: var(--ink-secondary);
  font-size: 13px;
  line-height: 1.55;
}

.guide-notes {
  margin: 18px 0 0;
  padding: 14px 18px 14px 34px;
  color: var(--ink-secondary);
  background: var(--bg-subtle);
  border-left: 3px solid var(--accent);
  border-radius: 0 var(--radius-control) var(--radius-control) 0;
  font-size: 13px;
  line-height: 1.75;
}

.guide-notes li + li {
  margin-top: 4px;
}

.state-box {
  padding: 16px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
}

/* Tablet: 768px - 1199px */
@media (max-width: 1199px) {
  .hero-grid {
    grid-template-columns: minmax(0, 1fr) minmax(300px, 0.9fr);
  }

  .info-strip,
  .quick-grid,
  .dept-grid,
  .doctor-grid,
  .article-grid,
  .steps-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

/* Mobile: < 768px */
@media (max-width: 767px) {
  .container {
    width: calc(100% - 32px);
  }

  .hero-band {
    padding: 20px 0 34px;
  }

  .hero-grid {
    grid-template-columns: 1fr;
    gap: 18px;
  }

  .hero-media {
    grid-row: 1;
  }

  .hero-copy h1 {
    font-size: 28px;
  }

  .hero-actions {
    flex-direction: column;
  }

  .hero-actions :deep(.el-button) {
    width: 100%;
    min-height: 46px;
  }

  .info-strip {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
    margin-top: -16px;
  }

  .info-card {
    flex-direction: column;
    gap: 8px;
    min-height: 0;
    padding: 12px;
  }

  .home-section {
    margin-top: 32px;
  }

  .section-head {
    flex-direction: column;
    align-items: flex-start;
    gap: 6px;
  }

  .quick-grid,
  .dept-grid,
  .article-grid,
  .steps-grid {
    grid-template-columns: 1fr;
  }

  .split-band,
  .split-band.reverse {
    grid-template-columns: 1fr;
    gap: 16px;
    padding: 16px;
  }

  .split-band.reverse .split-media {
    grid-row: 1;
  }

  .doctor-grid {
    display: flex;
    overflow-x: auto;
    gap: 12px;
    padding-bottom: 6px;
    scroll-snap-type: x mandatory;
  }

  .doctor-card {
    flex: 0 0 78%;
    scroll-snap-align: start;
  }

  .category-tabs {
    flex-wrap: nowrap;
    overflow-x: auto;
    max-width: calc(100vw - 32px);
    padding-bottom: 4px;
  }

  .category-tabs button {
    flex: 0 0 auto;
    min-height: 44px;
  }

  .guide-box {
    padding: 16px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .reveal-section {
    opacity: 1;
    transform: none;
    transition: none;
  }

  .quick-card,
  .dept-card,
  .doctor-card,
  .article-card {
    transition: none;
  }
}
</style>
