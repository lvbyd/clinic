<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { experienceApi } from '../../api/experience'
import { usePatientStore } from '../../store/patient'
import AppEmptyState from '../../components/AppEmptyState.vue'

const router = useRouter()
const store = usePatientStore()
const rows = ref([])
const unreadOnly = ref(false)
const loading = ref(false)
const expandedIds = ref(new Set())

const TYPE_LABELS = {
  REG_SUCCESS: '挂号成功',
  VISIT_REMIND: '就诊提醒',
  EXAM_PAY: '检查待缴费',
  EXAM_REPORT: '检查报告',
  RX_PAY: '处方待缴费',
  RX_PICKUP: '取药提醒',
  REFUND: '退费结果',
  SYSTEM: '系统通知',
  CONSULT_REPLY: '复诊回复',
  CONSULTATION_REPLY: '复诊回复',
  ONLINE_REPLY: '复诊回复'
}

function typeLabel(type) {
  return TYPE_LABELS[type] || '通知'
}

function isExpanded(id) {
  return expandedIds.value.has(id)
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : ''
}

async function load() {
  loading.value = true
  try {
    const data = await experienceApi.notifications({
      page: 1,
      size: 100,
      unread: unreadOnly.value || undefined
    })
    rows.value = data.records
    expandedIds.value = new Set()
  } catch {
    rows.value = []
  } finally {
    loading.value = false
  }
}

async function toggleMessage(item) {
  const next = new Set(expandedIds.value)
  const opening = !next.has(item.id)
  if (opening) {
    next.add(item.id)
  } else {
    next.delete(item.id)
  }
  expandedIds.value = next

  if (opening && !item.isRead) {
    try {
      await experienceApi.read(item.id)
      item.isRead = 1
    } catch {
      // 展开状态仍保留；读取接口失败时不要误标为已读。
    }
  }
}

function collapseMessage(item) {
  const next = new Set(expandedIds.value)
  next.delete(item.id)
  expandedIds.value = next
}

function viewDetail(item) {
  if (item.linkPath) {
    router.push(item.linkPath)
  }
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
      <div>
        <h1>消息中心</h1>
        <p>挂号、检查、处方和复诊进度会及时送到这里。</p>
      </div>
      <div class="toolbar">
        <el-switch v-model="unreadOnly" active-text="只看未读" />
        <el-button type="primary" plain @click="readAll">全部已读</el-button>
      </div>
    </header>

    <div v-loading="loading" class="message-list">
      <article
        v-for="item in rows"
        :key="item.id"
        class="message-item"
        :class="{ unread: !item.isRead, expanded: isExpanded(item.id) }"
      >
        <button
          type="button"
          class="message-trigger"
          :aria-expanded="isExpanded(item.id)"
          @click="toggleMessage(item)"
        >
          <span
            class="unread-slot"
            :class="{ invisible: item.isRead }"
            :aria-label="item.isRead ? undefined : '未读'"
          />
          <span class="message-content">
            <span class="type">{{ typeLabel(item.type) }}</span>
            <strong class="message-title">{{ item.title }}</strong>
            <span
              class="message-preview"
              :class="{ expanded: isExpanded(item.id) }"
            >{{ item.content || '暂无正文' }}</span>
          </span>
          <span class="message-aside">
            <time>{{ formatTime(item.createTime) }}</time>
            <i aria-hidden="true">{{ isExpanded(item.id) ? '⌃' : '⌄' }}</i>
          </span>
        </button>

        <Transition name="expand">
          <div v-if="isExpanded(item.id)" class="message-expanded">
            <div class="message-actions">
              <button type="button" class="message-action secondary" @click="collapseMessage(item)">
                收起
              </button>
              <button
                v-if="item.linkPath"
                type="button"
                class="message-action primary"
                @click="viewDetail(item)"
              >
                查看详情
              </button>
            </div>
          </div>
        </Transition>
      </article>

      <AppEmptyState
        v-if="!loading && !rows.length"
        title="暂时没有消息"
        description="挂号、检查、处方和复诊进度会显示在这里。"
      >
        <button type="button" class="empty-home-button" @click="router.push('/patient/home')">返回首页</button>
      </AppEmptyState>
    </div>
  </section>
</template>

<style scoped>
.patient-feature {
  max-width: 960px;
  margin: 0 auto;
  padding: 20px 0 64px;
}

.feature-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  margin-bottom: 22px;
}

.eyebrow {
  margin: 0;
  color: var(--patient-teal);
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.16em;
}

h1 {
  margin: 4px 0 8px;
  font: 700 36px/1.15 var(--patient-title-font);
}

.feature-head p:last-child {
  margin: 0;
  color: var(--patient-muted);
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 14px;
}

.message-list {
  min-height: 260px;
  overflow: hidden;
  background: var(--patient-paper);
  border: 1px solid var(--patient-line);
  border-radius: 16px;
}

.message-item {
  overflow: hidden;
  border-bottom: 1px solid var(--patient-line);
  transition: background-color 0.18s ease;
}

.message-item:last-of-type {
  border-bottom: 0;
}

.message-item.expanded {
  background: #f5f9ff;
}

.message-trigger {
  display: grid;
  grid-template-columns: 8px minmax(0, 1fr) auto;
  gap: 14px;
  align-items: start;
  width: 100%;
  padding: 20px 22px 16px;
  color: inherit;
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: 0;
  font: inherit;
}

.message-trigger:focus-visible {
  outline: 2px solid var(--patient-teal);
  outline-offset: -2px;
}

.unread-slot {
  display: block;
  width: 7px;
  height: 7px;
  margin-top: 7px;
  background: var(--accent);
  border-radius: 50%;
}

.unread-slot.invisible {
  visibility: hidden;
}

.message-content {
  display: block;
  min-width: 0;
}

.type {
  display: inline-flex;
  margin-bottom: 5px;
  padding: 2px 7px;
  color: var(--patient-teal);
  background: #e8f1ff;
  border-radius: 99px;
  font-size: 11px;
  font-weight: 800;
}

.message-title {
  display: block;
  color: var(--patient-ink);
  font-size: 16px;
  font-weight: 650;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.message-item.unread .message-title {
  font-weight: 800;
}

.message-preview {
  display: -webkit-box;
  margin-top: 7px;
  overflow: hidden;
  color: var(--patient-muted);
  line-height: 1.7;
  overflow-wrap: anywhere;
  white-space: normal;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.message-preview.expanded {
  display: block;
  overflow: visible;
  color: #435d59;
  -webkit-line-clamp: unset;
}

.message-aside {
  display: flex;
  align-items: flex-end;
  flex-direction: column;
  gap: 8px;
  color: var(--patient-muted);
}

.message-aside time {
  font-size: 12px;
  white-space: nowrap;
}

.message-aside i {
  color: var(--patient-teal);
  font-size: 16px;
  font-style: normal;
  line-height: 1;
}

.message-expanded {
  padding: 0 22px 18px 58px;
}

.message-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding-top: 13px;
  border-top: 1px dashed var(--patient-line);
}

.message-action {
  min-width: 92px;
  min-height: 42px;
  padding: 0 18px;
  cursor: pointer;
  border-radius: 9px;
  font: inherit;
  font-weight: 650;
}

.message-action.secondary {
  color: var(--patient-muted-strong);
  background: #fff;
  border: 1px solid var(--patient-line);
}

.message-action.primary {
  color: #fff;
  background: var(--patient-teal);
  border: 1px solid var(--patient-teal);
}

.message-action:focus-visible {
  outline: 2px solid var(--patient-teal);
  outline-offset: 2px;
}

.empty-home-button {
  min-height: 42px;
  padding: 0 18px;
  color: #fff;
  cursor: pointer;
  background: var(--patient-teal);
  border: 0;
  border-radius: 8px;
  font: inherit;
}

.expand-enter-active,
.expand-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}

.expand-enter-from,
.expand-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

@media (max-width: 640px) {
  .patient-feature {
    padding-top: 14px;
  }

  .feature-head {
    align-items: stretch;
    flex-direction: column;
    gap: 16px;
  }

  .toolbar {
    justify-content: space-between;
  }

  .message-trigger {
    grid-template-columns: 8px minmax(0, 1fr) auto;
    gap: 10px;
    padding: 17px 14px 14px;
  }

  .message-title {
    font-size: 15px;
  }

  .message-aside time {
    max-width: 68px;
    line-height: 1.35;
    text-align: right;
    white-space: normal;
  }

  .message-expanded {
    padding: 0 14px 16px 32px;
  }

  .message-actions {
    justify-content: stretch;
    gap: 8px;
  }

  .message-action {
    min-height: 44px;
    flex: 1 1 0;
  }
}
</style>
