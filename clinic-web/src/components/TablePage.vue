<script setup>
import { computed, onMounted, reactive, ref, useSlots } from 'vue'
import AppEmptyState from './AppEmptyState.vue'

const props = defineProps({
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  showTitle: { type: Boolean, default: false },
  fetch: { type: Function, required: true },
  keywordPlaceholder: { type: String, default: '请输入关键字' },
  showKeyword: { type: Boolean, default: true },
  showStatus: { type: Boolean, default: true },
  emptyTitle: { type: String, default: '暂无记录' },
  emptyDescription: { type: String, default: '可调整筛选条件后重试，或先办理当前业务。' },
  initialQuery: { type: Object, default: () => ({}) }
})
const emit = defineEmits(['search', 'reset'])

const slots = useSlots()
const loading = ref(true)
const loadError = ref(false)
const rows = ref([])
const total = ref(0)
const showMore = ref(false)
const query = reactive({ page: 1, size: 10, keyword: '', status: undefined, ...props.initialQuery })

const hasTitleArea = computed(() => Boolean(
  (props.showTitle && props.title) || props.subtitle
))
const hasMoreFilters = computed(() => Boolean(slots.search))
const hasToolbar = computed(() => Boolean(slots.toolbar))
const hasHeader = computed(() => hasTitleArea.value || hasToolbar.value)

async function load() {
  loading.value = true
  loadError.value = false
  try {
    const data = await props.fetch({ ...query })
    rows.value = data?.records || []
    total.value = Number(data?.total || 0)
    query.page = Number(data?.current || query.page)
  } catch {
    rows.value = []
    total.value = 0
    loadError.value = true
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  emit('search')
  load()
}

function reset() {
  Object.keys(query).forEach((key) => {
    if (key !== 'page' && key !== 'size') query[key] = undefined
  })
  query.page = 1
  emit('reset')
  load()
}

function handleSizeChange(size) {
  query.size = size
  query.page = 1
  load()
}

onMounted(load)

defineExpose({ load, search, reset, query })
</script>

<template>
  <el-card shadow="never" class="table-page-card">
    <template v-if="hasHeader" #header>
      <div class="header">
        <div v-if="hasTitleArea" class="title-area">
          <h2 v-if="showTitle && title">{{ title }}</h2>
          <p v-if="subtitle">{{ subtitle }}</p>
        </div>
        <div v-if="hasToolbar" class="toolbar">
          <slot name="toolbar" />
        </div>
      </div>
    </template>

    <div class="table-tools">
      <el-form inline class="filter-form" @submit.prevent>
        <el-form-item v-if="showKeyword">
          <el-input
            v-model="query.keyword"
            :placeholder="keywordPlaceholder"
            clearable
            class="keyword-input"
            @keyup.enter="search"
          />
        </el-form-item>

        <el-form-item v-if="showStatus">
          <el-select
            v-model="query.status"
            placeholder="启用状态"
            clearable
            class="status-select"
            @change="search"
          >
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
        </el-form-item>

        <div v-if="hasMoreFilters" v-show="showMore" class="more-filters">
          <slot name="search" :query="query" />
        </div>
      </el-form>

      <div class="filter-actions">
        <el-button
          v-if="hasMoreFilters"
          text
          class="more-button"
          :aria-expanded="showMore"
          @click="showMore = !showMore"
        >
          {{ showMore ? '收起筛选' : '更多筛选' }}
          <span class="chevron" :class="{ open: showMore }" aria-hidden="true">⌄</span>
        </el-button>
        <el-button class="query-button" :loading="loading" @click="search">查询</el-button>
        <el-button text class="reset-button" @click="reset">重置</el-button>
      </div>
    </div>

    <div v-if="loadError" class="state-panel is-error" role="alert">
      <slot name="error">
        <strong>列表暂时无法读取</strong>
        <p>当前筛选条件和上次结果已被保留在页面流程中，可以稍后重试。</p>
        <el-button @click="load">重新读取</el-button>
      </slot>
    </div>

    <el-skeleton v-else-if="loading" :rows="5" animated aria-label="列表加载中" />

    <div v-else-if="!rows.length" class="state-panel">
      <slot name="empty">
        <AppEmptyState :title="emptyTitle" :description="emptyDescription" compact />
      </slot>
    </div>

    <slot v-else :rows="rows" :loading="loading" :reload="load" />

    <div v-if="!loadError && total > 0" class="pager">
      <span class="pager-note">共 {{ total }} 条</span>
      <el-pagination
        v-model:current-page="query.page"
        :page-size="query.size"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="sizes, prev, pager, next, jumper"
        @current-change="load"
        @size-change="handleSizeChange"
      />
    </div>
  </el-card>
</template>

<style scoped>
.table-page-card {
  width: 100%;
  min-width: 0;
  overflow: hidden;
}

.table-page-card :deep(.el-card__body) {
  min-width: 0;
  padding: 0;
}

.table-page-card :deep(.el-card__header) {
  padding: 16px 20px;
  background: var(--bg-surface);
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  min-height: 40px;
}

.title-area {
  min-width: 0;
}

.title-area h2 {
  margin: 0;
  color: var(--ink-primary);
  font-family: var(--el-font-family);
  font-size: 18px;
  font-weight: 700;
}

.title-area p {
  margin: 4px 0 0;
  color: var(--ink-secondary);
  font-size: 13px;
  line-height: 1.5;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
  margin-left: auto;
}

.table-tools {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 20px;
  background: var(--bg-surface);
  border-bottom: 1px solid var(--line-hairline);
}

.filter-form {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.filter-form :deep(.el-form-item) {
  margin: 0;
}

.keyword-input {
  width: min(280px, 30vw);
}

.status-select {
  width: 138px;
}

.more-filters {
  display: flex;
  flex-basis: 100%;
  flex-wrap: wrap;
  gap: 8px;
  padding-top: 8px;
}

.more-filters :deep(.el-form-item) {
  margin: 0;
}

.filter-actions {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 4px;
}

.query-button {
  min-height: 40px;
  color: var(--accent);
  border-color: #8eb8b1;
  background: #fff;
}

.query-button:hover {
  background: var(--bg-accent-soft);
  border-color: var(--accent);
}

.more-button,
.reset-button {
  min-height: 40px;
  color: var(--ink-secondary);
}

.chevron {
  display: inline-block;
  margin-left: 4px;
  font-size: 13px;
  transition: transform 0.16s ease;
}

.chevron.open {
  transform: rotate(180deg);
}

.state-panel {
  display: flex;
  min-height: 220px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 28px;
  color: var(--ink-secondary);
  text-align: center;
}

.state-panel strong {
  color: var(--ink-primary);
  font-size: 15px;
}

.state-panel p {
  max-width: 440px;
  margin: 6px 0 14px;
  font-size: 13px;
  line-height: 1.6;
}

.state-panel.is-error {
  background: #fff9f1;
}

.pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 13px 20px 15px;
  background: var(--bg-surface);
  border-top: 1px solid var(--line-hairline);
}

.pager-note {
  flex: 0 0 auto;
  color: var(--ink-secondary);
  font-size: 13px;
}

@media (max-width: 820px) {
  .header {
    align-items: flex-start;
    flex-direction: column;
  }

  .toolbar {
    width: 100%;
    justify-content: flex-start;
    margin-left: 0;
  }

  .table-tools {
    align-items: stretch;
    flex-direction: column;
    padding: 12px 16px;
  }

  .keyword-input,
  .status-select {
    width: 100%;
  }

  .filter-form {
    align-items: stretch;
    flex-direction: column;
  }

  .filter-form :deep(.el-form-item),
  .filter-form :deep(.el-input),
  .filter-form :deep(.el-select) {
    width: 100% !important;
    margin: 0;
  }

  .filter-actions {
    width: 100%;
    justify-content: flex-end;
  }

  .pager {
    align-items: flex-start;
    flex-direction: column;
  }

  .pager :deep(.el-pagination) {
    width: 100%;
    justify-content: flex-start;
    flex-wrap: wrap;
    gap: 8px 4px;
  }

  .pager :deep(.el-pagination__sizes),
  .pager :deep(.el-pagination__jump) {
    display: none;
  }
}

@media (max-width: 520px) {
  .table-page-card :deep(.el-card__header) {
    padding: 14px 16px;
  }

  .toolbar {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .toolbar :deep(.el-button) {
    width: 100%;
    min-height: 44px;
    margin-left: 0;
  }

  .filter-actions {
    display: grid;
    grid-template-columns: auto 1fr auto;
  }

  .filter-actions :deep(.el-button) {
    min-height: 44px;
    margin-left: 0;
  }

  .pager {
    padding-inline: 16px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .chevron {
    transition: none;
  }
}
</style>
