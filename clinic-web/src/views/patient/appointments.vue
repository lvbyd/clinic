<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import PatientPageIntro from '../../components/PatientPageIntro.vue'
import { patientApi } from '../../api/patient'
import { experienceApi } from '../../api/experience'
import { usePatientStore } from '../../store/patient'
import { usePatientNotificationStore } from '../../store/patientNotifications'
import { formatTimeSlot, formatVisitTime } from '../../utils/schedule'

const router = useRouter()
const patientStore = usePatientStore()
const notificationStore = usePatientNotificationStore()
const tableRef = ref()
const queueOpen = ref(false)
const queueRegistration = ref(null)
const queueInfo = ref(null)
const evaluationOpen = ref(false)
const evaluation = reactive({ registrationId: null, score: 5, tags: [], content: '' })
const followUps = ref([])
const rescheduleOpen = ref(false)
const rescheduleRow = ref(null)
const rescheduleDate = ref('')
const rescheduleSchedules = ref([])
const rescheduleLoading = ref(false)
const rescheduleSubmitting = ref(false)
const selectedScheduleId = ref(null)
const nowMs = ref(Date.now())
let queueTimer
let countdownTimer
let refreshingTimedOut = false

const STATUS = {
  1: { text: '待接诊', type: 'warning' },
  2: { text: '接诊中', type: 'primary' },
  3: { text: '接诊中', type: 'primary' },
  4: { text: '已完成', type: 'info' },
  5: { text: '已退号', type: 'danger' },
  6: { text: '已退费', type: 'danger' }
  ,8: { text: '接诊中', type: 'primary' },
  7: { text: '已过期', type: 'info' },
  9: { text: '超时已取消', type: 'danger' }
}

const rescheduleDoctors = computed(() => [...rescheduleSchedules.value].sort((left, right) =>
  Number(right.doctorId === rescheduleRow.value?.doctorId) - Number(left.doctorId === rescheduleRow.value?.doctorId)))

function fetchData(params) {
  return patientApi.registrations({
    page: params.page,
    size: params.size,
    visitStatus: params.visitStatus
  })
}

async function cancel(row) {
  const result = await ElMessageBox.prompt('请填写退号原因', `退号：${row.regNo}`, {
    inputValue: '行程有变，暂不就诊',
    confirmButtonText: '确认退号',
    cancelButtonText: '取消'
  }).catch(() => null)
  if (!result) {
    return
  }
  await patientApi.cancel(row.regId, result.value)
  ElMessage.success('退号成功，号源已释放')
  await Promise.all([tableRef.value.load(), patientStore.loadSummary({ force: true }), notificationStore.refresh()])
}

function goPrescriptions() {
  router.push('/patient/prescriptions')
}

function rebook(row) {
  router.push({
    path: '/patient/booking',
    query: {
      deptName: row.deptName || undefined,
      doctorName: row.doctorName || undefined
    }
  })
}

function dateKey(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function disablePastOrToday(value) {
  return dateKey(value) <= dateKey(new Date())
}

function displayStatus(row) {
  if (row.visitStatus === 9) return '超时已取消'
  if (row.paymentPending) return '待缴费'
  if (row.visitStatus === 1 && row.checkedIn) return '已签到'
  if (row.visitStatus === 1) return '待就诊'
  if (row.visitStatus === 4) return '已完成'
  if (row.visitStatus === 5) return '已退号'
  if (row.visitStatus === 7) return '已过期'
  return STATUS[row.visitStatus]?.text || '状态待确认'
}

function canCheckin(row) {
  return row.visitStatus === 1 && Boolean(row.validUntil)
    && (row.checkedIn || String(row.workDate || '') <= dateKey(new Date()))
}

function statusTone(row) {
  if (row.visitStatus === 9) return 'danger'
  if (row.paymentPending) return 'warning'
  if (row.visitStatus === 1 && row.checkedIn) return 'active'
  if (row.visitStatus === 1) return 'warning'
  if ([2, 3, 8].includes(row.visitStatus)) return 'active'
  if (row.visitStatus === 4) return 'done'
  if ([5, 6].includes(row.visitStatus)) return 'danger'
  return 'neutral'
}

function sourceLabel(row) {
  if (row.source === 7) return '医生复诊安排'
  return row.source === 2 ? '线上挂号' : '现场挂号'
}

function hasActionButtons(row) {
  return Boolean(
    row.paymentPending
    || canCheckin(row)
    || row.canReschedule
    || (row.visitStatus === 1 && !row.checkedIn)
    || [2, 4, 6].includes(row.visitStatus)
    || [4, 6].includes(row.visitStatus)
    || row.visitStatus === 4
    || [7, 9].includes(row.visitStatus)
  )
}

function formatSlotLabel(timeSlot) {
  return formatTimeSlot(timeSlot) || '时段待确认'
}

function validityText(row) {
  if (row.visitStatus === 9) return '缴费超时已取消'
  if (row.paymentPending || !row.validUntil) return '缴费后生效'
  const date = String(row.validUntil).slice(0, 10)
  return `有效期至 ${Number(date.slice(5, 7))} 月 ${Number(date.slice(8, 10))} 日`
}

function deadlineTime(row) {
  const value = String(row.paymentDeadline || '')
  return value ? value.slice(11, 16) : '—'
}

function paymentCountdown(row) {
  if (!row.paymentPending || !row.paymentDeadline) return ''
  const deadline = new Date(String(row.paymentDeadline).replace(' ', 'T')).getTime()
  const remaining = Math.max(0, Math.ceil((deadline - nowMs.value) / 1000))
  if (remaining <= 0) return '00:00'
  return `${String(Math.floor(remaining / 60)).padStart(2, '0')}:${String(remaining % 60).padStart(2, '0')}`
}

async function loadRescheduleSchedules() {
  if (!rescheduleRow.value?.deptId || !rescheduleDate.value) return
  rescheduleLoading.value = true
  selectedScheduleId.value = null
  try {
    rescheduleSchedules.value = (await patientApi.schedules({
      deptId: rescheduleRow.value.deptId,
      date: rescheduleDate.value
    })) || []
    const originalDoctor = rescheduleDoctors.value.find(doctor => doctor.doctorId === rescheduleRow.value.doctorId)
    const doctor = originalDoctor?.slots?.some(slot => slot.status === 1 && slot.remainNum > 0)
      ? originalDoctor
      : rescheduleDoctors.value.find(item => item.slots?.some(slot => slot.status === 1 && slot.remainNum > 0))
    selectedScheduleId.value = doctor?.slots?.find(slot => slot.status === 1 && slot.remainNum > 0)?.id || null
  } catch {
    rescheduleSchedules.value = []
  } finally {
    rescheduleLoading.value = false
  }
}

function openReschedule(row) {
  rescheduleRow.value = row
  const tomorrow = new Date()
  tomorrow.setDate(tomorrow.getDate() + 1)
  rescheduleDate.value = dateKey(tomorrow)
  rescheduleOpen.value = true
  loadRescheduleSchedules()
}

async function confirmReschedule() {
  if (!selectedScheduleId.value) {
    ElMessage.warning('请选择一个未来号源时段')
    return
  }
  rescheduleSubmitting.value = true
  try {
    const updated = await patientApi.reschedule(rescheduleRow.value.regId, selectedScheduleId.value)
    ElMessage.success(`改期成功，新的有效期至 ${validityText(updated).replace('有效期至 ', '')}`)
    rescheduleOpen.value = false
    tableRef.value?.load()
    await loadFollowUps()
  } finally {
    rescheduleSubmitting.value = false
  }
}

watch(rescheduleDate, () => {
  if (rescheduleOpen.value) loadRescheduleSchedules()
})

async function openQueue(row) {
  queueRegistration.value = row
  queueInfo.value = await experienceApi.queue(row.regId)
  queueOpen.value = true
  window.clearInterval(queueTimer)
  queueTimer = window.setInterval(async () => {
    if (!queueOpen.value) return
    try {
      queueInfo.value = await experienceApi.queue(row.regId)
    } catch {
      // 30 秒静默重试，不打断候诊页面
    }
  }, 30000)
}

async function checkin() {
  try {
    queueInfo.value = await experienceApi.checkin(queueRegistration.value.regId)
    ElMessage.success('到院签到成功，请留意叫号')
  } catch (error) {
    if (String(error?.message || '').includes('缴纳挂号费')) {
      const goPay = await ElMessageBox.confirm(
        '需要先缴清挂号费才能签到，是否前往待缴费页面？',
        '挂号费尚未缴纳',
        { confirmButtonText: '去缴费', cancelButtonText: '稍后处理', type: 'warning' }
      ).then(() => true).catch(() => false)
      if (goPay) {
        queueOpen.value = false
        router.push('/patient/prescriptions')
      }
    }
  }
}

function openEvaluation(row) {
  Object.assign(evaluation, { registrationId: row.regId, score: 5, tags: [], content: '' })
  evaluationOpen.value = true
}

async function submitEvaluation() {
  await experienceApi.evaluate(evaluation)
  evaluationOpen.value = false
  ElMessage.success('感谢您的评价，提交后将不再修改')
  await Promise.all([tableRef.value.load(), patientStore.loadSummary({ force: true }), notificationStore.refresh()])
}

async function loadFollowUps() {
  try {
    const result = await patientApi.registrations({ page: 1, size: 50 })
    followUps.value = (result.records || []).filter(row => row.source === 7 && row.visitStatus === 1)
  } catch {
    followUps.value = []
  }
}

onMounted(() => {
  loadFollowUps()
  countdownTimer = window.setInterval(async () => {
    nowMs.value = Date.now()
    if (!refreshingTimedOut && tableRef.value?.query) {
      // 倒计时归零后重新读取，让后端状态切换到“超时已取消”。
      const deadlinePassed = document.querySelector('.payment-countdown.zero')
      if (deadlinePassed) {
        refreshingTimedOut = true
        await Promise.all([tableRef.value.load(), patientStore.loadSummary({ force: true }), notificationStore.refresh()]).finally(() => { refreshingTimedOut = false })
      }
    }
  }, 1000)
})
onBeforeUnmount(() => {
  window.clearInterval(queueTimer)
  window.clearInterval(countdownTimer)
})
</script>

<template>
  <div class="patient-appointments">
    <PatientPageIntro
      title="我的挂号"
      description="挂号后须在 30 分钟内缴费，缴费成功才激活 7 天有效期；超时未缴号源自动释放。有效期内从号源当天起可签到，爽约后可重新选择时间。"
    >
      <el-button @click="router.push('/patient/prescriptions')">查看缴费取药</el-button>
    </PatientPageIntro>

    <section v-if="followUps.length" class="follow-up-notices" aria-label="医生复诊安排">
      <div class="follow-up-heading">
        <strong>医生复诊安排</strong>
        <span>{{ followUps.length }} 条待就诊</span>
      </div>
      <article v-for="row in followUps" :key="row.regId">
        <div>
          <el-tag :type="row.paymentPending ? 'warning' : 'success'" effect="light">
            {{ row.paymentPending ? '复诊待缴费' : '医生复诊安排' }}
          </el-tag>
          <strong>{{ formatVisitTime(row.workDate, row.timeSlot) }}</strong>
        </div>
        <p>{{ row.deptName }} · {{ row.doctorName }} · 挂号 {{ row.regNo }}</p>
        <p v-if="row.followUpReason" class="follow-up-reason"><b>复诊原因：</b>{{ row.followUpReason }}</p>
      </article>
    </section>

    <TablePage
      ref="tableRef"
      title="挂号记录"
      :fetch="fetchData"
      :show-keyword="false"
      :show-status="false"
      empty-title="还没有挂号记录"
      empty-description="选择方便的时段完成预约后，挂号记录会显示在这里。"
    >
    <template #toolbar>
      <el-button type="primary" @click="router.push('/patient/booking')">在线挂号</el-button>
    </template>

    <template #search="{ query }">
      <el-form-item>
        <el-select v-model="query.visitStatus" placeholder="全部状态" clearable style="width: 140px">
          <el-option label="待接诊" :value="1" />
          <el-option label="接诊中" :value="2" />
          <el-option label="已完成" :value="4" />
          <el-option label="已退号" :value="5" />
          <el-option label="已退费" :value="6" />
          <el-option label="已过期" :value="7" />
          <el-option label="超时已取消" :value="9" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <div v-loading="loading" class="appointment-list">
        <article
          v-for="row in rows"
          :key="row.regId"
          class="appointment-card"
          :class="{ 'is-expired': [7, 9].includes(row.visitStatus) }"
        >
          <header class="card-head">
            <div class="card-title-group">
              <h3>{{ row.deptName || '门诊科室' }} · {{ row.doctorName || '接诊医生' }}</h3>
              <span class="source-pill" :class="{ 'is-follow': row.source === 7 }">
                {{ sourceLabel(row) }}
              </span>
            </div>
            <div class="card-status-group">
              <span v-if="row.noShow" class="no-show-pill">爽约 · 有效期内</span>
              <span class="status-pill" :class="`tone-${statusTone(row)}`">
                {{ displayStatus(row) }}
              </span>
            </div>
          </header>

          <div class="card-info-grid">
            <div class="info-cell">
              <small>就诊时间</small>
              <strong class="tabular-nums">{{ formatVisitTime(row.workDate, row.timeSlot) }}</strong>
            </div>
            <div
              class="info-cell"
              :class="{ expired: [7, 9].includes(row.visitStatus), deadline: row.paymentPending }"
            >
              <small>缴费时限 / 有效期</small>
              <strong>{{ validityText(row) }}</strong>
              <template v-if="row.paymentPending">
                <b class="payment-countdown" :class="{ zero: paymentCountdown(row) === '00:00' }">
                  剩余 {{ paymentCountdown(row) }}
                </b>
                <span class="cell-note">请于 {{ deadlineTime(row) }} 前缴费，超时自动释放</span>
              </template>
              <span v-else-if="row.visitStatus === 9" class="cell-note">30 分钟内未缴费，号源已释放</span>
              <span v-else-if="row.remainingDays === 0 && row.visitStatus !== 7" class="cell-note">今天到期</span>
              <span v-else-if="row.remainingDays != null && row.visitStatus !== 7" class="cell-note">
                还剩 {{ row.remainingDays }} 天
              </span>
            </div>
            <div class="info-cell fee-cell">
              <small>挂号费</small>
              <strong class="fee-value tabular-nums">¥{{ Number(row.regFee || 0).toFixed(2) }}</strong>
            </div>
          </div>

          <p v-if="row.followUpReason" class="card-note">
            <b>复诊原因：</b>{{ row.followUpReason }}
          </p>

          <footer class="card-foot">
            <div class="card-meta">
              <span class="reg-no" :title="`挂号单号：${row.regNo}`">单号：{{ row.regNo }}</span>
              <span v-if="row.regTime" class="reg-time tabular-nums">{{ row.regTime }}</span>
            </div>

            <div class="card-actions">
              <el-button v-if="row.paymentPending" type="primary" @click="goPrescriptions">
                去缴费
              </el-button>
              <el-button v-else-if="canCheckin(row)" type="primary" @click="openQueue(row)">
                {{ row.checkedIn ? '候诊' : '签到 / 候诊' }}
              </el-button>
              <span v-else-if="row.visitStatus === 1" class="muted-hint">号源当日起可签到</span>
              <el-button
                v-if="[7, 9].includes(row.visitStatus)"
                type="primary"
                @click="rebook(row)"
              >
                重新挂号
              </el-button>

              <el-button v-if="row.canReschedule" type="primary" plain @click="openReschedule(row)">
                重新选择时间
              </el-button>
              <el-button
                v-if="[2, 4, 6].includes(row.visitStatus)"
                type="primary"
                plain
                @click="goPrescriptions"
              >
                查看处方
              </el-button>
              <el-button
                v-if="[4, 6].includes(row.visitStatus)"
                type="primary"
                plain
                @click="rebook(row)"
              >
                再次挂号
              </el-button>
              <el-button v-if="row.visitStatus === 4" type="primary" plain @click="openEvaluation(row)">
                评价
              </el-button>
              <el-button
                v-if="row.visitStatus === 1 && !row.checkedIn"
                type="danger"
                plain
                @click="cancel(row)"
              >
                退号
              </el-button>
              <span v-if="!hasActionButtons(row) && row.visitStatus !== 1" class="muted-hint">—</span>
            </div>
          </footer>
        </article>
      </div>
    </template>
    </TablePage>

    <el-dialog v-model="queueOpen" title="我的候诊" width="min(620px, 94vw)">
      <div v-if="queueInfo" class="queue-card" :class="{ near: queueInfo.near }">
        <small>当前叫号</small><strong>{{ queueInfo.currentNo || '—' }}</strong>
        <h2 v-if="queueInfo.checkedIn">{{ queueInfo.queueNo }} 号</h2>
        <p>{{ queueInfo.message }}</p>
        <template v-if="queueInfo.checkedIn">
          <div class="queue-stats"><span><b>{{ queueInfo.ahead }}</b> 前面还有</span><span><b>约 {{ queueInfo.estimatedMinutes }}</b> 分钟（预计）</span></div>
          <el-progress :percentage="queueInfo.ahead === 0 ? 100 : Math.max(8, 100 - queueInfo.ahead * 20)" :stroke-width="10" />
        </template>
        <el-button v-if="!queueInfo.checkedIn" type="primary" size="large" @click="checkin">到院签到</el-button>
        <el-button v-else-if="queueInfo.callStatus === 2" type="primary" @click="checkin">重新签到</el-button>
      </div>
      <p class="poll-tip">候诊信息每 30 秒自动更新；网络异常时会静默重试。</p>
    </el-dialog>

    <el-dialog v-model="rescheduleOpen" title="重新选择就诊时间" width="min(760px, 96vw)">
      <div v-if="rescheduleRow" class="reschedule-context">
        <div>
          <strong>当前就诊人</strong>
          <span>原挂号 {{ rescheduleRow.regNo }}</span>
        </div>
        <p>
          原号源 {{ formatVisitTime(rescheduleRow.workDate, rescheduleRow.timeSlot) }} ·
          {{ rescheduleRow.deptName }} · {{ rescheduleRow.doctorName }}。
          可更换同科室其他医生；改期后按新号源日期重新计算 7 天有效期。
        </p>
        <small>最多可改期 2 次，本次为第 {{ Number(rescheduleRow.rescheduleCount || 0) + 1 }} 次。</small>
      </div>

      <el-form label-position="top">
        <el-form-item label="新的就诊日期" required>
          <el-date-picker
            v-model="rescheduleDate"
            type="date"
            value-format="YYYY-MM-DD"
            :disabled-date="disablePastOrToday"
            :clearable="false"
            style="width: 190px"
          />
        </el-form-item>
      </el-form>

      <div v-loading="rescheduleLoading" class="reschedule-slots">
        <div v-for="doctor in rescheduleDoctors" :key="doctor.doctorId" class="reschedule-doctor">
          <div class="reschedule-doctor-name">
            <strong>{{ doctor.doctorName }}</strong>
            <el-tag v-if="doctor.doctorId === rescheduleRow?.doctorId" size="small" type="success">原医生</el-tag>
            <span>{{ doctor.title || '医师' }}</span>
          </div>
          <div class="reschedule-slot-list">
            <button
              v-for="slot in doctor.slots"
              :key="slot.id"
              type="button"
              :disabled="slot.status !== 1 || Number(slot.remainNum) <= 0"
              :class="{ selected: selectedScheduleId === slot.id }"
              @click="selectedScheduleId = slot.id"
            >
              <strong>{{ formatSlotLabel(slot.timeSlot) }}</strong>
              <span>余 {{ slot.remainNum }} 号</span>
            </button>
          </div>
        </div>
        <el-empty
          v-if="!rescheduleLoading && !rescheduleDoctors.length"
          :image-size="60"
          description="该日期同科室暂无可选号源，请更换日期"
        />
      </div>
      <template #footer>
        <el-button @click="rescheduleOpen = false">取消</el-button>
        <el-button type="primary" :loading="rescheduleSubmitting" :disabled="!selectedScheduleId"
          @click="confirmReschedule">确认改期</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="evaluationOpen" title="评价本次就诊" width="min(560px,94vw)">
      <el-form label-position="top">
        <el-form-item label="总体满意度"><el-rate v-model="evaluation.score" /></el-form-item>
        <el-form-item label="您的感受">
          <el-checkbox-group v-model="evaluation.tags">
            <el-checkbox-button v-for="tag in ['态度好','讲解清楚','等待久','排队快','环境舒适']" :key="tag" :value="tag">{{ tag }}</el-checkbox-button>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item label="补充评价"><el-input v-model="evaluation.content" type="textarea" :rows="4" maxlength="500" show-word-limit /></el-form-item>
      </el-form>
      <template #footer><el-button @click="evaluationOpen=false">取消</el-button><el-button type="primary" @click="submitEvaluation">匿名提交</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.appointment-list {
  display: grid;
  grid-template-columns: 1fr;
  gap: 14px;
  padding: 16px 20px;
}

.appointment-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
  padding: 16px 18px;
  background: #fff;
  border: 1px solid var(--line, #dce5f0);
  border-radius: 14px;
  box-shadow: 0 3px 14px rgba(35, 73, 126, 0.05);
  transition: border-color 0.16s ease, box-shadow 0.16s ease, transform 0.16s ease;
}

.appointment-card:hover {
  border-color: #9ec0ef;
  box-shadow: 0 8px 22px rgba(27, 91, 186, 0.09);
  transform: translateY(-1px);
}

.appointment-card.is-expired {
  background: #f7f9fc;
  border-color: #e4ebf3;
}

.appointment-card.is-expired .card-head h3,
.appointment-card.is-expired .info-cell strong {
  color: #6f7c8e;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.card-title-group {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  flex-wrap: wrap;
}

.card-title-group h3 {
  margin: 0;
  color: var(--ink-primary, #1f2d3d);
  font-size: 16px;
  font-weight: 700;
  line-height: 1.35;
}

.source-pill {
  display: inline-flex;
  align-items: center;
  padding: 2px 9px;
  color: #4e637a;
  background: #eef3f9;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}

.source-pill.is-follow {
  color: var(--success, #16794f);
  background: var(--success-soft, #e8f5ee);
}

.card-status-group {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.no-show-pill {
  display: inline-flex;
  align-items: center;
  padding: 3px 9px;
  color: var(--warning, #b46914);
  background: var(--warning-soft, #fff4e5);
  border-radius: 999px;
  font-size: 12px;
  font-weight: 650;
  white-space: nowrap;
}

.status-pill {
  display: inline-flex;
  align-items: center;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
}

.tone-done {
  color: #1d5c9c;
  background: #e8f2ff;
}

.tone-warning {
  color: #a35a19;
  background: #fff4e5;
}

.tone-active {
  color: #165f73;
  background: #dff4f8;
}

.tone-danger {
  color: var(--danger, #b9382c);
  background: var(--danger-soft, #fdecea);
}

.tone-neutral {
  color: #586679;
  background: #eef2f7;
}

.card-info-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 1.45fr) minmax(110px, 0.7fr);
  gap: 12px 18px;
  padding: 12px 14px;
  background: var(--bg-subtle, #f6f9fd);
  border-radius: 10px;
}

.info-cell {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.info-cell small {
  color: var(--ink-muted, #8a99ad);
  font-size: 12px;
}

.info-cell strong {
  color: var(--ink-primary, #1f2d3d);
  font-size: 14px;
  line-height: 1.4;
}

.info-cell.expired strong {
  color: #7c8999;
}

.info-cell.deadline strong {
  color: #a35a19;
}

.cell-note {
  color: #5b6b7f;
  font-size: 12px;
  line-height: 1.45;
}

.fee-cell {
  align-items: flex-end;
  text-align: right;
}

.fee-value {
  color: var(--accent-hover, #0b5cad) !important;
  font-size: 17px !important;
  font-weight: 750;
  white-space: nowrap;
}

.card-note {
  margin: 0;
  padding: 8px 12px;
  color: #7d4c24;
  background: #fff8ee;
  border-radius: 8px;
  font-size: 13px;
  line-height: 1.5;
}

.card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px 16px;
  padding-top: 12px;
  border-top: 1px solid #edf2f8;
}

.card-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  color: var(--ink-muted, #8a99ad);
  font-size: 12px;
}

.reg-no {
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.reg-time {
  white-space: nowrap;
}

.card-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}

.card-actions :deep(.el-button) {
  margin-left: 0;
  min-height: 40px;
}

.muted-hint {
  color: #909399;
  font-size: 13px;
  white-space: nowrap;
}

.payment-countdown { color: #c2412d; font-size: 14px; font-variant-numeric: tabular-nums; }
.payment-countdown.zero { color: #a52e25; }
.reschedule-context { margin-bottom: 16px; padding: 14px 16px; color: #36536f; background: #f0f6fd; border: 1px solid #cfe0f4; border-radius: 12px; }
.reschedule-context > div { display: flex; align-items: baseline; justify-content: space-between; gap: 10px; }
.reschedule-context p { margin: 8px 0 5px; line-height: 1.65; }
.reschedule-context small { color: #667c93; }
.reschedule-slots { display: grid; min-height: 120px; gap: 12px; }
.reschedule-doctor { padding: 12px; background: #f8fafc; border: 1px solid #dfe7f1; border-radius: 11px; }
.reschedule-doctor-name { display: flex; align-items: center; gap: 8px; margin-bottom: 10px; }
.reschedule-doctor-name span { color: #718096; font-size: 12px; }
.reschedule-slot-list { display: flex; flex-wrap: wrap; gap: 8px; }
.reschedule-slot-list button { display: flex; min-width: 132px; flex-direction: column; align-items: flex-start; gap: 3px; padding: 10px 12px; color: #244f80; text-align: left; background: #fff; border: 1px solid #c8d8ea; border-radius: 9px; cursor: pointer; font: inherit; }
.reschedule-slot-list button span { color: #6a7f94; font-size: 12px; }
.reschedule-slot-list button.selected { color: #175fbd; background: #eaf3ff; border-color: #2676d8; box-shadow: 0 0 0 1px #2676d8 inset; }
.reschedule-slot-list button:disabled { color: #98a2ae; background: #f0f2f5; cursor: not-allowed; }
.follow-reason { display: block; margin-top: 4px; color: #8e4a25; line-height: 1.35; white-space: normal; }
.follow-up-notices { display: grid; gap: 10px; margin-bottom: 14px; padding: 15px; background: #eef8f5; border: 1px solid #b9ddd4; border-radius: 14px; }
.follow-up-heading, .follow-up-notices article > div { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.follow-up-heading span { color: #55736d; font-size: 13px; }
.follow-up-notices article { padding: 12px; background: #fff; border: 1px solid #d4e8e3; border-radius: 10px; }
.follow-up-notices article p { margin: 7px 0 0; color: #56706b; font-size: 13px; }
.follow-up-notices article b { color: #275b51; }
.queue-card { position:relative; padding:26px; text-align:center; background:#f2f9f7; border-radius:16px; overflow:hidden; }
.queue-card.near { background:#fff4df; }
.queue-card>small { display:block; color:#64807b; }
.queue-card>strong { display:block; color:var(--patient-teal); font-size:64px; line-height:1.1; }
.queue-card h2 { margin:5px 0; }
.queue-card p { color:#526b67; }
.queue-stats { display:flex; justify-content:center; gap:32px; margin:20px 0; }
.queue-stats span { display:flex; flex-direction:column; color:#64807b; }
.queue-stats b { color:#173d38; font-size:22px; }
.poll-tip { color:#82928f; text-align:center; font-size:12px; }
@media(max-width:767px){
  .appointment-list { padding: 12px 14px; gap: 12px; }
  .appointment-card { padding: 14px; }
  .card-info-grid { grid-template-columns: 1fr; gap: 10px; }
  .fee-cell { align-items: flex-start; text-align: left; }
  .card-foot { flex-direction: column; align-items: stretch; gap: 10px; }
  .card-meta { flex-wrap: wrap; gap: 4px 10px; }
  .reg-no { max-width: 100%; }
  .card-actions { width: 100%; margin-left: 0; justify-content: flex-end; }
  .card-actions :deep(.el-button) { min-height: 44px; }
  .queue-card>strong{font-size:52px}
  .queue-stats{gap:18px}
}
</style>
