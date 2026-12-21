<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import AppEmptyState from '../../components/AppEmptyState.vue'
import { dashboardApi } from '../../api/dashboard'
import { sanitizeTimeSlotText } from '../../utils/schedule'

const route = useRoute()
const loading = ref(true)
const error = ref('')
const data = ref(null)
const ACTION_HUBS = {
  'admin-exceptions': [
    { label: '维护药品预警值', to: '/basic/medicine' },
    { label: '检查紧张号源', to: '/schedule?tight=1' },
    { label: '核查审计告警', to: '/audit' }
  ]
}
const quickActions = computed(() => ACTION_HUBS[String(route.params.cardKey)] || [])

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await dashboardApi.items(String(route.params.cardKey))
    data.value = result
      ? {
          ...result,
          title: sanitizeTimeSlotText(result.title),
          description: sanitizeTimeSlotText(result.description),
          filters: (result.filters || []).map(sanitizeTimeSlotText),
          items: (result.items || []).map(item => ({
            ...item,
            primaryText: sanitizeTimeSlotText(item.primaryText),
            secondaryText: sanitizeTimeSlotText(item.secondaryText),
            metaText: sanitizeTimeSlotText(item.metaText),
            statusText: sanitizeTimeSlotText(item.statusText)
          }))
        }
      : null
  } catch (requestError) {
    error.value = requestError?.message || '列表读取失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="dashboard-detail">
    <header>
      <div>
        <h1>{{ data?.title || '工作台明细' }}</h1>
        <p>{{ data?.description || '该列表与工作台卡片使用同一查询口径。' }}</p>
      </div>
      <div v-if="data?.filters?.length" class="filter-tags">
        <span v-for="item in data.filters" :key="item">{{ item }}</span>
      </div>
    </header>

    <nav v-if="quickActions.length" class="action-hub" aria-label="异常处理入口">
      <RouterLink v-for="action in quickActions" :key="action.to" :to="action.to">
        {{ action.label }} →
      </RouterLink>
    </nav>

    <div v-loading="loading" class="detail-panel">
      <AppEmptyState v-if="error" title="无法读取明细" :description="error">
        <el-button type="primary" @click="load">重试</el-button>
      </AppEmptyState>
      <AppEmptyState
        v-else-if="!loading && !data?.items?.length"
        title="当前筛选条件下没有记录"
        description="这里没有空白卡片或占位数字，待有业务数据后会按相同口径显示。"
      />
      <div v-else class="item-list">
        <article v-for="(item, index) in data?.items || []" :key="`${item.primaryText}-${index}`">
          <span class="index">{{ index + 1 }}</span>
          <div>
            <strong>{{ item.primaryText }}</strong>
            <p v-if="item.secondaryText">{{ item.secondaryText }}</p>
          </div>
          <span class="meta">{{ item.metaText }}</span>
          <span class="status">{{ item.statusText }}</span>
        </article>
      </div>
    </div>
  </div>
</template>

<style scoped>
.dashboard-detail { display: grid; gap: 14px; max-width: 1180px; margin: 0 auto; padding-bottom: 36px; }
.dashboard-detail > header { display: flex; align-items: flex-end; justify-content: space-between; gap: 16px; }
.dashboard-detail h1 { margin: 0; color: #17253a; font-size: 26px; }
.dashboard-detail p { margin: 6px 0 0; color: #68798e; }
.filter-tags { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 6px; }
.filter-tags span { padding: 4px 8px; color: #2f62a7; background: #eaf2fc; border-radius: 999px; font-size: 12px; }
.action-hub { display: flex; flex-wrap: wrap; gap: 8px; }
.action-hub a { padding: 9px 14px; color: #175fbd; text-decoration: none; background: #eaf3ff; border: 1px solid #bfd7f5; border-radius: 9px; font-weight: 700; }
.detail-panel { min-height: 260px; overflow: hidden; background: #fff; border: 1px solid #dbe5f1; border-radius: 14px; }
.item-list article { display: grid; grid-template-columns: 38px minmax(180px, 1fr) minmax(180px, .8fr) auto; gap: 14px; align-items: center; min-height: 68px; padding: 10px 16px; border-bottom: 1px solid #e8eef5; }
.item-list article:last-child { border-bottom: 0; }
.index { color: #7a899b; font-size: 12px; font-variant-numeric: tabular-nums; }
.item-list strong { color: #213247; }
.item-list p { margin: 3px 0 0; color: #66768a; font-size: 13px; }
.meta { color: #66768a; font-size: 13px; }
.status { padding: 4px 8px; color: #285c9f; background: #eaf2fc; border-radius: 999px; font-size: 12px; font-weight: 700; white-space: nowrap; }
@media (max-width: 720px) {
  .dashboard-detail > header { align-items: flex-start; flex-direction: column; }
  .filter-tags { justify-content: flex-start; }
  .item-list article { grid-template-columns: 28px minmax(0, 1fr); }
  .meta, .status { grid-column: 2; }
  .status { justify-self: start; }
}
</style>
