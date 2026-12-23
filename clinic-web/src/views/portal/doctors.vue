<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { publicPortalApi } from '../../api/publicPortal'
import { useUserStore } from '../../store/user'
import { goBackToPortal, restorePortalScroll } from '../../utils/portalScroll'
import PortalShell from '../../components/PortalShell.vue'
import AppEmptyState from '../../components/AppEmptyState.vue'
import { buildBookingTarget, initialChar } from './portalRules'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const hospital = ref(null)
const departments = ref([])
const doctors = ref([])
const loading = ref(true)
const error = ref(false)
const selectedDept = ref('all')
const keyword = ref('')

const filteredDoctors = computed(() => {
  const q = keyword.value.trim().toLowerCase()
  return doctors.value.filter((doctor) => {
    const deptMatch = selectedDept.value === 'all' || String(doctor.deptId) === String(selectedDept.value)
    if (!deptMatch) {
      return false
    }
    if (!q) {
      return true
    }
    const nameMatch = String(doctor.name || '').toLowerCase().includes(q)
    const empNoMatch = String(doctor.empNo || '').toLowerCase().includes(q)
    const specMatch = String(doctor.specialty || '').toLowerCase().includes(q)
    const initialsMatch = String(doctor.searchInitials || '').toLowerCase().includes(q)
    return nameMatch || empNoMatch || specMatch || initialsMatch
  })
})

function enterBooking(doctor) {
  const target = buildBookingTarget({ doctor })
  if (store.token) {
    router.push(store.isPatient ? target : store.homePath)
    return
  }
  router.push({ path: '/login', query: { redirect: target } })
}

function resetFilters() {
  selectedDept.value = 'all'
  keyword.value = ''
}

async function loadData() {
  loading.value = true
  error.value = false
  const [hospitalResult, deptResult, doctorResult] = await Promise.allSettled([
    publicPortalApi.hospital(),
    publicPortalApi.departments(),
    publicPortalApi.doctors()
  ])
  hospital.value = hospitalResult.status === 'fulfilled' ? hospitalResult.value : null
  departments.value = deptResult.status === 'fulfilled' && Array.isArray(deptResult.value) ? deptResult.value : []
  if (doctorResult.status === 'fulfilled') {
    doctors.value = Array.isArray(doctorResult.value) ? doctorResult.value : []
  } else {
    doctors.value = []
    error.value = true
  }
  loading.value = false
}

onMounted(async () => {
  await loadData()
  await restorePortalScroll(route.fullPath)
})
</script>

<template>
  <PortalShell :hospital="hospital">
    <div class="subpage">
      <section class="subpage-hero">
        <div class="container">
          <nav class="breadcrumb" aria-label="面包屑导航">
            <router-link to="/">首页</router-link>
            <span aria-hidden="true">/</span>
            <span>医生团队</span>
          </nav>
          <div class="hero-row">
            <div>
              <h1>全部医生</h1>
              <p>
                <span v-if="loading">正在读取临床医生…</span>
                <span v-else>当前公开临床医生 {{ doctors.length }} 名，可按科室或姓名/专长筛选，点击医生预选挂号。</span>
              </p>
            </div>
            <button type="button" class="back-btn" @click="goBackToPortal(router, '/')">← 返回首页</button>
          </div>
        </div>
      </section>

      <section class="container content-area">
        <div class="toolbar">
          <el-input
            v-model="keyword"
            clearable
            size="large"
            placeholder="搜索医生姓名、工号或擅长领域"
            aria-label="搜索医生姓名、工号或专长"
            class="search-input"
          />
          <span class="result-count">当前匹配 {{ filteredDoctors.length }} 名医生</span>
        </div>

        <div v-if="departments.length" class="dept-pills" role="group" aria-label="按科室筛选医生">
          <button
            type="button"
            :class="{ active: selectedDept === 'all' }"
            @click="selectedDept = 'all'"
          >
            全部
          </button>
          <button
            v-for="dept in departments"
            :key="dept.id"
            type="button"
            :class="{ active: String(selectedDept) === String(dept.id) }"
            @click="selectedDept = dept.id"
          >
            {{ dept.name }}
          </button>
        </div>

        <div v-if="loading && !doctors.length" class="state-box">
          <el-skeleton :rows="5" animated />
        </div>
        <div v-else-if="error" class="state-box">
          <AppEmptyState title="医生列表加载失败" description="请检查网络后点击重试。">
            <el-button type="primary" @click="loadData">重试</el-button>
          </AppEmptyState>
        </div>
        <div v-else-if="filteredDoctors.length" class="doctor-grid">
          <button
            v-for="doctor in filteredDoctors"
            :key="doctor.id"
            type="button"
            class="doctor-card"
            @click="enterBooking(doctor)"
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
            <span class="book-link">预选挂号 →</span>
          </button>
        </div>
        <div v-else class="state-box">
          <AppEmptyState
            compact
            title="未找到匹配的医生"
            description="可以切换其他科室，或清空搜索条件查看全部医生。"
          >
            <el-button @click="resetFilters">重置筛选</el-button>
          </AppEmptyState>
        </div>
      </section>
    </div>
  </PortalShell>
</template>

<style scoped>
.container {
  width: min(1200px, calc(100% - 40px));
  margin-inline: auto;
}

.subpage-hero {
  background: linear-gradient(135deg, #f0f5fc 0%, #e7f0ff 100%);
  border-bottom: 1px solid var(--line);
  padding: 28px 0 32px;
}

.breadcrumb {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--ink-muted);
  font-size: 13px;
}

.breadcrumb a {
  color: var(--accent);
  text-decoration: none;
}

.hero-row {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-top: 12px;
}

.hero-row h1 {
  margin: 0;
  color: var(--ink-primary);
  font-size: clamp(26px, 3vw, 34px);
  font-weight: 750;
}

.hero-row p {
  margin: 8px 0 0;
  color: var(--ink-secondary);
  font-size: 14px;
  line-height: 1.6;
}

.back-btn {
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  padding: 0 16px;
  color: var(--accent);
  background: #fff;
  border: 1px solid var(--line-strong);
  border-radius: var(--radius-control);
  font-size: 14px;
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
  cursor: pointer;
  font: inherit;
}

.back-btn:hover {
  border-color: var(--accent);
  background: var(--accent-soft);
}

.content-area {
  margin-top: 24px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;
}

.search-input {
  max-width: 380px;
}

.result-count {
  color: var(--ink-secondary);
  font-size: 13px;
  white-space: nowrap;
}

.dept-pills {
  display: flex;
  flex-wrap: nowrap;
  gap: 8px;
  margin-bottom: 18px;
  padding: 2px 0 8px;
  overflow-x: auto;
  scrollbar-width: thin;
}

.dept-pills button {
  flex: 0 0 auto;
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
  white-space: nowrap;
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.dept-pills button.active {
  color: #fff;
  background: var(--accent);
  border-color: var(--accent);
}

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
  width: 44px;
  height: 44px;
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

.book-link {
  margin-top: auto;
  padding-top: 6px;
  color: var(--accent);
  font-size: 13px;
  font-weight: 650;
}

.state-box {
  padding: 20px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
}

@media (max-width: 1199px) {
  .doctor-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 767px) {
  .container {
    width: calc(100% - 32px);
  }

  .hero-row,
  .toolbar {
    flex-direction: column;
    align-items: flex-start;
  }

  .search-input {
    max-width: none;
    width: 100%;
  }

  .dept-pills button {
    min-height: 44px;
  }

  .doctor-grid {
    grid-template-columns: 1fr;
  }
}
</style>
