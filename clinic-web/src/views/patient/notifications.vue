<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { experienceApi } from '../../api/experience'
import { usePatientStore } from '../../store/patient'

const router = useRouter()
const store = usePatientStore()
const rows = ref([])
const unreadOnly = ref(false)
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const data = await experienceApi.notifications({ page: 1, size: 100, unread: unreadOnly.value || undefined })
    rows.value = data.records
  } finally {
    loading.value = false
  }
}

async function openMessage(item) {
  if (!item.isRead) {
    await experienceApi.read(item.id)
    item.isRead = 1
  }
  if (item.linkPath) router.push(item.linkPath)
}

async function readAll() {
  await experienceApi.readAll()
  await load()
  ElMessage.success('已全部标为已读')
}

watch(unreadOnly, load)
watch(() => store.selectedPatientId, load)
onMounted(load)
</script>

<template>
  <section class="patient-feature">
    <header class="feature-head">
      <div><p class="eyebrow">INBOX</p><h1>消息中心</h1><p>挂号、检查、处方和复诊进度会及时送到这里。</p></div>
      <div class="toolbar">
        <el-switch v-model="unreadOnly" active-text="只看未读" />
        <el-button type="primary" plain @click="readAll">全部已读</el-button>
      </div>
    </header>
    <div v-loading="loading" class="message-list">
      <button v-for="item in rows" :key="item.id" class="message-item" :class="{ unread: !item.isRead }" @click="openMessage(item)">
        <i v-if="!item.isRead" aria-label="未读" />
        <div><span class="type">{{ item.type }}</span><h2>{{ item.title }}</h2><p>{{ item.content }}</p></div>
        <time>{{ String(item.createTime).replace('T', ' ').slice(0, 16) }}</time>
      </button>
      <el-empty v-if="!loading && !rows.length" description="这里暂时没有消息">
        <el-button type="primary" @click="router.push('/patient/home')">返回首页</el-button>
      </el-empty>
    </div>
  </section>
</template>

<style scoped>
.patient-feature { max-width: 960px; margin: 0 auto; padding: 34px 0 64px; }
.feature-head { display: flex; align-items: flex-end; justify-content: space-between; margin-bottom: 22px; }
.eyebrow { margin: 0; color: var(--patient-teal); font-size: 12px; font-weight: 800; letter-spacing: .16em; }
h1 { margin: 4px 0 8px; font: 700 36px/1.15 var(--patient-title-font); }
.feature-head p:last-child { margin: 0; color: var(--patient-muted); }
.toolbar { display: flex; align-items: center; gap: 14px; }
.message-list { min-height: 260px; background: var(--patient-paper); border: 1px solid var(--patient-line); border-radius: 16px; overflow: hidden; }
.message-item { display: grid; grid-template-columns: 8px 1fr auto; gap: 14px; width: 100%; padding: 20px 22px; color: inherit; text-align: left; cursor: pointer; background: transparent; border: 0; border-bottom: 1px solid var(--patient-line); }
.message-item:last-child { border-bottom: 0; }
.message-item i { width: 7px; height: 7px; margin-top: 7px; background: #d94f3d; border-radius: 50%; }
.message-item h2 { display: inline; margin: 0 0 0 8px; font-size: 16px; }
.message-item.unread h2 { font-weight: 800; }
.message-item p { margin: 8px 0 0; color: var(--patient-muted); line-height: 1.65; }
.message-item time { color: var(--patient-muted); font-size: 12px; white-space: nowrap; }
.type { color: var(--patient-teal); font-size: 11px; font-weight: 800; }
@media (max-width: 640px) { .feature-head { align-items: stretch; flex-direction: column; gap: 16px; } .message-item { grid-template-columns: 8px 1fr; } .message-item time { grid-column: 2; } }
</style>
