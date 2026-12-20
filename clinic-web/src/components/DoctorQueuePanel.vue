<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import FollowUpDialog from './FollowUpDialog.vue'
import { clinicApi } from '../api/clinic'

const route = useRoute()
const router = useRouter()
const tabs = [
  { key: 'pending', label: '待接诊', countKey: 'pending' },
  { key: 'in_progress', label: '接诊中', countKey: 'inProgress' },
  { key: 'completed', label: '今日已接诊', countKey: 'completed' },
  { key: 'no_show', label: '爽约未到', countKey: 'noShow' }
]
const initialTab = tabs.some(item => item.key === route.query.tab)
  ? route.query.tab
  : Number(route.query.visitStatus) === 2 ? 'in_progress' : 'pending'
const activeTab = ref(initialTab)
const loading = ref(false)
const error = ref('')
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const keyword = ref('')
const counts = reactive({ pending: 0, inProgress: 0, completed: 0, noShow: 0 })
const followUpVisible = ref(false)
const followUpTarget = ref(null)

const activeLabel = computed(() => tabs.find(tab => tab.key === activeTab.value)?.label || '待接诊')
const emptyTitle = computed(() => ({
  pending: '暂无待接诊患者',
  in_progress: '暂无接诊中患者',
  completed: '今日暂无已完成就诊',
  no_show: '暂无有效期内爽约患者'
}[activeTab.value]))
const emptyDescription = computed(() => ({
  pending: '有效期内、今天及未来的待就诊挂号会显示在这里；今天号源优先。',
  in_progress: '已开始但尚未完成就诊的患者会保留在这里。',
  completed: '按完成时间统计今天已完成就诊的患者，可直接查看病历或安排复诊。',
  no_show: '这里只显示原号源日期已过、尚未签到且仍在有效期内的挂号。'
}[activeTab.value]))

function reportText(status) {
  return { READY: '已出待查看', VIEWED: '已查看', UNREPORTED: '未出', NONE: '无报告' }[status] || '未出'
}

function reportTone(status) {
  return status === 'READY' ? 'warning'
    : status === 'VIEWED' ? 'success'
      : status === 'UNREPORTED' ? 'primary' : 'info'
}

function validityText(row) {
  if (!row.validUntil) return '—'
  const date = String(row.validUntil).slice(0, 10)
  if (activeTab.value === 'no_show') {
    return Number(row.remainingDays) === 0 ? '今天到期' : `剩余 ${row.remainingDays} 天`
  }
  return `有效期至 ${date.slice(5, 7)} 月 ${date.slice(8, 10)} 日`
}

function isFutureDate(value) {
  if (!value) return false
  const now = new Date()
  const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
  return value > today
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const params = { page: page.value, size: size.value, tab: activeTab.value, keyword: keyword.value.trim() || undefined }
    const [result, summary] = await Promise.all([
      clinicApi.queue(params),
      clinicApi.queueSummary({ keyword: params.keyword }, { silent: true })
    ])
    rows.value = result?.records || []
    total.value = Number(result?.total || 0)
    Object.keys(counts).forEach(key => { counts[key] = Number(summary?.[key] || 0) })
  } catch (reason) {
    rows.value = []
    total.value = 0
    error.value = reason?.message || '队列读取失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function switchTab(key) {
  if (activeTab.value === key) return
  activeTab.value = key
  page.value = 1
  const nextQuery = { ...route.query, tab: key }
  delete nextQuery.visitStatus
  router.replace({ query: nextQuery })
  load()
}

function search() {
  page.value = 1
  load()
}

function changePage(next) {
  page.value = next
  load()
}

function openVisit(row) {
  router.push(`/clinic/visit/${row.regId}`)
}

function openRecord(row) {
  if (row.recordId) router.push(`/clinic/records/${row.recordId}`)
  else openVisit(row)
}

function openHistory(row) {
  router.push(`/clinic/patients/${row.patientId}/records`)
}

function arrangeFollowUp(row) {
  followUpTarget.value = row
  followUpVisible.value = true
}

async function supplement(row) {
  const confirmed = await ElMessageBox.confirm(
    `将为 ${row.patientName} 补签到并开始接诊。原号源为 ${row.workDate} ${row.timeSlot}，是否继续？`,
    '补接诊确认',
    { confirmButtonText: '接诊', cancelButtonText: '取消', type: 'warning' }
  ).then(() => true).catch(() => false)
  if (!confirmed) return
  try {
    await clinicApi.supplementStart(row.regId)
    ElMessage.success('补签到成功，已进入接诊')
    router.push(`/clinic/visit/${row.regId}`)
  } catch {
    await load()
  }
}

function reloadAfterFollowUp() {
  load()
}

onMounted(load)
</script>

<template>
  <section class="doctor-queue-panel">
    <div class="status-tabs" role="tablist" aria-label="医生接诊队列">
      <button
        v-for="tab in tabs"
        :key="tab.key"
        type="button"
        role="tab"
        :aria-selected="activeTab === tab.key"
        :class="{ active: activeTab === tab.key }"
        @click="switchTab(tab.key)"
      >
        <span>{{ tab.label }}</span>
        <strong>{{ counts[tab.countKey] }}</strong>
      </button>
    </div>

    <div class="queue-tools">
      <div>
        <h2>{{ activeLabel }}</h2>
        <p>{{ emptyDescription }}</p>
      </div>
      <el-input
        v-model="keyword"
        clearable
        placeholder="患者姓名 / 挂号号 / 手机号"
        style="width: 280px"
        @keyup.enter="search"
        @clear="search"
      />
      <el-button type="primary" :loading="loading" @click="search">查询</el-button>
    </div>

    <div v-if="error" class="queue-state error" role="alert">
      <strong>队列读取失败</strong>
      <span>{{ error }}</span>
      <el-button @click="load">重试</el-button>
    </div>
    <el-empty v-else-if="!loading && !rows.length" :description="emptyTitle">
      <p>{{ emptyDescription }}</p>
    </el-empty>

    <el-table v-else v-loading="loading" :data="rows" row-key="regId" class="queue-table">
      <el-table-column label="患者" min-width="210">
        <template #default="{ row }">
          <div class="primary-cell">
            <strong>{{ row.patientName || '姓名待确认' }}</strong>
            <span>{{ row.patientGender === 1 ? '男' : row.patientGender === 2 ? '女' : '性别待确认' }}<template v-if="row.patientAge != null"> · {{ row.patientAge }} 岁</template></span>
            <small>{{ row.regNo }}</small>
            <small v-if="row.allergyHistory" class="risk">过敏：{{ row.allergyHistory }}</small>
          </div>
        </template>
      </el-table-column>

      <el-table-column label="号源日期与时段" min-width="165">
        <template #default="{ row }">
          <div class="primary-cell">
            <strong>{{ row.workDate || '—' }} {{ row.timeSlot || '' }}</strong>
            <span v-if="row.checkedIn" class="checked">已签到</span>
            <span v-else>{{ activeTab === 'no_show' ? '原号源未到' : activeTab === 'completed' ? '已完成就诊' : '待签到' }}</span>
          </div>
        </template>
      </el-table-column>

      <el-table-column v-if="activeTab === 'completed'" label="诊断与单据" min-width="245">
        <template #default="{ row }">
          <div class="primary-cell">
            <strong>{{ row.diagnosisSummary || '诊断待补录' }}</strong>
            <span>检查单 {{ row.examinationCount || 0 }} 张 · 处方 {{ row.prescriptionCount || 0 }} 张</span>
            <el-tag :type="reportTone(row.reportStatus)" size="small" :effect="row.reportStatus === 'READY' ? 'dark' : 'light'">
              {{ reportText(row.reportStatus) }}<template v-if="row.reportStatus === 'READY' && row.readyReportCount > 1"> · {{ row.readyReportCount }} 份</template>
            </el-tag>
            <small v-if="row.completedTime">完成于 {{ String(row.completedTime).slice(5, 16).replace('T', ' ') }}</small>
          </div>
        </template>
      </el-table-column>

      <el-table-column v-else-if="activeTab === 'no_show'" label="爽约信息" min-width="190">
        <template #default="{ row }">
          <div class="primary-cell">
            <span>挂号费：<b :class="row.feePaid ? 'paid' : 'unpaid'">{{ row.feePaid ? '已缴' : '未缴' }}</b></span>
            <span>有效期：<b>{{ validityText(row) }}</b></span>
            <span>联系电话：{{ row.patientPhone || '未登记' }}</span>
          </div>
        </template>
      </el-table-column>

      <el-table-column v-else label="有效期" min-width="160">
        <template #default="{ row }">
          <div class="primary-cell">
            <span>{{ validityText(row) }}</span>
            <small v-if="row.remainingDays === 0">今天 23:59 前有效</small>
            <small v-else-if="activeTab === 'pending' && isFutureDate(row.workDate)">可提前到院签到</small>
          </div>
        </template>
      </el-table-column>

      <el-table-column label="操作" :width="activeTab === 'completed' ? 250 : 150" fixed="right" align="right">
        <template #default="{ row }">
          <template v-if="activeTab === 'pending'">
            <el-button
              v-if="row.canStart"
              v-permission="'clinic:prescribe'"
              type="primary"
              @click="openVisit(row)"
            >接诊</el-button>
            <el-button v-else @click="openVisit(row)">查看</el-button>
          </template>
          <template v-else-if="activeTab === 'in_progress'">
            <el-button
              v-if="row.canManage"
              v-permission="'clinic:prescribe'"
              type="primary"
              @click="openVisit(row)"
            >继续接诊</el-button>
            <el-button v-else @click="openVisit(row)">查看</el-button>
          </template>
          <template v-else-if="activeTab === 'completed'">
            <el-button type="primary" plain @click="openRecord(row)">查看病历</el-button>
            <el-button
              v-permission="'clinic:prescribe'"
              type="primary"
              @click="arrangeFollowUp(row)"
            >安排复诊</el-button>
          </template>
          <template v-else>
            <el-button
              v-if="row.canSupplement"
              v-permission="'clinic:prescribe'"
              type="primary"
              @click="supplement(row)"
            >接诊</el-button>
            <el-button @click="openHistory(row)">查看病历</el-button>
          </template>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="!error && total > 0" class="queue-pager">
      <span>共 {{ total }} 条</span>
      <el-pagination
        :current-page="page"
        :page-size="size"
        :total="total"
        layout="prev, pager, next"
        @current-change="changePage"
      />
    </div>

    <FollowUpDialog
      v-model="followUpVisible"
      :reg-id="followUpTarget?.regId"
      :patient-name="followUpTarget?.patientName || ''"
      @arranged="reloadAfterFollowUp"
    />
  </section>
</template>

<style scoped>
.doctor-queue-panel {
  display: grid;
  gap: 14px;
  padding: 16px;
  overflow: hidden;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-card);
}

.status-tabs {
  display: flex;
  gap: 6px;
  padding: 4px;
  overflow-x: auto;
  background: #edf3fa;
  border-radius: 12px;
}

.status-tabs button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-width: 132px;
  min-height: 42px;
  padding: 0 14px;
  color: #52677f;
  background: transparent;
  border: 0;
  border-radius: 9px;
  cursor: pointer;
  font: inherit;
  font-weight: 650;
}

.status-tabs button strong {
  min-width: 24px;
  padding: 2px 7px;
  color: #365a82;
  background: #dce9f8;
  border-radius: 999px;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.status-tabs button.active {
  color: #175fbd;
  background: #fff;
  box-shadow: 0 3px 12px rgba(35, 86, 145, .12);
}

.queue-tools {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.queue-tools > div {
  min-width: 220px;
  margin-right: auto;
}

.queue-tools h2 {
  margin: 0;
  color: var(--ink-primary);
  font-size: 18px;
}

.queue-tools p {
  margin: 4px 0 0;
  color: var(--ink-secondary);
  font-size: 13px;
}

.primary-cell {
  display: flex;
  min-width: 0;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}

.primary-cell strong {
  color: var(--ink-primary);
}

.primary-cell span,
.primary-cell small {
  color: var(--ink-secondary);
  font-size: 12px;
  line-height: 1.35;
}

.primary-cell .risk {
  color: #a52e25;
  font-weight: 650;
}

.primary-cell .checked { color: #17664b; font-weight: 650; }
.paid { color: #17664b; }
.unpaid { color: #a35a19; }

.queue-state {
  display: grid;
  place-items: center;
  gap: 8px;
  padding: 36px 16px;
  color: var(--ink-secondary);
  text-align: center;
}

.queue-state.error strong { color: #a52e25; }
.queue-pager { display: flex; align-items: center; justify-content: space-between; color: var(--ink-secondary); font-size: 13px; }

@media (max-width: 720px) {
  .doctor-queue-panel { padding: 12px; }
  .queue-tools :deep(.el-input) { width: 100% !important; }
  .queue-tools > div { min-width: 100%; }
  .status-tabs button { min-width: 108px; padding: 0 10px; }
  .queue-pager { align-items: flex-start; flex-direction: column; gap: 8px; }
}
</style>
