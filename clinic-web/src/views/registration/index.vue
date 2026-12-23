<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { registrationApi } from '../../api/registration'
import { useUserStore } from '../../store/user'
import { disablePastDate, formatVisitTime, groupSlots, isSlotCurrent, isSlotExpired } from '../../utils/schedule'

const route = useRoute()
const date = ref(typeof route.query.date === 'string' && route.query.date ? route.query.date : today())
const checkinPendingMode = route.query.checkinPending === '1'
const cancelPendingMode = route.query.cancelPending === '1'
const routeVisitStatus = Number(route.query.visitStatus) || undefined
const store = useUserStore()
const canRegister = computed(() => store.hasPerm('reg:add'))
const departments = ref([])
const loadingDepartments = ref(true)
const deptId = ref(null)
const doctors = ref([])
const loadingDoctors = ref(true)

const keyword = ref('')
const patients = ref([])
const patient = ref(null)
const searching = ref(false)

const picked = ref(null)
const submitting = ref(false)

const summary = ref(null)
const loadingSummary = ref(true)
const registrations = ref([])
const loadingList = ref(true)
let doctorRequestSeq = 0
let listRequestSeq = 0
let summaryRequestSeq = 0
const VISIT_STATUS = {
  1: { text: '待接诊', type: 'warning' },
  2: { text: '接诊中', type: 'primary' },
  3: { text: '接诊中', type: 'primary' },
  8: { text: '接诊中', type: 'primary' },
  4: { text: '已完成', type: 'info' },
  5: { text: '已退号', type: 'danger' },
  6: { text: '已退费', type: 'danger' },
  7: { text: '已过期', type: 'info' },
  9: { text: '超时取消', type: 'danger' }
}

function statusMeta(row) {
  if (row.visitStatus === 1 && Number(row.regFee) > 0 && !row.validUntil && row.paymentDeadline) {
    return { text: '待缴费', type: 'warning' }
  }
  if (row.visitStatus === 1 && row.validUntil) {
    if (row.workDate && row.workDate > today()) return { text: '已预约', type: 'info' }
    if (!row.checkinTime) return { text: '待签到', type: 'warning' }
    return { text: '待接诊', type: 'primary' }
  }
  return VISIT_STATUS[row.visitStatus] || { text: '未知状态', type: 'info' }
}

const listTitle = computed(() => {
  if (checkinPendingMode) return '有效期内待签到名单'
  if (cancelPendingMode) return `今日退号待退费 · ${date.value}`
  return `号源日挂号记录 · ${date.value}`
})
const listDescription = computed(() => {
  if (checkinPendingMode) return '号源日期已到、仍在 7 天有效期内且尚未签到的挂号；未来未到号源不计入。'
  if (cancelPendingMode) return '今日已退号且挂号费已缴、尚待退款处理的挂号。'
  return ''
})

const patientDialog = ref(false)
const patientFormRef = ref()
const patientForm = reactive({
  name: '',
  gender: 1,
  birthday: '',
  idCard: '',
  phone: '',
  address: '',
  allergyHistory: ''
})
const patientRules = {
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  phone: [{ pattern: /^1\d{10}$/, message: '就诊人联系电话格式不正确', trigger: 'blur' }]
}

const selectedDept = computed(() => departments.value.find((d) => d.id === deptId.value))
const canSubmit = computed(() => canRegister.value && !!patient.value && !!picked.value)
const currentStep = computed(() => {
  if (!patient.value) return 1
  if (!picked.value) return 2
  return 3
})
const missingItems = computed(() => {
  const items = []
  if (!patient.value) items.push('选择患者')
  if (!selectedDept.value) items.push('选择科室')
  if (!picked.value) items.push('选择医生号源')
  return items
})

function today() {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

async function loadDepartments() {
  try {
    departments.value = (await registrationApi.departments()) || []
    if (!deptId.value && departments.value.length) {
      deptId.value = departments.value[0].id
    }
  } finally {
    loadingDepartments.value = false
  }
}

async function loadDoctors() {
  if (!deptId.value || !date.value) {
    doctors.value = []
    loadingDoctors.value = false
    return
  }
  const requestSeq = ++doctorRequestSeq
  loadingDoctors.value = true
  try {
    const rows = (await registrationApi.schedules({ deptId: deptId.value, date: date.value })) || []
    if (requestSeq === doctorRequestSeq) doctors.value = rows
  } finally {
    if (requestSeq === doctorRequestSeq) loadingDoctors.value = false
  }
}

async function loadSummary() {
  const requestSeq = ++summaryRequestSeq
  loadingSummary.value = true
  try {
    const data = await registrationApi.summary({ date: date.value })
    if (requestSeq === summaryRequestSeq) summary.value = data
  } catch {
    if (requestSeq === summaryRequestSeq) summary.value = null
  } finally {
    if (requestSeq === summaryRequestSeq) loadingSummary.value = false
  }
}

async function loadRegistrations() {
  const requestSeq = ++listRequestSeq
  loadingList.value = true
  try {
    const data = await registrationApi.page({
      page: 1,
      size: 50,
      date: date.value,
      visitStatus: checkinPendingMode ? 1 : routeVisitStatus,
      checkinPending: checkinPendingMode || undefined,
      cancelPending: cancelPendingMode || undefined
    })
    if (requestSeq === listRequestSeq) registrations.value = data?.records || []
  } finally {
    if (requestSeq === listRequestSeq) loadingList.value = false
  }
}

function canCheckin(row) {
  return row.visitStatus === 1
    && Boolean(row.validUntil)
    && !row.checkinTime
    && Boolean(row.workDate)
    && row.workDate <= today()
}

async function checkinRegistration(row) {
  await registrationApi.checkin(row.id)
  ElMessage.success(`已为 ${row.patientName} 完成签到并进入候诊队列`)
  await Promise.all([loadRegistrations(), loadSummary()])
}

function handleDateChange(value) {
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)) {
    date.value = value
  }
  picked.value = null
}

async function searchPatients() {
  if (!keyword.value.trim()) {
    ElMessage.warning('请输入姓名、就诊人联系电话或身份证号')
    return
  }
  searching.value = true
  try {
    patients.value = (await registrationApi.searchPatients(keyword.value.trim())) || []
  } finally {
    searching.value = false
  }
}

function choosePatient(row) {
  patient.value = row
}

function chooseSlot(doctor, slot) {
  if (isSlotExpired(date.value, slot.timeSlot)) {
    ElMessage.warning('该时段已经开始，请选择其他时段')
    return
  }
  picked.value = { doctor, slot }
}

function isPicked(slot) {
  return picked.value?.slot?.id === slot.id
}

async function submitRegistration() {
  if (!canSubmit.value) {
    return
  }
  submitting.value = true
  try {
    const vo = await registrationApi.create({
      patientId: patient.value.id,
      scheduleId: picked.value.slot.id,
      source: 1
    })
    ElMessage.success(`挂号成功，挂号单号 ${vo.regNo}`)
    picked.value = null
    await Promise.all([loadDoctors(), loadRegistrations(), loadSummary()])
  } finally {
    submitting.value = false
  }
}

async function cancelRegistration(row) {
  const result = await ElMessageBox.prompt('请填写退号原因', `退号：${row.patientName} / ${row.regNo}`, {
    inputValue: '患者取消就诊',
    confirmButtonText: '确认退号',
    cancelButtonText: '取消'
  }).catch(() => null)
  if (!result) {
    return
  }
  await registrationApi.cancel(row.id, result.value)
  ElMessage.success('退号成功，号源已回补')
  await Promise.all([loadDoctors(), loadRegistrations(), loadSummary()])
}

function openPatientDialog() {
  Object.assign(patientForm, {
    name: '',
    gender: 1,
    birthday: '',
    idCard: '',
    phone: '',
    address: '',
    allergyHistory: ''
  })
  patientDialog.value = true
}

async function submitPatient() {
  const valid = await patientFormRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  const id = await registrationApi.createPatient({ ...patientForm, birthday: patientForm.birthday || null })
  ElMessage.success('建档成功，已选中该患者')
  patientDialog.value = false
  keyword.value = patientForm.name
  patients.value = (await registrationApi.searchPatients(patientForm.name)) || []
  patient.value = patients.value.find((p) => p.id === id) || patients.value[0] || null
}

watch([deptId, date], () => {
  picked.value = null
  if (canRegister.value) loadDoctors()
})

watch(date, () => {
  loadRegistrations()
  loadSummary()
})

onMounted(async () => {
  await Promise.all([
    canRegister.value ? loadDepartments().finally(loadDoctors) : Promise.resolve(),
    loadRegistrations(),
    loadSummary()
  ])
})
</script>

<template>
  <div class="registration-page">
    <div class="workbench" :class="{ overview: !canRegister }">
    <div v-if="canRegister" class="col col-left">
      <el-card shadow="never" class="panel" :class="{ 'is-current': currentStep === 1 }">
        <template #header>
          <div class="panel-header">
            <span><b>1</b> 选择患者</span>
            <el-button v-permission="'reg:add'" plain @click="openPatientDialog">快速建档</el-button>
          </div>
        </template>
        <el-input
          v-model="keyword"
          placeholder="姓名 / 就诊人联系电话 / 身份证号"
          clearable
          @keyup.enter="searchPatients"
        >
          <template #append>
            <el-button :loading="searching" @click="searchPatients">查询</el-button>
          </template>
        </el-input>

        <div v-if="patients.length" v-loading="searching" class="patient-list">
          <div
            v-for="p in patients"
            :key="p.id"
            class="patient-item"
            :class="{ active: patient?.id === p.id }"
            @click="choosePatient(p)"
          >
            <div class="line">
              <strong>{{ p.name }}</strong>
              <span class="muted">{{ p.gender === 1 ? '男' : '女' }}</span>
            </div>
            <div class="line muted">就诊人联系电话 {{ p.phone || '未填写' }} · {{ p.idCard || '无身份证' }}</div>
            <div v-if="p.allergyHistory" class="allergy">过敏：{{ p.allergyHistory }}</div>
          </div>
        </div>
        <el-empty v-else :description="searching ? '查询中' : '输入关键字检索患者'" :image-size="60" />
      </el-card>
    </div>

    <div class="col col-center">
      <el-card v-if="canRegister" shadow="never" class="panel" :class="{ 'is-current': currentStep === 2 }">
        <template #header>
          <div class="panel-header">
            <span><b>2</b> 选择科室号源</span>
            <el-date-picker
              v-model="date"
              type="date"
              value-format="YYYY-MM-DD"
              :disabled-date="disablePastDate"
              :clearable="false"
              @change="handleDateChange"
              style="width: 150px"
            />
          </div>
        </template>

        <div class="dept-row">
          <div
            v-for="d in departments"
            :key="d.id"
            class="dept-card"
            :class="{ active: d.id === deptId }"
            @click="deptId = d.id"
          >
            <div class="dept-name">{{ d.name }}</div>
            <div class="dept-loc">{{ d.location || '门诊' }}</div>
          </div>
          <el-skeleton v-if="loadingDepartments" :rows="1" animated />
          <el-empty v-else-if="!departments.length" description="暂无可挂号科室" :image-size="50" />
        </div>

        <el-skeleton v-if="loadingDoctors" :rows="4" animated />
        <div v-else class="doctor-area">
          <div v-for="doctor in doctors" :key="doctor.doctorId" class="doctor-card">
            <div class="doctor-head">
              <span class="doctor-name">{{ doctor.doctorName }}</span>
              <el-tag size="small" type="info">{{ doctor.title || '医师' }}</el-tag>
              <span class="muted">擅长：{{ doctor.specialty || '普通门诊' }}</span>
            </div>
            <div class="slot-groups">
              <div v-for="group in groupSlots(doctor.slots)" :key="group.key" class="slot-group">
                <div class="slot-group-label">{{ group.label }}</div>
                <div class="slots">
                  <el-button
                    v-for="s in group.slots"
                    :key="s.id"
                    size="small"
                    :type="isPicked(s) ? 'primary' : 'default'"
                    :plain="isPicked(s)"
                    :disabled="s.status !== 1 || s.remainNum === 0 || isSlotExpired(date, s.timeSlot)"
                    :class="{ 'slot-current': isSlotCurrent(date, s.timeSlot) }"
                    @click="chooseSlot(doctor, s)"
                  >
                    {{ formatVisitTime('', s.timeSlot) }} · ¥{{ Number(s.regFee || 0).toFixed(2) }}（余 {{ s.remainNum }}）
                  </el-button>
                </div>
              </div>
            </div>
          </div>
          <el-empty
            v-if="!doctors.length"
            :description="`${selectedDept?.name || ''} 该日暂无号源`"
            :image-size="70"
          />
        </div>
      </el-card>

      <div v-if="!canRegister" class="panel-header">
        <h1>挂号总览</h1>
        <el-date-picker v-model="date" type="date" value-format="YYYY-MM-DD" :clearable="false" />
      </div>
      <el-card shadow="never" class="panel list-panel">
        <template #header>
          <div class="panel-header">
            <span>{{ listTitle }}</span>
            <el-skeleton v-if="loadingSummary && !checkinPendingMode && !cancelPendingMode" :rows="1" animated />
            <el-button v-else-if="!summary && !checkinPendingMode && !cancelPendingMode" link @click="loadSummary">
              统计加载失败，点击重试
            </el-button>
            <div v-else-if="!checkinPendingMode && !cancelPendingMode" class="summary">
              <el-tag size="small">当日号源挂号（含退号/退费）{{ summary.total }}</el-tag>
              <el-tag size="small" type="warning">待接诊 {{ summary.waiting }}</el-tag>
              <el-tag size="small" type="info">已退号 {{ summary.cancelled }}</el-tag>
            </div>
          </div>
        </template>

        <el-alert
          v-if="listDescription"
          :title="listDescription"
          type="info"
          :closable="false"
          show-icon
          style="margin-bottom: 12px"
        />

        <el-skeleton v-if="loadingList" :rows="5" animated />
        <el-table v-else :data="registrations" size="small">
          <el-table-column label="患者" min-width="150">
            <template #default="{ row }">
              <strong class="secondary-strong">{{ row.patientName }}</strong>
              <small class="patient-reg-no">{{ row.regNo }}</small>
            </template>
          </el-table-column>
          <el-table-column label="科室 / 医生" min-width="150">
            <template #default="{ row }">
              <span>{{ row.deptName }}</span>
              <small>{{ row.doctorName }}</small>
            </template>
          </el-table-column>
          <el-table-column label="时段" min-width="175">
            <template #default="{ row }">{{ formatVisitTime(row.workDate, row.timeSlot) }}</template>
          </el-table-column>
          <el-table-column label="挂号费" width="90" align="right">
            <template #default="{ row }">¥{{ Number(row.regFee).toFixed(2) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="statusMeta(row).type" size="small">
                {{ statusMeta(row).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="canRegister" label="操作" width="150" fixed="right" align="right">
            <template #default="{ row }">
              <el-button
                v-if="canCheckin(row)"
                v-permission="'reg:add'"
                type="primary"
                plain
                @click="checkinRegistration(row)"
              >
                签到
              </el-button>
              <el-button
                v-if="row.visitStatus === 1 && !row.checkinTime"
                v-permission="'reg:cancel'"
                type="danger"
                plain
                @click="cancelRegistration(row)"
              >
                退号
              </el-button>
              <el-tag v-else-if="row.checkinTime" type="success" size="small">已签到</el-tag>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </div>

    <div v-if="canRegister" class="col col-right">
      <el-card shadow="never" class="panel confirm-panel" :class="{ ready: canSubmit, 'is-current': currentStep === 3 }">
        <template #header><span><b>3</b> 确认挂号</span></template>

        <div class="confirm-block">
          <div class="field">
            <span class="label">患者</span>
            <span v-if="patient" class="value">{{ patient.name }}（{{ patient.gender === 1 ? '男' : '女' }}）</span>
            <span v-else class="placeholder">未选择</span>
          </div>
          <div v-if="patient?.allergyHistory" class="allergy-box">过敏史：{{ patient.allergyHistory }}</div>

          <div class="field">
            <span class="label">科室</span>
            <span v-if="selectedDept" class="value">{{ selectedDept.name }}</span>
            <span v-else class="placeholder">未选择</span>
          </div>

          <div class="field">
            <span class="label">医生</span>
            <span v-if="picked" class="value">{{ picked.doctor.doctorName }}（{{ picked.doctor.title || '医师' }}）</span>
            <span v-else class="placeholder">未选择号源</span>
          </div>

          <div class="field">
            <span class="label">时段</span>
            <span v-if="picked" class="value">{{ formatVisitTime(date, picked.slot.timeSlot) }}</span>
            <span v-else class="placeholder">未选择号源</span>
          </div>

        </div>

        <ul v-if="!canSubmit" class="missing-list">
          <li v-for="item in missingItems" :key="item">还缺：{{ item }}</li>
        </ul>

        <div class="confirm-total" :class="{ active: canSubmit }">
          <span>挂号费</span>
          <strong>{{ picked ? `¥${Number(picked.slot.regFee).toFixed(2)}` : '待选择号源' }}</strong>
        </div>

        <el-button
          v-if="canRegister"
          type="primary"
          size="large"
          style="width: 100%"
          :loading="submitting"
          :disabled="!canSubmit"
          @click="submitRegistration"
        >
          确认挂号
        </el-button>
        <el-alert v-else type="info" :closable="false" show-icon title="当前角色仅可查看挂号与号源，不能新增或退号。" />
        <div v-if="canRegister" class="muted tip">正价挂号需在 30 分钟内缴费，缴费后才进入待接诊并激活 7 天有效期；超时自动释放号源，退号后号源立即回补。</div>
      </el-card>
    </div>
  </div>
  </div>

  <el-dialog v-model="patientDialog" title="快速建档" width="520px">
    <el-form ref="patientFormRef" :model="patientForm" :rules="patientRules" label-width="80px">
      <el-form-item label="姓名" prop="name">
        <el-input v-model="patientForm.name" />
      </el-form-item>
      <el-form-item label="性别">
        <el-radio-group v-model="patientForm.gender">
          <el-radio :value="1">男</el-radio>
          <el-radio :value="2">女</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="出生日期">
        <el-date-picker v-model="patientForm.birthday" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
      </el-form-item>
      <el-form-item label="身份证号">
        <el-input v-model="patientForm.idCard" maxlength="18" />
      </el-form-item>
      <el-form-item label="就诊人联系电话" prop="phone">
        <el-input v-model="patientForm.phone" maxlength="11" />
      </el-form-item>
      <el-form-item label="住址">
        <el-input v-model="patientForm.address" />
      </el-form-item>
      <el-form-item label="过敏史">
        <el-input v-model="patientForm.allergyHistory" placeholder="如 青霉素过敏" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="patientDialog = false">取消</el-button>
      <el-button type="primary" @click="submitPatient">保存并选中</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.workbench.overview { grid-template-columns: minmax(0, 1fr); }
.workbench {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}

.col-left {
  width: 280px;
  flex: none;
}

.col-center {
  flex: 1;
  min-width: 0;
}

.col-right {
  width: 300px;
  flex: none;
}

.panel {
  margin-bottom: 12px;
}

.list-panel {
  margin-bottom: 0;
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.summary {
  display: flex;
  gap: 6px;
}

.patient-list {
  margin-top: 10px;
  max-height: 420px;
  overflow: auto;
}

.patient-item {
  padding: 8px 10px;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  margin-bottom: 8px;
  cursor: pointer;
}

.patient-item.active {
  border-color: #409eff;
  background: #ecf5ff;
}

.line {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  line-height: 20px;
}

.allergy {
  margin-top: 4px;
  font-size: 12px;
  color: #f56c6c;
}

.muted {
  color: #909399;
  font-size: 12px;
}

.dept-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.dept-card {
  width: 110px;
  padding: 10px;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  cursor: pointer;
  text-align: center;
}

.dept-card.active {
  border-color: #409eff;
  background: #ecf5ff;
}

.dept-name {
  font-weight: 600;
}

.dept-loc {
  margin-top: 4px;
  font-size: 12px;
  color: #909399;
}

.doctor-area {
  margin-top: 12px;
  min-height: 160px;
}

.doctor-card {
  border: 1px solid #ebeef5;
  border-radius: 8px;
  padding: 10px 12px;
  margin-bottom: 10px;
}

.doctor-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.doctor-name {
  font-weight: 600;
}

.slots {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.slot-groups {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.slot-group-label {
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--ink-secondary);
}

.slots .el-button {
  margin-left: 0;
}

.slots .slot-current {
  border-color: #8eb8b1;
}

.confirm-block {
  margin-bottom: 16px;
}

.field {
  display: flex;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px dashed #ebeef5;
  font-size: 13px;
}

.label {
  color: #909399;
}

.value {
  font-weight: 500;
}

.placeholder {
  color: #c0c4cc;
}

.money {
  color: #f56c6c;
  font-weight: 600;
}

.allergy-box {
  margin: 8px 0;
  padding: 8px;
  border-radius: 6px;
  background: #fef0f0;
  color: #f56c6c;
  font-size: 12px;
}

.tip {
  margin-top: 10px;
  line-height: 18px;
}

.registration-page {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 12px;
  min-width: 0;
}

.workbench {
  width: 100%;
  min-width: 0;
}

.col-center,
.list-panel,
.list-panel :deep(.el-card__body) {
  min-width: 0;
}

.list-panel {
  overflow: hidden;
}

.step-list {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  padding: 10px 14px;
  background: var(--bg-surface);
  border: 1px solid var(--line-hairline);
  border-radius: 12px;
  list-style: none;
}

.step-list li {
  display: flex;
  flex: 1;
  align-items: center;
  gap: 8px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.step-list li + li::before {
  width: 24px;
  height: 1px;
  margin-right: 4px;
  background: var(--line-strong);
  content: "";
}

.step-list li > span {
  display: inline-grid;
  width: 26px;
  height: 26px;
  border: 1px solid var(--line-strong);
  border-radius: 50%;
  font-size: 12px;
  font-weight: 700;
  place-items: center;
}

.step-list li.active {
  color: var(--ink-primary);
  font-weight: 700;
}

.step-list li.active > span {
  color: #fff;
  background: var(--accent);
  border-color: var(--accent);
}

.step-list li.done > span {
  color: var(--accent);
  background: var(--bg-accent-soft);
  border-color: #9abcb6;
}

.panel-header > span,
.confirm-panel :deep(.el-card__header) {
  color: var(--ink-primary);
  font-size: 15px;
  font-weight: 700;
}

.panel-header > span b,
.confirm-panel :deep(.el-card__header) b {
  display: inline-grid;
  width: 24px;
  height: 24px;
  margin-right: 5px;
  color: #fff;
  background: var(--accent);
  border-radius: 50%;
  font-size: 12px;
  place-items: center;
}

.panel.is-current {
  border-color: #88b5ad;
  box-shadow: 0 0 0 1px rgba(15, 118, 110, 0.08);
}

.patient-item,
.dept-card {
  min-height: 48px;
  border-color: var(--line-hairline);
  border-radius: 9px;
  transition: border-color 0.16s ease, background-color 0.16s ease;
}

.patient-item:hover,
.dept-card:hover {
  background: #f6f9f8;
  border-color: #9abcb6;
}

.patient-item.active,
.dept-card.active {
  background: var(--bg-accent-soft);
  border-color: var(--accent);
}

.patient-item .muted,
.doctor-head .muted,
.dept-loc {
  color: var(--ink-secondary);
  font-size: 13px;
}

.slot {
  margin-left: 0;
}

.slots .el-button {
  min-height: 40px;
}

.confirm-panel {
  position: sticky;
  top: 16px;
}

.confirm-panel.ready {
  border-color: #8eb8b1;
}

.missing-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 0 0 12px;
  padding: 0;
  list-style: none;
}

.missing-list li {
  padding: 4px 8px;
  color: #8e4a25;
  background: #eef4fb;
  border-radius: 999px;
  font-size: 12px;
}

.confirm-total {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 12px;
  padding: 12px 0;
  color: var(--ink-secondary);
  border-top: 1px solid var(--line-hairline);
  font-size: 13px;
}

.confirm-total strong {
  color: var(--ink-secondary);
  font-size: 18px;
  font-variant-numeric: tabular-nums;
}

.confirm-total.active strong {
  color: var(--accent);
  font-size: 24px;
}

.confirm-panel :deep(.el-button--primary) {
  min-height: 44px;
  font-weight: 700;
}

.confirm-panel :deep(.el-button--primary.is-disabled) {
  color: var(--ink-muted);
  background: #eef1ef;
  border-color: #d6e2f0;
  cursor: not-allowed;
}

.list-panel {
  opacity: 0.94;
}

.list-panel .panel-header > span {
  color: var(--ink-secondary);
  font-size: 14px;
}

.secondary-strong {
  display: block;
  color: var(--ink-primary);
  font-weight: 650;
}

.secondary-strong + small {
  display: block;
  margin-top: 3px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.list-panel :deep(.el-table-fixed-column--right) {
  background: #fff !important;
}

.list-panel :deep(.el-table__body-wrapper) {
  overflow-x: auto;
}

@media (max-width: 1100px) {
  .workbench {
    display: grid;
    grid-template-columns: minmax(0, 1fr) 300px;
  }

  .col-left,
  .col-center,
  .col-right {
    width: auto;
    min-width: 0;
  }

  .col-left {
    grid-column: 1;
  }

  .col-center {
    grid-column: 1;
  }

  .col-right {
    grid-column: 2;
    grid-row: 1 / span 2;
  }
}

@media (max-width: 760px) {
  .step-list {
    align-items: stretch;
    flex-direction: column;
  }

  .step-list li + li::before {
    display: none;
  }

  .workbench {
    display: flex;
    align-items: stretch;
    flex-direction: column;
    width: 100%;
  }

  .col-left,
  .col-center,
  .col-right {
    width: 100%;
    min-width: 0;
  }

  .col-right {
    order: -1;
  }

  .confirm-panel {
    position: static;
  }

  .panel-header {
    align-items: flex-start;
    flex-wrap: wrap;
  }

  .patient-reg-no {
    display: none;
  }
}
</style>
