<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import TablePage from '../../components/TablePage.vue'
import DoctorQueuePanel from '../../components/DoctorQueuePanel.vue'
import FollowUpDialog from '../../components/FollowUpDialog.vue'
import { clinicApi } from '../../api/clinic'
import { departmentApi } from '../../api/basic'
import { useUserStore } from '../../store/user'
import { useStaffBadgesStore } from '../../store/staffBadges'
import { formatVisitTime } from '../../utils/schedule'

const router = useRouter()
const route = useRoute()
const store = useUserStore()
const staffBadges = useStaffBadgesStore()
const depts = ref([])
const now = ref(new Date())
const activeTab = ref(route.query.view === 'schedule' ? 'schedule' : 'today')
const selectedDate = ref(typeof route.query.date === 'string' && route.query.date
  ? route.query.date : localDateKey(new Date()))
const selectedDoctorId = ref(null)
const adminDoctors = ref([])
const weekSummary = ref([])
const dayData = ref(null)
const scheduleLoading = ref(false)
const detailVisible = ref(false)
const selectedPatient = ref(null)
const reportReminders = ref([])
const reportReminderLoading = ref(false)
const reportReminderError = ref('')
const followUpVisible = ref(false)
const followUpRegId = ref(null)
const scheduleFilters = reactive({
  visitStatus: ['pending', 'completed'].includes(route.query.visitStatus) ? route.query.visitStatus : '',
  keyword: '',
  source: route.query.source === 'followup' ? 'followup' : ''
})
let clockTimer

const STATUS = {
  1: { text: '待接诊', tone: 'pending' },
  2: { text: '接诊中', tone: 'active' },
  3: { text: '已开方', tone: 'done' },
  4: { text: '已完成', tone: 'done' },
  5: { text: '已退号', tone: 'muted' },
  6: { text: '已退费', tone: 'muted' },
  8: { text: '待检查', tone: 'active' }
}

function localDateKey(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
function parseDate(value) {
  return new Date(`${value}T00:00:00`)
}
function mondayOf(value) {
  const date = parseDate(value)
  const offset = (date.getDay() + 6) % 7
  date.setDate(date.getDate() - offset)
  return localDateKey(date)
}
const weekStart = ref(mondayOf(localDateKey(new Date())))
const weekDays = computed(() => Array.from({ length: 7 }, (_, index) => {
  const date = parseDate(weekStart.value)
  date.setDate(date.getDate() + index)
  const key = localDateKey(date)
  const summary = weekSummary.value.find(item => item.date === key)
  return {
    key, date,
    label: `${date.getMonth() + 1}月${date.getDate()}日`,
    weekday: ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][date.getDay()],
    today: key === localDateKey(new Date()),
    selected: key === selectedDate.value,
    hasSchedule: summary?.hasSchedule || false,
    totalCount: summary?.totalCount || 0,
    pendingCount: summary?.pendingCount || 0
  }
}))
const filteredGroups = computed(() => {
  const keyword = scheduleFilters.keyword.trim().toLowerCase()
  return (dayData.value?.groups || []).map(group => ({
    ...group,
    patients: (group.patients || []).filter(patient => {
      const statusOk = !scheduleFilters.visitStatus || (
        scheduleFilters.visitStatus === 'pending'
          ? [1, 2].includes(patient.visitStatus)
          : patient.visitStatus === 4
      )
      const nameOk = !keyword || (patient.patientName || '').toLowerCase().includes(keyword)
      const sourceOk = !scheduleFilters.source
        || (scheduleFilters.source === 'followup' && patient.source === 7)
      return statusOk && nameOk && sourceOk
    })
  })).filter(group => group.patients.length)
})

async function loadWeek() {
  const end = parseDate(weekStart.value)
  end.setDate(end.getDate() + 6)
  weekSummary.value = await clinicApi.scheduleSummary({
    startDate: weekStart.value,
    endDate: localDateKey(end),
    doctorId: store.user?.roleCode === 'admin' ? selectedDoctorId.value : undefined
  }).catch(() => [])
}
async function loadDay() {
  scheduleLoading.value = true
  try {
    dayData.value = await clinicApi.scheduleDay({
      date: selectedDate.value,
      doctorId: store.user?.roleCode === 'admin' ? selectedDoctorId.value : undefined
    }).catch(() => null)
  } finally {
    scheduleLoading.value = false
  }
}
async function selectDate(value) {
  selectedDate.value = value
  await loadDay()
}
async function shiftWeek(offset) {
  const date = parseDate(weekStart.value)
  date.setDate(date.getDate() + offset * 7)
  weekStart.value = localDateKey(date)
  await loadWeek()
}
async function backToThisWeek() {
  const today = localDateKey(new Date())
  selectedDate.value = today
  weekStart.value = mondayOf(today)
  await Promise.all([loadWeek(), loadDay()])
}
async function jumpDate(value) {
  if (!value) return
  selectedDate.value = value
  weekStart.value = mondayOf(value)
  await Promise.all([loadWeek(), loadDay()])
}
async function switchTab(tab) {
  activeTab.value = tab
  if (tab === 'schedule') await Promise.all([loadWeek(), loadDay()])
}
function sourceText(source) {
  return source === 7 ? '医生复诊安排' : source === 2 ? '线上' : '现场'
}
function canTreat(patient) {
  return patient.canManage && selectedDate.value === localDateKey(new Date()) && [1, 2].includes(patient.visitStatus)
}
function openPatientDetail(patient) {
  selectedPatient.value = patient
  detailVisible.value = true
}

function fetchData(params) {
  return clinicApi.queue(params)
}

function waitingMinutes(value) {
  const time = new Date(value).getTime()
  if (!Number.isFinite(time)) return null
  return Math.max(0, Math.floor((now.value.getTime() - time) / 60000))
}

function waitingText(value) {
  const minutes = waitingMinutes(value)
  if (minutes == null) return '等待时长待刷新'
  if (minutes < 1) return '不到 1 分钟'
  if (minutes < 60) return `${minutes} 分钟`
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  return rest ? `${hours} 小时 ${rest} 分钟` : `${hours} 小时`
}

function nextPatient(rows) {
  return rows.find((row) => row.canManage && row.visitStatus === 1) || null
}

function rowClass({ row }, rows) {
  return nextPatient(rows)?.regId === row.regId ? 'next-patient-row' : ''
}

function openVisit(row) {
  router.push(`/clinic/visit/${row.regId}`)
}

function openPatientRecords(patient) {
  router.push(`/clinic/patients/${patient.patientId}/records`)
}

function openFollowUp(regId) {
  followUpRegId.value = regId
  followUpVisible.value = true
}

async function loadReportReminders() {
  if (!store.hasPerm('clinic:view')) return
  reportReminderLoading.value = true
  try {
    reportReminders.value = await clinicApi.reportReminders({ silent: true })
    reportReminderError.value = ''
  } catch (error) {
    // 保留上次成功结果，不能把接口失败当成“没有提醒”。
    reportReminderError.value = error?.message || '报告提醒读取失败，请重试'
  } finally {
    reportReminderLoading.value = false
  }
}

function openReportReminder(item) {
  if (!item.recordId) {
    reportReminderError.value = '该提醒缺少病历信息，请重新加载提醒后再试'
    return
  }
  router.push(`/clinic/records/${item.recordId}`)
}

onMounted(async () => {
  if (store.hasPerm('clinic:view')) {
    staffBadges.loadBadges({ force: true, withOldest: true })
    loadReportReminders()
  }
  clockTimer = window.setInterval(() => {
    now.value = new Date()
  }, 60000)
  if (store.hasPerm('basic:view')) {
    depts.value = (await departmentApi.options().catch(() => [])) || []
  }
  if (store.user?.roleCode === 'admin' && store.hasPerm('clinic:view')) {
    adminDoctors.value = await clinicApi.scheduleDoctors().catch(() => [])
  }
  if (activeTab.value === 'schedule') {
    await Promise.all([loadWeek(), loadDay()])
  }
})

onBeforeUnmount(() => {
  window.clearInterval(clockTimer)
})
</script>

<template>
  <div class="queue-page">
    <section v-if="reportReminders.length || reportReminderError" class="report-reminders" aria-label="报告已出待查看">
      <div class="reminder-title">
        <strong>报告已出待查看</strong>
        <span v-if="reportReminderError">提醒读取失败，已保留上次结果</span>
        <span v-else>{{ reportReminders.length }} 份报告在原就诊完成后出具</span>
        <button v-if="reportReminderError" type="button" class="reminder-retry" :disabled="reportReminderLoading"
          @click="loadReportReminders">{{ reportReminderLoading ? '重试中…' : '重试' }}</button>
      </div>
      <div v-if="reportReminderError" class="reminder-error" role="alert">
        <strong>报告提醒加载失败</strong>
        <span>{{ reportReminderError }}</span>
      </div>
      <button v-for="item in reportReminders" :key="`${item.regId}-${item.examOrderId}`" type="button"
        class="report-reminder" @click="openReportReminder(item)">
        <span><strong>{{ item.patientName || '患者' }}</strong> · 报告 {{ item.examOrderNo }}</span>
        <small>原挂号 {{ item.regNo }} · {{ item.reportedTime }} · 点击查看病历与报告</small>
      </button>
    </section>

    <div class="queue-topline">
      <div class="queue-tabs" role="tablist" aria-label="接诊视图">
        <button type="button" :class="{ active: activeTab === 'today' }" @click="switchTab('today')">今日队列</button>
        <button type="button" :class="{ active: activeTab === 'schedule' }" @click="switchTab('schedule')">日程总览</button>
      </div>
      <el-button v-if="store.user?.roleCode === 'doctor' && store.hasPerm('clinic:view')" plain
        @click="router.push('/basic/patient')">相关患者档案</el-button>
    </div>

  <DoctorQueuePanel v-if="activeTab === 'today' && store.user?.roleCode === 'doctor'" />

  <el-empty
    v-else-if="activeTab === 'today'"
    description="医生队列仅对已绑定医生档案的接诊账号开放，管理员及其他岗位请使用各自的工作台。"
  />

  <TablePage
    v-else-if="activeTab === 'today' && false"
    :fetch="fetchData"
    :initial-query="{ visitStatus: Number(route.query.visitStatus) || undefined }"
    :show-status="false"
    keyword-placeholder="患者姓名 / 挂号号"
    empty-title="暂无待接诊患者"
    empty-description="新挂号会按等待顺序出现在这里；可展开更多筛选查看其他日期或科室。"
  >
    <template #search="{ query }">
      <el-form-item>
        <el-date-picker
          v-model="query.date"
          type="date"
          placeholder="就诊日期"
          value-format="YYYY-MM-DD"
          clearable
          style="width: 150px"
        />
      </el-form-item>
      <el-form-item>
        <el-select v-model="query.visitStatus" placeholder="全部状态" clearable style="width: 130px">
          <el-option label="待接诊" :value="1" />
          <el-option label="接诊中" :value="2" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="depts.length">
        <el-select v-model="query.deptId" placeholder="全部科室" clearable style="width: 140px">
          <el-option v-for="d in depts" :key="d.id" :label="d.name" :value="d.id" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <div v-if="nextPatient(rows)" class="next-patient">
        <div class="next-copy">
          <span class="next-label">下一位</span>
          <strong>{{ nextPatient(rows).patientName }}</strong>
          <span v-if="nextPatient(rows).allergyHistory" class="risk-mark">
            过敏：{{ nextPatient(rows).allergyHistory }}
          </span>
          <span>
            {{ formatVisitTime(nextPatient(rows).workDate, nextPatient(rows).timeSlot) }}
            · 已等待 {{ waitingText(nextPatient(rows).regTime) }}
          </span>
        </div>
        <el-button
          v-permission="'clinic:prescribe'"
          type="primary"
          class="core-action"
          @click="openVisit(nextPatient(rows))"
        >
          开始接诊
        </el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="rows"
        :row-class-name="({ row }) => rowClass({ row }, rows)"
      >
        <el-table-column label="患者" min-width="230">
          <template #default="{ row }">
            <div class="patient-cell">
              <div class="patient-line">
                <strong>{{ row.patientName || '姓名待确认' }}</strong>
                <span>
                  {{ row.patientGender === 1 ? '男' : row.patientGender === 2 ? '女' : '性别待确认' }}
                  <template v-if="row.patientAge != null"> · {{ row.patientAge }} 岁</template>
                </span>
                <span v-if="row.allergyHistory" class="risk-mark">过敏：{{ row.allergyHistory }}</span>
              </div>
              <div class="patient-subline">
                <small>{{ row.regNo }}</small>
                <button type="button" class="record-link" @click="openPatientRecords(row)">历次病历</button>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="时段与等待" min-width="190">
          <template #default="{ row }">
            <div class="time-cell">
              <strong>{{ formatVisitTime(row.workDate, row.timeSlot) }}</strong>
              <span>已等待 {{ waitingText(row.regTime) }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="科室 / 医生" min-width="150">
          <template #default="{ row }">
            <strong class="secondary-strong">{{ row.deptName || '科室待确认' }}</strong>
            <small>{{ row.doctorName || '医生待确认' }}</small>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="status-pill" :class="`tone-${STATUS[row.visitStatus]?.tone || 'pending'}`">
              {{ STATUS[row.visitStatus]?.text || '状态待确认' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="128" fixed="right" align="right">
          <template #default="{ row }">
            <span
              v-if="nextPatient(rows)?.regId === row.regId"
              class="next-row-label"
            >
              下一位
            </span>
            <el-button
              v-if="row.canManage && row.visitStatus === 1"
              v-show="nextPatient(rows)?.regId !== row.regId"
              v-permission="'clinic:prescribe'"
              type="primary"
              class="core-action"
              @click="openVisit(row)"
            >
              接诊
            </el-button>
            <el-button
              v-else-if="row.canManage && row.visitStatus === 2"
              v-permission="'clinic:prescribe'"
              type="primary"
              class="core-action"
              @click="openVisit(row)"
            >
              继续接诊
            </el-button>
            <el-button v-else @click="openVisit(row)">
              {{ [1, 2].includes(row.visitStatus) ? '只读查看' : '查看病历' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </TablePage>

  <section v-if="activeTab === 'schedule'" class="schedule-overview" v-loading="scheduleLoading">
    <div class="schedule-toolbar">
      <div class="week-nav">
        <el-button aria-label="上一周" @click="shiftWeek(-1)">←</el-button>
        <strong>{{ weekStart }} 至 {{ weekDays[6].key }}</strong>
        <el-button aria-label="下一周" @click="shiftWeek(1)">→</el-button>
        <el-button @click="backToThisWeek">回到本周</el-button>
      </div>
      <div class="schedule-tools">
        <el-date-picker :model-value="selectedDate" type="date" value-format="YYYY-MM-DD"
          placeholder="跳到日期" @update:model-value="jumpDate" />
        <el-select v-if="store.user?.roleCode === 'admin'" v-model="selectedDoctorId"
          placeholder="全部医生" clearable style="width:150px"
          @change="async () => { await loadWeek(); await loadDay() }">
          <el-option v-for="doctor in adminDoctors" :key="doctor.id" :label="doctor.name" :value="doctor.id" />
        </el-select>
      </div>
    </div>

    <div class="week-strip" role="tablist" aria-label="本周日期">
      <button v-for="day in weekDays" :key="day.key" type="button" class="week-day"
        :class="{ today: day.today, selected: day.selected, empty: !day.hasSchedule }"
        @click="selectDate(day.key)">
        <span>{{ day.label }} · {{ day.weekday }}</span>
        <template v-if="day.hasSchedule">
          <strong>{{ day.totalCount }} 人</strong>
          <small>待接诊 {{ day.pendingCount }}</small>
        </template>
        <template v-else><strong>无排班</strong><small>暂无号源</small></template>
      </button>
    </div>

    <template v-if="dayData?.hasSchedule">
      <div class="day-summary">
        <span>当天总人数 <strong>{{ dayData.totalCount }}</strong></span>
        <span>待接诊 <strong>{{ dayData.pendingCount }}</strong></span>
        <span>已完成 <strong>{{ dayData.completedCount }}</strong></span>
        <span>剩余号源 <strong>{{ dayData.remainNum }}</strong></span>
      </div>
      <div class="schedule-filters">
        <el-input v-model="scheduleFilters.keyword" clearable placeholder="搜索患者姓名" style="width:220px" />
        <el-radio-group v-model="scheduleFilters.visitStatus">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="pending">待接诊</el-radio-button>
          <el-radio-button value="completed">已完成</el-radio-button>
        </el-radio-group>
        <span v-if="selectedDate !== localDateKey(new Date())" class="view-only-note">
          非今天仅查看，不能开始接诊
        </span>
      </div>

      <div v-if="filteredGroups.length" class="schedule-groups">
        <section v-for="group in filteredGroups" :key="group.timeSlot" class="schedule-group">
          <h3>{{ formatVisitTime(selectedDate, group.timeSlot) }} <small>{{ group.patients.length }} 人</small></h3>
          <div v-for="(patient, index) in group.patients" :key="patient.regId"
            class="schedule-patient" role="button" tabindex="0"
            @click="openPatientDetail(patient)" @keydown.enter="openPatientDetail(patient)">
            <span class="order-number">{{ index + 1 }}</span>
            <span class="schedule-patient-main">
              <strong>{{ patient.patientName }}</strong>
              <em v-if="patient.allergyHistory" class="risk-mark">过敏：{{ patient.allergyHistory }}</em>
              <small>{{ patient.gender === 2 ? '女' : '男' }} · {{ patient.age ?? '年龄未知' }} 岁 ·
                {{ sourceText(patient.source) }}挂号 · {{ patient.regFeePaid ? '挂号费已缴' : '挂号费未缴' }}</small>
            </span>
            <span class="status-pill" :class="`tone-${STATUS[patient.visitStatus]?.tone || 'pending'}`">
              {{ STATUS[patient.visitStatus]?.text || '状态待确认' }}
            </span>
            <span class="schedule-row-action">
              <el-button v-if="canTreat(patient) && patient.visitStatus === 1"
                v-permission="'clinic:prescribe'" type="primary" @click.stop="openVisit(patient)">接诊</el-button>
              <el-button v-else-if="canTreat(patient) && patient.visitStatus === 2"
                v-permission="'clinic:prescribe'" type="primary" @click.stop="openVisit(patient)">继续接诊</el-button>
              <span v-else>查看详情 →</span>
            </span>
          </div>
        </section>
      </div>
      <el-empty v-else description="当天暂无符合条件的挂号病人" />
    </template>
    <div v-else class="no-schedule">
      <el-empty description="当天无排班" />
      <p v-if="dayData?.nextScheduleDate">下一次排班：{{ dayData.nextScheduleDate }}</p>
    </div>
  </section>

  <el-drawer v-model="detailVisible" title="患者病历详情" size="520px">
    <template v-if="selectedPatient">
      <el-descriptions :column="2" border>
        <el-descriptions-item label="患者">{{ selectedPatient.patientName }}</el-descriptions-item>
        <el-descriptions-item label="挂号号">{{ selectedPatient.regNo }}</el-descriptions-item>
        <el-descriptions-item label="时段">{{ formatVisitTime(selectedDate, selectedPatient.timeSlot) }}</el-descriptions-item>
        <el-descriptions-item label="科室">{{ selectedPatient.deptName }}</el-descriptions-item>
        <el-descriptions-item label="过敏史" :span="2">{{ selectedPatient.allergyHistory || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="历史就诊次数">{{ selectedPatient.historyCount }} 次</el-descriptions-item>
        <el-descriptions-item label="最近诊断">{{ selectedPatient.lastDiagnosis || '暂无病历' }}</el-descriptions-item>
      </el-descriptions>
      <div class="drawer-actions">
        <el-button type="primary" @click="openPatientRecords(selectedPatient)">查看历次病历</el-button>
        <el-button @click="openVisit(selectedPatient)">本次接诊详情</el-button>
        <el-button v-if="selectedPatient.canManage" type="primary" plain
          @click="openFollowUp(selectedPatient.regId)">安排复诊</el-button>
      </div>
    </template>
  </el-drawer>
  <FollowUpDialog v-model="followUpVisible" :reg-id="followUpRegId"
    :patient-name="selectedPatient?.patientName || ''" />
  </div>
</template>

<style scoped>
.queue-page {
  display: grid;
  gap: 12px;
}

.report-reminders {
  display: grid;
  grid-template-columns: minmax(210px, .7fr) repeat(auto-fit, minmax(260px, 1fr));
  gap: 10px;
  padding: 13px;
  background: #fff8e8;
  border: 1px solid #ebcf98;
  border-radius: var(--radius-card);
}

.reminder-title {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 3px;
  color: #8e4a25;
}

.reminder-title span,
.report-reminder small {
  color: var(--ink-secondary);
  font-size: 12px;
}

.report-reminder {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  padding: 10px 12px;
  color: var(--ink-primary);
  text-align: left;
  background: rgba(255,255,255,.78);
  border: 1px solid #ead7b4;
  border-radius: 9px;
  cursor: pointer;
  font: inherit;
}

.report-reminder:hover { background: #fff; border-color: #c9954c; }
.reminder-retry { align-self: flex-start; min-height: 30px; padding: 0 10px; color: #8e4a25; cursor: pointer; background: #fff; border: 1px solid #d6aa64; border-radius: 7px; font: inherit; font-size: 12px; font-weight: 700; }
.reminder-error { display: flex; flex-direction: column; justify-content: center; gap: 4px; padding: 10px 12px; color: #9d2e25; background: #fff; border: 1px solid #e7b9b2; border-radius: 9px; }
.reminder-error span { color: #7a5a56; font-size: 12px; }
.drawer-actions { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 16px; }

.queue-tabs {
  display: inline-flex;
  justify-self: start;
  padding: 3px;
  background: var(--bg-subtle);
  border-radius: 10px;
}

.queue-topline {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.queue-tabs button {
  min-height: 38px;
  padding: 0 16px;
  color: var(--ink-secondary);
  background: transparent;
  border: 0;
  border-radius: 8px;
  cursor: pointer;
  font: inherit;
  font-size: 14px;
  font-weight: 650;
}

.queue-tabs button.active {
  color: var(--accent);
  background: var(--bg-surface);
  box-shadow: var(--shadow-card);
}

.schedule-overview {
  display: grid;
  gap: 12px;
  padding: 16px;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-card);
}

.schedule-toolbar,
.week-nav,
.schedule-tools {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.schedule-toolbar {
  justify-content: space-between;
}

.week-strip {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 8px;
}

.week-day {
  display: flex;
  min-height: 94px;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  padding: 12px;
  color: var(--ink-secondary);
  text-align: left;
  background: var(--bg-page);
  border: 1px solid var(--line);
  border-radius: 10px;
  cursor: pointer;
  font: inherit;
}

.week-day strong {
  color: var(--ink-primary);
  font-size: 16px;
}

.week-day small {
  font-size: 12px;
}

.week-day.today {
  border-color: #76aaa1;
}

.week-day.selected {
  color: #fff;
  background: var(--accent);
  border-color: var(--accent);
}

.week-day.selected strong,
.week-day.selected small {
  color: #fff;
}

.week-day.empty {
  color: var(--ink-muted);
  background: var(--bg-subtle);
}

.day-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 22px;
  padding: 12px 14px;
  color: var(--ink-secondary);
  background: var(--bg-accent-soft);
  border-radius: 10px;
  font-size: 13px;
}

.day-summary strong {
  color: var(--ink-primary);
  font-size: 16px;
  font-variant-numeric: tabular-nums;
}

.schedule-filters {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.view-only-note {
  color: #8e4a25;
  font-size: 13px;
}

.schedule-groups {
  display: grid;
  gap: 14px;
}

.schedule-group {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 10px;
}

.schedule-group h3 {
  display: flex;
  justify-content: space-between;
  margin: 0;
  padding: 10px 14px;
  color: var(--ink-primary);
  background: var(--bg-subtle);
  font-size: 15px;
}

.schedule-group h3 small {
  color: var(--ink-secondary);
}

.schedule-patient {
  display: grid;
  width: 100%;
  grid-template-columns: 28px minmax(0, 1fr) auto 130px;
  gap: 10px;
  align-items: center;
  min-height: 72px;
  padding: 10px 14px;
  color: inherit;
  text-align: left;
  background: var(--bg-surface);
  border: 0;
  border-top: 1px solid var(--line);
  cursor: pointer;
  font: inherit;
}

.schedule-patient:hover {
  background: #f5f8fd;
}

.order-number {
  color: var(--ink-muted);
  font-weight: 700;
}

.schedule-patient-main {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 8px;
}

.schedule-patient-main strong {
  color: var(--ink-primary);
  font-size: 15px;
}

.schedule-patient-main small {
  width: 100%;
  color: var(--ink-secondary);
  font-size: 13px;
}

.schedule-row-action {
  display: flex;
  justify-content: flex-end;
  color: var(--ink-secondary);
  font-size: 13px;
}

.no-schedule {
  display: grid;
  place-items: center;
}

.no-schedule p {
  margin: -24px 0 20px;
  color: var(--accent);
  font-weight: 650;
}

.next-patient {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 20px;
  background: #eef6f4;
  border-bottom: 1px solid #cfe0dc;
}

.next-copy {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 12px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.next-copy strong {
  color: var(--ink-primary);
  font-size: 16px;
}

.next-label {
  padding: 3px 8px;
  color: #fff;
  background: var(--accent);
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}

.patient-cell,
.time-cell {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.patient-subline {
  display: flex;
  align-items: center;
  gap: 8px;
}

.record-link {
  padding: 0;
  color: #1f66d0;
  background: transparent;
  border: 0;
  cursor: pointer;
  font: inherit;
  font-size: 12px;
  font-weight: 650;
}

.record-link:hover,
.record-link:focus-visible {
  text-decoration: underline;
  outline: none;
}

.patient-line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 8px;
}

.patient-line strong {
  color: var(--ink-primary);
  font-size: 15px;
}

.patient-line > span:not(.risk-mark),
.patient-cell small,
.time-cell span,
.secondary-strong + small {
  color: var(--ink-secondary);
  font-size: 13px;
}

.patient-cell small,
.secondary-strong + small {
  display: block;
  font-variant-numeric: tabular-nums;
}

.risk-mark {
  padding: 3px 7px;
  color: #a52e25;
  background: #fbece9;
  border: 1px solid #e9bdb6;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 650;
}

.time-cell strong,
.secondary-strong {
  color: var(--ink-primary);
  font-weight: 650;
}

.status-pill {
  display: inline-flex;
  padding: 4px 9px;
  border-radius: 999px;
  font-size: 13px;
  font-weight: 650;
}

.tone-pending {
  color: #8e4a25;
  background: #eef4fb;
}

.tone-active {
  color: var(--accent);
  background: var(--bg-accent-soft);
}

.tone-done {
  color: #12633f;
  background: #e6f2eb;
}

.muted {
  color: var(--ink-secondary);
  font-size: 13px;
}

.next-row-label {
  display: inline-flex;
  align-items: center;
  min-height: 36px;
  padding: 0 10px;
  color: var(--accent);
  background: var(--bg-accent-soft);
  border-radius: 999px;
  font-size: 13px;
  font-weight: 700;
}

:deep(.next-patient-row > td.el-table__cell) {
  background: #fbfcf9;
}

@media (max-width: 680px) {
  .report-reminders {
    grid-template-columns: 1fr;
  }

  .week-strip {
    overflow-x: auto;
    grid-template-columns: repeat(7, minmax(116px, 1fr));
  }

  .schedule-patient {
    grid-template-columns: 24px minmax(0, 1fr) auto;
  }

  .schedule-row-action {
    grid-column: 2 / -1;
    justify-content: flex-start;
  }

  .next-patient {
    align-items: stretch;
    flex-direction: column;
    padding: 14px 16px;
  }

  .next-patient :deep(.el-button) {
    width: 100%;
  }
}
</style>
