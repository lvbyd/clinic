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
const loading = ref(true)
const error = ref(false)
const keyword = ref('')

const filteredDepartments = computed(() => {
  const q = keyword.value.trim().toLowerCase()
  if (!q) {
    return departments.value
  }
  return departments.value.filter(item =>
    String(item.name || '').toLowerCase().includes(q)
      || String(item.searchInitials || '').toLowerCase().includes(q)
  )
})

function enterBooking(dept) {
  const target = buildBookingTarget({ dept })
  if (store.token) {
    router.push(store.isPatient ? target : store.homePath)
    return
  }
  router.push({ path: '/login', query: { redirect: target } })
}

async function loadData() {
  loading.value = true
  error.value = false
  const [hospitalResult, deptResult] = await Promise.allSettled([
    publicPortalApi.hospital(),
    publicPortalApi.departments()
  ])
  hospital.value = hospitalResult.status === 'fulfilled' ? hospitalResult.value : null
  if (deptResult.status === 'fulfilled') {
    departments.value = Array.isArray(deptResult.value) ? deptResult.value : []
  } else {
    departments.value = []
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
            <span>临床科室</span>
          </nav>
          <div class="hero-row">
            <div>
              <h1>全部临床科室</h1>
              <p v-if="loading">正在读取临床科室…</p>
              <p v-else>当前可挂号临床科室 {{ departments.length }} 个，口径为启用且开放挂号的科室，点击科室可预选挂号。</p>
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
            placeholder="搜索科室名称，如：内科、儿科、口腔科"
            aria-label="搜索科室名称"
            class="search-input"
          />
          <span v-if="!loading" class="result-count">共 {{ filteredDepartments.length }} 个临床科室</span>
        </div>

        <div v-if="loading && !departments.length" class="state-box">
          <el-skeleton :rows="5" animated />
        </div>
        <div v-else-if="error" class="state-box">
          <AppEmptyState title="科室列表加载失败" description="请检查网络后点击重试。">
            <el-button type="primary" @click="loadData">重试</el-button>
          </AppEmptyState>
        </div>
        <div v-else-if="filteredDepartments.length" class="dept-grid">
          <button
            v-for="dept in filteredDepartments"
            :key="dept.id"
            type="button"
            class="dept-card"
            @click="enterBooking(dept)"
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
        <div v-else class="state-box">
          <AppEmptyState
            compact
            title="未找到匹配的科室"
            description="请尝试其他关键词，或清空搜索查看全部临床科室。"
          >
            <el-button v-if="keyword" @click="keyword = ''">清空搜索</el-button>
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
  margin-bottom: 18px;
}

.search-input {
  max-width: 380px;
}

.result-count {
  color: var(--ink-secondary);
  font-size: 13px;
  white-space: nowrap;
}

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
  min-height: 102px;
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
  gap: 4px;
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

.card-arrow {
  flex: 0 0 auto;
  color: var(--accent);
  font-size: 16px;
}

.state-box {
  padding: 20px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
}

@media (max-width: 1199px) {
  .dept-grid {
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

  .dept-grid {
    grid-template-columns: 1fr;
  }
}
</style>
