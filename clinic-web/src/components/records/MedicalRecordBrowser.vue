<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppEmptyState from '../AppEmptyState.vue'
import MedicalRecordCard from './MedicalRecordCard.vue'
import { recordApi } from '../../api/record'

const props = defineProps({
  mode: { type: String, default: 'patient' },
  patientId: { type: Number, default: null },
  title: { type: String, default: '我的病历' },
  description: { type: String, default: '按就诊时间查看诊断、检查报告和用药记录。' }
})

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const error = ref('')
const rows = ref([])
const total = ref(0)
const filters = reactive({
  year: route.query.year ? Number(route.query.year) : '',
  keyword: typeof route.query.keyword === 'string' ? route.query.keyword : '',
  page: Math.max(1, Number(route.query.page || 1))
})
const pageSize = 6
const stateKey = computed(() => {
  const patientKey = props.patientId || Number(localStorage.getItem('clinic_selected_patient')) || 'self'
  return `clinic:record-list:${props.mode}:${patientKey}`
})
const currentYear = new Date().getFullYear()
const yearOptions = Array.from({ length: currentYear - 1989 }, (_, index) => currentYear + 1 - index)
const hasFilters = computed(() => Boolean(filters.year || filters.keyword.trim()))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

function pageScroller() {
  return props.mode === 'doctor'
    ? document.querySelector('.el-main')
    : (document.scrollingElement || document.documentElement)
}

function readSavedState() {
  try {
    const saved = JSON.parse(sessionStorage.getItem(stateKey.value) || 'null')
    return saved?.fullPath === route.fullPath ? saved : null
  } catch {
    return null
  }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const selectedPatientId = Number(localStorage.getItem('clinic_selected_patient'))
    const result = await recordApi.page({
      patientId: props.mode === 'doctor'
        ? props.patientId
        : (selectedPatientId || undefined),
      year: filters.year || undefined,
      keyword: filters.keyword.trim() || undefined,
      page: filters.page,
      size: pageSize
    })
    rows.value = result?.records || []
    total.value = Number(result?.total || 0)
    if (result?.current) filters.page = Number(result.current)
  } catch (requestError) {
    rows.value = []
    total.value = 0
    error.value = requestError?.message || '暂时无法读取病历，请稍后重试'
  } finally {
    loading.value = false
  }
}

async function syncRouteAndLoad() {
  const query = {
    ...route.query,
    year: filters.year || undefined,
    keyword: filters.keyword.trim() || undefined,
    page: filters.page > 1 ? String(filters.page) : undefined
  }
  await router.replace({ path: route.path, query })
  await load()
}

async function applyFilters() {
  filters.page = 1
  await syncRouteAndLoad()
}

async function changePage(page) {
  filters.page = page
  await syncRouteAndLoad()
  const scroller = pageScroller()
  if (scroller) scroller.scrollTop = 0
}

async function clearFilters() {
  filters.year = ''
  filters.keyword = ''
  filters.page = 1
  await syncRouteAndLoad()
}

function openRecord(record) {
  const scroller = pageScroller()
  sessionStorage.setItem(stateKey.value, JSON.stringify({
    fullPath: route.fullPath,
    scrollTop: scroller?.scrollTop || 0,
    year: filters.year,
    keyword: filters.keyword,
    page: filters.page
  }))
  router.push({
    path: props.mode === 'doctor' ? `/clinic/records/${record.id}` : `/patient/records/${record.id}`,
    query: { from: route.fullPath }
  })
}

onMounted(async () => {
  const saved = readSavedState()
  if (saved) {
    filters.year = saved.year || ''
    filters.keyword = saved.keyword || ''
    filters.page = Number(saved.page || 1)
  }
  await load()
  if (saved) {
    sessionStorage.removeItem(stateKey.value)
    await nextTick()
    requestAnimationFrame(() => {
      const scroller = pageScroller()
      if (scroller) scroller.scrollTop = Number(saved.scrollTop || 0)
    })
  }
})
</script>

<template>
  <div class="record-browser" :class="`mode-${mode}`">
    <header class="browser-heading">
      <div>
        <h1>{{ title }}</h1>
        <p>{{ description }}</p>
      </div>
      <span v-if="!loading && !error" class="record-count">共 {{ total }} 份已完成病历</span>
    </header>

    <section class="record-filters" aria-label="病历筛选">
      <el-select v-model="filters.year" clearable placeholder="全部年份" style="width: 150px"
        aria-label="按就诊年份筛选" @change="applyFilters">
        <el-option v-for="year in yearOptions" :key="year" :label="`${year} 年`" :value="year" />
      </el-select>
      <el-input
        v-model="filters.keyword"
        clearable
        maxlength="60"
        placeholder="搜索诊断关键词"
        aria-label="按诊断关键词搜索"
        @keyup.enter="applyFilters"
        @clear="applyFilters"
      />
      <el-button type="primary" @click="applyFilters">搜索</el-button>
      <el-button v-if="hasFilters" link @click="clearFilters">清除筛选</el-button>
    </section>

    <div v-loading="loading" class="records-content">
      <AppEmptyState v-if="error" title="无法打开病历" :description="error">
        <el-button type="primary" @click="load">重新加载</el-button>
      </AppEmptyState>

      <AppEmptyState
        v-else-if="!loading && hasFilters && !rows.length"
        title="没有符合条件的病历"
        description="可以换一个年份或诊断关键词再试试。"
      >
        <el-button type="primary" @click="clearFilters">清除筛选</el-button>
      </AppEmptyState>

      <AppEmptyState
        v-else-if="!loading && !rows.length"
        title="还没有已完成病历"
        :description="mode === 'patient' ? '医生完成接诊并签署病历后，会按卡片显示在这里。' : '该患者目前没有已完成的历次病历。'"
      >
        <el-button v-if="mode === 'patient'" type="primary" @click="router.push('/patient/booking')">去挂号</el-button>
      </AppEmptyState>

      <template v-else>
        <div v-if="rows.length" class="record-grid">
          <MedicalRecordCard
            v-for="record in rows"
            :key="record.id"
            :record="record"
            :mode="mode"
            @open="openRecord"
          />
        </div>
        <nav v-if="totalPages > 1" class="record-pagination" aria-label="病历分页">
          <el-pagination
            background
            layout="prev, pager, next"
            :current-page="filters.page"
            :page-size="pageSize"
            :total="total"
            @current-change="changePage"
          />
        </nav>
      </template>
    </div>
  </div>
</template>

<style scoped>
.record-browser {
  width: min(1120px, 100%);
  margin: 0 auto;
  padding: 8px 0 54px;
  color: #182230;
  font-family: var(--font-sans, "Microsoft YaHei", sans-serif);
}

.browser-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 16px;
}

.browser-heading h1 {
  margin: 0;
  color: #111c2b;
  font-family: var(--font-sans, "Microsoft YaHei", sans-serif);
  font-size: clamp(24px, 3vw, 32px);
  font-weight: 750;
  letter-spacing: -0.03em;
  line-height: 1.2;
}

.browser-heading p {
  margin: 7px 0 0;
  color: #627187;
  font-size: 14px;
  line-height: 1.6;
}

.record-count {
  flex: none;
  padding: 5px 10px;
  color: #315d91;
  background: #eaf2fd;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}

.record-filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 18px;
  padding: 12px;
  background: #fff;
  border: 1px solid #dce5f0;
  border-radius: 13px;
  box-shadow: 0 4px 14px rgba(35, 73, 126, 0.04);
}

.record-filters :deep(.el-input) {
  width: min(310px, 100%);
}

.records-content {
  min-height: 300px;
}

.record-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  align-items: stretch;
}

.record-pagination {
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

@media (max-width: 980px) {
  .record-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .record-browser {
    padding-top: 2px;
  }

  .browser-heading {
    align-items: flex-start;
    flex-direction: column;
    gap: 8px;
  }

  .record-filters {
    display: grid;
    grid-template-columns: 1fr 1fr;
  }

  .record-filters :deep(.el-select),
  .record-filters :deep(.el-input) {
    width: 100%;
  }

  .record-filters :deep(.el-input) {
    grid-column: 1 / -1;
  }

  .record-grid {
    grid-template-columns: 1fr;
  }
}
</style>
