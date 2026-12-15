<script setup>
import { onMounted, reactive, ref } from 'vue'

const props = defineProps({
  title: { type: String, default: '' },
  fetch: { type: Function, required: true },
  keywordPlaceholder: { type: String, default: '请输入关键字' },
  showKeyword: { type: Boolean, default: true },
  showStatus: { type: Boolean, default: true }
})

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ page: 1, size: 10, keyword: '', status: undefined })

async function load() {
  loading.value = true
  try {
    const data = await props.fetch({ ...query })
    rows.value = data?.records || []
    total.value = Number(data?.total || 0)
    query.page = Number(data?.current || query.page)
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  load()
}

function reset() {
  query.keyword = ''
  query.status = undefined
  query.page = 1
  load()
}

function handleSizeChange(size) {
  query.size = size
  query.page = 1
  load()
}

onMounted(load)

defineExpose({ load, search, reset })
</script>

<template>
  <el-card shadow="never">
    <template #header>
      <div class="header">
        <span class="title">{{ title }}</span>
        <div class="toolbar">
          <slot name="toolbar" />
        </div>
      </div>
    </template>

    <el-form inline class="search-bar" @submit.prevent>
      <el-form-item v-if="showKeyword">
        <el-input
          v-model="query.keyword"
          :placeholder="keywordPlaceholder"
          clearable
          style="width: 220px"
          @keyup.enter="search"
        />
      </el-form-item>
      <el-form-item v-if="showStatus">
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
      </el-form-item>
      <slot name="search" :query="query" />
      <el-form-item>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </el-form-item>
    </el-form>

    <slot :rows="rows" :loading="loading" :reload="load" />

    <div class="pager">
      <el-pagination
        v-model:current-page="query.page"
        :page-size="query.size"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next, jumper"
        @current-change="load"
        @size-change="handleSizeChange"
      />
    </div>
  </el-card>
</template>

<style scoped>
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
}

.title {
  color: var(--ink-primary);
  font-family: "Noto Serif SC", "Songti SC", "STSong", serif;
  font-size: 18px;
  font-weight: 650;
  letter-spacing: -0.015em;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.search-bar {
  margin-bottom: 14px;
  padding: 14px 14px 0;
  background: #f1f5f3;
  border: 1px solid #e0e8e4;
  border-radius: 12px;
}

.search-bar :deep(.el-form-item) {
  margin-bottom: 14px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid var(--line-hairline);
}

@media (max-width: 720px) {
  .header {
    align-items: flex-start;
    flex-direction: column;
  }

  .toolbar {
    width: 100%;
  }

  .search-bar {
    padding: 12px 12px 0;
  }

  .search-bar :deep(.el-form-item),
  .search-bar :deep(.el-input),
  .search-bar :deep(.el-select) {
    width: 100% !important;
    margin-right: 0;
  }

  .pager {
    justify-content: flex-start;
    overflow-x: auto;
  }
}
</style>
