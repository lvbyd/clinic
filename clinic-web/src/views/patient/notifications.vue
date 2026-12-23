<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppEmptyState from '../../components/AppEmptyState.vue'
import { experienceApi } from '../../api/experience'
import { usePatientNotificationStore } from '../../store/patientNotifications'
import { usePatientStore } from '../../store/patient'
import { sanitizeTimeSlotText } from '../../utils/schedule'

const router = useRouter()
const store = usePatientStore()
const notificationStore = usePatientNotificationStore()

const rows = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const selectedCategory = ref('all')
const loading = ref(true)
const readingAll = ref(false)
const expandedIds = ref(new Set())

const CATEGORIES = [
  { key: 'all', label: '全部', field: 'total' },
  { key: 'visit', label: '就诊提醒', field: 'visitReminders' },
  { key: 'payment', label: '缴费通知', field: 'payment' },
  { key: 'report', label: '报告通知', field: 'report' },
  { key: 'followUp', label: '复诊安排', field: 'followUp' },
  { key: 'system', label: '系统通知', field: 'system' }
]

const TYPE_LABELS = {
  REG_SUCCESS: '挂号成功',
  REG_RESCHEDULE: '挂号改期',
  FOLLOW_UP: '医生复诊安排',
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

const TYPE_LINKS = {
  REG_SUCCESS: '/patient/appointments',
  REG_RESCHEDULE: '/patient/appointments',
  FOLLOW_UP: '/patient/appointments',
  VISIT_REMIND: '/patient/appointments',
  EXAM_PAY: '/patient/prescriptions',
  RX_PAY: '/patient/prescriptions',
  RX_PICKUP: '/patient/prescriptions',
  REFUND: '/patient/prescriptions',
  EXAM_REPORT: '/patient/exams',
  SYSTEM: '/patient/home',
  CONSULT_REPLY: '/patient/consultation',
  CONSULTATION_REPLY: '/patient/consultation',
  ONLINE_REPLY: '/patient/consultation'
}

const categories = computed(() => CATEGORIES.map(category => ({
  ...category,
  unread: Number(notificationStore[category.field] || 0)
})))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

function typeLabel(type) {
  return TYPE_LABELS[type] || '通知'
}

function detailPath(item) {
  return item.linkPath || TYPE_LINKS[item.type] || '/patient/home'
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
      page: page.value,
      size: pageSize,
      category: selectedCategory.value === 'all' ? undefined : selectedCategory.value
    })
    rows.value = (data.records || []).map(item => ({
      ...item,
      title: sanitizeTimeSlotText(item.title),
      content: sanitizeTimeSlotText(item.content)
    }))
    total.value = Number(data.total || 0)
    expandedIds.value = new Set()
    notificationStore.sync(data.summary)
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

async function toggleMessage(item) {
  const next = new Set(expandedIds.value)
  if (next.has(item.id)) next.delete(item.id)
  else {
    next.add(item.id)
    if (!item.isRead) {
      try {
        await notificationStore.markRead(item.id)
        item.isRead = 1
      } catch { next.delete(item.id) }
    }
  }
  expandedIds.value = next
}

function collapseMessage(item) {
  const next = new Set(expandedIds.value)
  next.delete(item.id)
  expandedIds.value = next
}

async function viewDetail(item) {
  try {
    if (!item.isRead) {
      await notificationStore.markRead(item.id)
      item.isRead = 1
    }
    await router.push(detailPath(item))
  } catch {
    // 未读状态写库失败时不跳转，避免造成“已展示但未持久化”的假状态。
  }
}

async function readAll() {
  if (!notificationStore.total) return
  readingAll.value = true
  try {
    await notificationStore.markAllRead()
    rows.value.forEach(item => { item.isRead = 1 })
    ElMessage.success('已全部标为已读')
  } finally {
    readingAll.value = false
  }
}

async function selectCategory(key) {
  if (selectedCategory.value === key) return
  selectedCategory.value = key
  page.value = 1
  await load()
}

async function changePage(nextPage) {
  page.value = nextPage
  await load()
}

watch(() => store.selectedPatientId, async () => {
  page.value = 1
  await load()
})

onMounted(load)
</script>

<template>
  <section class="notification-center">
    <header class="center-heading">
      <div>
        <h1>消息中心</h1>
        <p>挂号、检查、处方和复诊进度集中汇总在这里。</p>
      </div>
      <button
        type="button"
        class="mark-all-button"
        :disabled="!notificationStore.total || readingAll"
        @click="readAll"
      >
        {{ readingAll ? '处理中…' : '全部已读' }}
      </button>
    </header>

    <div class="category-summary" role="tablist" aria-label="消息分类">
      <button
        v-for="category in categories"
        :key="category.key"
        type="button"
        role="tab"
        class="category-card"
        :class="{ active: selectedCategory === category.key }"
        :aria-selected="selectedCategory === category.key"
        @click="selectCategory(category.key)"
      >
        <span>{{ category.label }}</span>
        <strong :class="{ hasUnread: category.unread > 0 }">{{ category.unread }}</strong>
        <small>{{ category.unread ? '条未读' : '已读完' }}</small>
      </button>
    </div>

    <div v-loading="loading" class="message-panel">
      <div class="list-heading">
        <strong>{{ categories.find(item => item.key === selectedCategory)?.label }}</strong>
        <span>{{ total }} 条消息 · 按时间倒序</span>
      </div>

      <el-skeleton v-if="loading" :rows="5" animated />
      <div v-else-if="rows.length" class="message-list">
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
            :aria-controls="`message-body-${item.id}`"
            @click="toggleMessage(item)"
          >
            <span class="read-state" :class="{ unread: !item.isRead }">
              {{ item.isRead ? '已读' : '未读' }}
            </span>
            <span class="message-copy">
              <span class="message-type">{{ typeLabel(item.type) }}</span>
              <strong>{{ item.title }}</strong>
              <span v-if="!isExpanded(item.id)" class="message-preview">{{ item.content || '暂无正文' }}</span>
            </span>
            <span class="message-time">
              <time>{{ formatTime(item.createTime) }}</time>
              <i aria-hidden="true">{{ isExpanded(item.id) ? '⌃' : '⌄' }}</i>
            </span>
          </button>

          <Transition name="message-expand">
            <div v-if="isExpanded(item.id)" :id="`message-body-${item.id}`" class="message-expanded">
              <p>{{ item.content || '暂无更多正文内容' }}</p>
              <div class="message-actions">
                <button type="button" class="action secondary" @click="collapseMessage(item)">收起</button>
                <button type="button" class="action primary" @click="viewDetail(item)">查看详情</button>
              </div>
            </div>
          </Transition>
        </article>
      </div>

      <AppEmptyState
        v-else-if="!loading"
        :title="selectedCategory === 'all' ? '暂时没有消息' : `暂无${categories.find(item => item.key === selectedCategory)?.label}`"
        :description="selectedCategory === 'all'
          ? '挂号、检查、缴费和复诊进度会及时送到这里。'
          : '这个分类下暂时没有新消息，可以看看其他分类。'"
      >
        <button
          v-if="selectedCategory !== 'all'"
          type="button"
          class="empty-action"
          @click="selectCategory('all')"
        >
          查看全部消息
        </button>
        <button v-else type="button" class="empty-action" @click="router.push('/patient/home')">返回首页</button>
      </AppEmptyState>

      <div v-if="totalPages > 1" class="message-pagination">
        <el-pagination
          background
          layout="prev, pager, next"
          :current-page="page"
          :page-size="pageSize"
          :total="total"
          @current-change="changePage"
        />
      </div>
    </div>
  </section>
</template>

<style scoped>
.notification-center {
  max-width: 1040px;
  margin: 0 auto;
  padding: 14px 0 64px;
  color: var(--patient-ink);
  font-family: var(--font-sans, "Microsoft YaHei", sans-serif);
}

.center-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 18px;
}

.center-heading h1 {
  margin: 0;
  color: var(--patient-ink);
  font-family: var(--font-sans, "Microsoft YaHei", sans-serif);
  font-size: clamp(25px, 3.2vw, 34px);
  font-weight: 760;
  letter-spacing: -0.035em;
  line-height: 1.2;
}

.center-heading p {
  margin: 7px 0 0;
  color: var(--patient-muted);
  font-size: 14px;
}

.mark-all-button,
.empty-action {
  min-height: 40px;
  padding: 0 15px;
  color: var(--patient-teal);
  cursor: pointer;
  background: #fff;
  border: 1px solid var(--patient-teal);
  border-radius: 9px;
  font: inherit;
  font-size: 13px;
  font-weight: 700;
}

.mark-all-button:disabled {
  color: #9aa7a5;
  cursor: not-allowed;
  border-color: #d4dddb;
  opacity: 0.75;
}

.category-summary {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 9px;
  margin-bottom: 14px;
}

.category-card {
  display: flex;
  min-width: 0;
  min-height: 104px;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  gap: 2px;
  padding: 12px;
  color: var(--patient-muted-strong);
  text-align: left;
  background: #fff;
  border: 1px solid var(--patient-line);
  border-radius: 12px;
  cursor: pointer;
  font: inherit;
  transition: border-color 0.16s ease, background-color 0.16s ease, transform 0.16s ease;
}

.category-card:hover {
  border-color: #8db5e8;
  transform: translateY(-1px);
}

.category-card:focus-visible {
  outline: 2px solid var(--patient-teal);
  outline-offset: 2px;
}

.category-card.active {
  color: #165ab5;
  background: #edf5ff;
  border-color: #69a0e8;
  box-shadow: 0 5px 16px rgba(34, 104, 194, 0.1);
}

.category-card > span {
  overflow: hidden;
  font-size: 13px;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.category-card strong {
  margin-top: 4px;
  color: #435367;
  font-size: 25px;
  line-height: 1;
}

.category-card strong.hasUnread {
  color: #1e67cf;
}

.category-card small {
  color: #7b899b;
  font-size: 11px;
}

.message-panel {
  min-height: 300px;
  overflow: hidden;
  background: #fff;
  border: 1px solid var(--patient-line);
  border-radius: 15px;
  box-shadow: 0 6px 18px rgba(35, 73, 126, 0.05);
}

.list-heading {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 17px;
  background: #f4f8fd;
  border-bottom: 1px solid #e3ebf4;
}

.list-heading strong {
  color: #1e2e42;
  font-size: 15px;
}

.list-heading span {
  color: #6b7b90;
  font-size: 12px;
}

.message-item {
  position: relative;
  border-bottom: 1px solid #e8edf4;
  transition: background-color 0.16s ease;
}

.message-item:last-child {
  border-bottom: 0;
}

.message-item.unread {
  background: #f7fbff;
}

.message-item.unread::before {
  position: absolute;
  z-index: 1;
  top: 18px;
  bottom: 18px;
  left: 0;
  width: 3px;
  background: #2372dd;
  border-radius: 0 3px 3px 0;
  content: "";
}

.message-item.expanded {
  background: #f2f7fe;
}

.message-trigger {
  display: grid;
  width: 100%;
  grid-template-columns: 48px minmax(0, 1fr) auto;
  gap: 12px;
  align-items: start;
  padding: 17px 18px 14px;
  color: inherit;
  text-align: left;
  background: transparent;
  border: 0;
  cursor: pointer;
  font: inherit;
}

.message-trigger:focus-visible {
  outline: 2px solid #2c73d8;
  outline-offset: -2px;
}

.read-state {
  display: inline-flex;
  justify-content: center;
  padding: 3px 6px;
  color: #6e7d90;
  background: #edf1f6;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
}

.read-state.unread {
  color: #fff;
  background: #2372dd;
}

.message-copy {
  display: block;
  min-width: 0;
}

.message-type {
  display: inline-flex;
  margin-bottom: 4px;
  color: #2866b5;
  font-size: 12px;
  font-weight: 700;
}

.message-copy strong {
  display: block;
  color: #182538;
  font-size: 15px;
  line-height: 1.5;
}

.message-item.unread .message-copy strong {
  font-weight: 780;
}

.message-preview {
  display: -webkit-box;
  margin-top: 4px;
  overflow: hidden;
  color: #6b7b8e;
  font-size: 13px;
  line-height: 1.55;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.message-time {
  display: flex;
  align-items: flex-end;
  flex-direction: column;
  gap: 7px;
  color: #78879a;
  font-size: 12px;
  white-space: nowrap;
}

.message-time i {
  color: #2b6bc3;
  font-size: 16px;
  font-style: normal;
}

.message-expanded {
  padding: 0 18px 17px 78px;
}

.message-expanded p {
  margin: 0;
  padding: 13px 15px;
  color: #34465d;
  background: #fff;
  border: 1px solid #dce7f4;
  border-radius: 10px;
  line-height: 1.75;
  white-space: pre-wrap;
}

.message-actions {
  display: flex;
  justify-content: flex-end;
  gap: 9px;
  margin-top: 11px;
}

.action {
  min-width: 92px;
  min-height: 40px;
  padding: 0 16px;
  cursor: pointer;
  border-radius: 8px;
  font: inherit;
  font-weight: 680;
}

.action.secondary {
  color: #52657c;
  background: #fff;
  border: 1px solid #cfdbea;
}

.action.primary {
  color: #fff;
  background: #216ecf;
  border: 1px solid #216ecf;
}

.action:focus-visible {
  outline: 2px solid #216ecf;
  outline-offset: 2px;
}

.message-pagination {
  display: flex;
  justify-content: center;
  padding: 16px;
  border-top: 1px solid #e8edf4;
}

.message-expand-enter-active,
.message-expand-leave-active {
  transition: opacity 0.16s ease, transform 0.16s ease;
}

.message-expand-enter-from,
.message-expand-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

@media (max-width: 900px) {
  .category-summary {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .notification-center {
    padding-top: 4px;
  }

  .center-heading {
    align-items: center;
  }

  .center-heading p {
    display: none;
  }

  .category-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 8px;
  }

  .category-card {
    min-height: 88px;
    padding: 10px 12px;
  }

  .category-card strong {
    font-size: 22px;
  }

  .list-heading {
    padding: 12px 14px;
  }

  .message-trigger {
    grid-template-columns: 44px minmax(0, 1fr);
    gap: 9px;
    padding: 15px 13px 13px;
  }

  .message-time {
    grid-column: 2;
    align-items: center;
    flex-direction: row;
    justify-content: space-between;
  }

  .message-expanded {
    padding: 0 13px 15px;
  }

  .message-actions {
    display: grid;
    grid-template-columns: 1fr 1fr;
  }

  .action {
    min-height: 44px;
  }
}
</style>
