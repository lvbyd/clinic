<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import FollowUpDialog from '../../components/FollowUpDialog.vue'
import { clinicApi } from '../../api/clinic'
import { examApi } from '../../api/exam'
import request from '../../utils/request'
import { useStaffBadgesStore } from '../../store/staffBadges'
import { formatVisitTime } from '../../utils/schedule'

const route = useRoute()
const router = useRouter()
const regId = Number(route.params.regId)
const staffBadges = useStaffBadgesStore()

const loading = ref(false)
const starting = ref(false)
const submitting = ref(false)
const recordSaving = ref(false)
const examSubmitting = ref(false)
const completing = ref(false)
const detail = ref(null)
const diagnosisInput = ref()
const followUpVisible = ref(false)
const currentPrescriptions = computed(() => detail.value?.prescriptions || [])
const historyList = computed(() => detail.value?.history || [])
const reg = computed(() => detail.value?.registration)
const visitStatus = computed(() => [3, 8].includes(reg.value?.visitStatus) ? 2 : reg.value?.visitStatus)
const inProgress = computed(() => visitStatus.value === 2)
const canManage = computed(() => Boolean(detail.value?.canManage))
const editable = computed(() => canManage.value && inProgress.value)
const canArrangeFollowUp = computed(() => canManage.value && [2, 3, 4, 8].includes(reg.value?.visitStatus))
const canStartVisit = computed(() => {
  if (!canManage.value || visitStatus.value !== 1 || !reg.value || !reg.value.validUntil) return false
  const now = new Date()
  const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
  return reg.value.workDate <= today || Boolean(reg.value.checkinTime)
})
const startHint = computed(() => {
  if (canStartVisit.value || visitStatus.value !== 1 || !reg.value) return ''
  if (!reg.value.validUntil) return '请在患者端完成挂号费缴纳；缴费成功后挂号才会生效。'
  const now = new Date()
  const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
  if (reg.value.workDate > today) {
    return '尚未到号源日期且患者未签到，暂不能提前接诊。'
  }
  return '该挂号已爽约，请返回“爽约未到”页签补接诊。'
})

function backToCompletedQueue() {
  router.push({
    path: '/clinic/queue',
    query: { tab: 'completed', refresh: String(Date.now()) }
  })
}

const recordForm = reactive({
  chiefComplaint: '', presentIllness: '', pastHistory: '', physicalExam: '',
  temperature: null, systolicBp: null, diastolicBp: null, pulse: null,
  respiratoryRate: null, height: null, weight: null, diagnosisCode: ''
})
const diagnosis = ref('')
const advice = ref('')
const diagnosisError = ref('')

const rows = ref([])
const medicineOptions = ref([])
const medicinePool = reactive({})
const searching = ref(false)
let medicineSearchSeq = 0
const FREQUENCIES = [
  { value: 'qd', label: '每日一次' }, { value: 'bid', label: '每日两次' },
  { value: 'tid', label: '每日三次' }, { value: 'qid', label: '每日四次' },
  { value: 'prn', label: '必要时' }
]

const examItems = ref([])
const selectedExams = ref([])
const examKeyword = ref('')
const examOrders = ref([])
const EXAM_CATEGORIES = { 1: '检验科', 2: '影像科', 3: '功能检查', 4: '超声检查' }
const examGroups = computed(() => Object.entries(EXAM_CATEGORIES).map(([category, label]) => ({
  category: Number(category), label,
  items: examItems.value.filter(item => item.category === Number(category) &&
    (!examKeyword.value.trim() || `${item.itemName}${item.itemCode}`.toLowerCase()
      .includes(examKeyword.value.trim().toLowerCase())))
})).filter(group => group.items.length))
const selectedExamTotal = computed(() => examItems.value
  .filter(item => selectedExams.value.includes(item.id))
  .reduce((sum, item) => sum + Number(item.price || 0), 0))
const prescriptionTotal = computed(() => rows.value.reduce((sum, row) => sum + subtotal(row), 0))

const STATUS = {
  1: { text: '待接诊', type: 'warning' }, 2: { text: '接诊中', type: 'primary' },
  4: { text: '已完成', type: 'success' }, 5: { text: '已退号', type: 'info' },
  6: { text: '已退费', type: 'info' },
  7: { text: '已过期', type: 'info' },
  9: { text: '超时未缴取消', type: 'info' }
}
const EXAM_STATUS = { 1: '待缴费', 2: '待检查', 3: '检查中', 4: '已出报告', 5: '已取消', 6: '已退费' }
const PRESCRIPTION_STATUS = { 1: '待缴费', 2: '已缴费', 3: '已发药', 4: '已退药' }

function syncRecord(record) {
  Object.assign(recordForm, {
    chiefComplaint: record?.chiefComplaint || '', presentIllness: record?.presentIllness || '',
    pastHistory: record?.pastHistory || '', physicalExam: record?.physicalExam || '',
    temperature: record?.temperature ?? null, systolicBp: record?.systolicBp ?? null,
    diastolicBp: record?.diastolicBp ?? null, pulse: record?.pulse ?? null,
    respiratoryRate: record?.respiratoryRate ?? null, height: record?.height ?? null,
    weight: record?.weight ?? null, diagnosisCode: record?.diagnosisCode || ''
  })
  diagnosis.value = record?.diagnosis || ''
  advice.value = record?.advice || ''
}

async function load() {
  loading.value = true
  try {
    detail.value = await clinicApi.visit(regId)
    syncRecord(detail.value?.medicalRecord)
    examOrders.value = await examApi.byRegistration(regId).catch(() => [])
    staffBadges.loadBadges({ force: true, withOldest: true })
  } finally {
    loading.value = false
  }
}

async function startVisit() {
  starting.value = true
  try {
    await clinicApi.start(regId)
    ElMessage.success('已开始接诊，可以按任意顺序写病历、开检查或开处方')
    await load()
  } finally {
    starting.value = false
  }
}

function openPatientRecords() {
  if (!reg.value?.patientId) return
  router.push(`/clinic/patients/${reg.value.patientId}/records`)
}

async function saveMedicalRecord(silent = false) {
  if (!editable.value) return
  recordSaving.value = true
  try {
    await request.put('/record/draft', {
      regId, ...recordForm, diagnosis: diagnosis.value, advice: advice.value,
      allergySnapshot: reg.value?.allergyHistory
    })
    if (!silent) ElMessage.success('病历草稿已保存')
  } finally {
    recordSaving.value = false
  }
}

async function orderExams() {
  if (!editable.value) return
  if (!selectedExams.value.length) {
    ElMessage.warning('请先选择检查项目')
    return
  }
  examSubmitting.value = true
  try {
    await saveMedicalRecord(true)
    await examApi.create({ regId, recordId: detail.value?.medicalRecord?.id, itemIds: selectedExams.value })
    examOrders.value = (await examApi.byRegistration(regId)) || []
    ElMessage.success('检查单已开具，患者可独立缴费；不影响继续开药和追加检查')
    selectedExams.value = []
  } finally {
    examSubmitting.value = false
  }
}

function subtotal(row) {
  return Number(row.price || 0) * Number(row.quantity || 0)
}

async function searchMedicine(keyword) {
  const requestSeq = ++medicineSearchSeq
  searching.value = true
  try {
    const rows = (await clinicApi.medicines(keyword || '')) || []
    if (requestSeq !== medicineSearchSeq) return
    medicineOptions.value = rows
    rows.forEach(medicine => { medicinePool[medicine.id] = medicine })
  } finally {
    if (requestSeq === medicineSearchSeq) searching.value = false
  }
}

function defaultRow() {
  return { medicineId: null, spec: '', price: 0, quantity: 1, dosage: '口服', frequency: 'bid', days: 3, error: '' }
}

function addRow() {
  rows.value.push(defaultRow())
}

function removeRow(index) {
  rows.value.splice(index, 1)
}

function onMedicineChange(row) {
  row.error = ''
  const medicine = medicinePool[row.medicineId]
  if (medicine) {
    row.spec = medicine.spec
    row.price = Number(medicine.price)
  }
}

async function submitPrescription() {
  if (!editable.value) return
  diagnosisError.value = ''
  if (!diagnosis.value.trim()) {
    focusDiagnosis('请先填写诊断，再提交处方')
    return
  }
  if (!rows.value.length) {
    ElMessage.warning('请先添加一种药品')
    addRow()
    return
  }
  const invalidIndex = rows.value.findIndex(row => !row.medicineId)
  if (invalidIndex >= 0) {
    rows.value.forEach(row => { if (!row.medicineId) row.error = '请选择药品' })
    await nextTick()
    document.querySelector(`.medicine-row-${invalidIndex} .el-select input`)?.focus()
    return
  }
  const confirmed = await ElMessageBox.confirm(
    `本次处方共 ${rows.value.length} 种药品，合计 ¥${prescriptionTotal.value.toFixed(2)}。提交后新建一张处方单，不覆盖已有处方。`,
    '提交处方',
    { type: 'warning', confirmButtonText: '确认提交', cancelButtonText: '继续编辑' }
  ).then(() => true).catch(() => false)
  if (!confirmed) return
  submitting.value = true
  try {
    await saveMedicalRecord(true)
    const prescriptionId = await clinicApi.prescribe({
      regId, diagnosis: diagnosis.value.trim(), advice: advice.value.trim(),
      items: rows.value.map(row => ({
        medicineId: row.medicineId, quantity: row.quantity, dosage: row.dosage,
        frequency: row.frequency, days: row.days
      }))
    })
    const created = await clinicApi.prescription(prescriptionId)
    if (detail.value) {
      detail.value = {
        ...detail.value,
        prescriptions: [created, ...(detail.value.prescriptions || [])]
      }
    }
    ElMessage.success('处方已提交；就诊保持接诊中，可继续追加检查或处方')
    rows.value = [defaultRow()]
  } finally {
    submitting.value = false
  }
}

async function focusDiagnosis(message) {
  diagnosisError.value = message
  await nextTick()
  diagnosisInput.value?.focus()
  document.querySelector('.diagnosis-field textarea')?.focus()
}

function alertLines(items, unpaid = false) {
  return (items || []).map(item => unpaid
    ? `${item.no} · ${item.status} · ¥${Number(item.amount || 0).toFixed(2)}`
    : `${item.no}（${item.status}）`).join('\n')
}

async function completeVisit() {
  if (!editable.value) return
  diagnosisError.value = ''
  if (!diagnosis.value.trim()) {
    await focusDiagnosis('诊断为空，不能完成就诊')
    return
  }
  await saveMedicalRecord(true)
  const check = await clinicApi.completionCheck(regId)
  if (check.diagnosisMissing) {
    await focusDiagnosis('诊断为空，不能完成就诊')
    return
  }

  let confirmUnreported = false
  if ((check.unreportedExams || []).length) {
    confirmUnreported = await ElMessageBox.confirm(
      `以下检查单尚未出报告：\n${alertLines(check.unreportedExams)}\n\n可等待报告，或先完成就诊并在报告出来后通过新挂号复诊查看。`,
      '还有检查报告未出',
      {
        type: 'warning',
        confirmButtonText: '先完成就诊，报告出来后复诊查看',
        cancelButtonText: '等报告后再完成',
        distinguishCancelAndClose: true
      }
    ).then(() => true).catch(() => false)
    if (!confirmUnreported) return
  }

  let confirmUnpaid = false
  if ((check.unpaidCharges || []).length) {
    confirmUnpaid = await ElMessageBox.confirm(
      `以下单据尚未缴费：\n${alertLines(check.unpaidCharges, true)}\n\n待缴合计 ¥${Number(check.totalUnpaid || 0).toFixed(2)}。缴费流程独立，可完成就诊后继续处理；系统会在完成记录和操作审计中留痕。`,
      '仍有待缴费单据',
      {
        type: 'warning',
        confirmButtonText: '仍要完成就诊',
        cancelButtonText: '返回处理缴费',
        distinguishCancelAndClose: true
      }
    ).then(() => true).catch(() => false)
    if (!confirmUnpaid) return
  }

  const finalConfirmed = await ElMessageBox.confirm(
    '完成就诊后，本次病历将归档且不能继续追加检查或处方。后续需要开药或依据报告调整方案，请先安排复诊并使用新挂号接诊。',
    '确认完成就诊',
    { type: 'warning', confirmButtonText: '确认完成就诊', cancelButtonText: '暂不完成' }
  ).then(() => true).catch(() => false)
  if (!finalConfirmed) return

  completing.value = true
  try {
    await clinicApi.completeVisit(regId, { confirmUnreported, confirmUnpaid })
    ElMessage.success('本次就诊已完成')
    await staffBadges.loadBadges({ force: true, withOldest: true })
    await router.replace({
      path: '/clinic/queue',
      query: { tab: 'completed', refresh: String(Date.now()) }
    })
  } finally {
    completing.value = false
  }
}

onMounted(async () => {
  rows.value = [defaultRow()]
  await Promise.all([
    load(),
    searchMedicine(''),
    examApi.items().then(items => { examItems.value = items || [] })
  ])
})
</script>

<template>
  <div v-loading="loading" class="visit-page">
    <el-card v-if="reg" shadow="never" class="patient-card">
      <div class="patient-head">
        <div class="patient-identity">
          <span class="patient-name">{{ reg.patientName }}</span>
          <span>{{ reg.patientGender === 1 ? '男' : reg.patientGender === 2 ? '女' : '性别待确认' }}
            <template v-if="reg.patientAge != null"> · {{ reg.patientAge }} 岁</template>
          </span>
          <el-tag :type="STATUS[visitStatus]?.type || 'info'" effect="light">
            {{ STATUS[visitStatus]?.text || '状态待确认' }}
          </el-tag>
        </div>
        <div class="head-actions">
          <el-button v-if="visitStatus === 4" type="primary" plain @click="backToCompletedQueue">返回候诊列表</el-button>
          <el-button plain @click="openPatientRecords">历次病历</el-button>
          <el-button v-if="canArrangeFollowUp" type="primary" plain @click="followUpVisible = true">安排复诊</el-button>
          <span>{{ reg.deptName }} · {{ reg.doctorName }} · {{ formatVisitTime(reg.workDate, reg.timeSlot) }}</span>
        </div>
      </div>
      <div v-if="reg.allergyHistory" class="allergy-risk"><strong>过敏史</strong><span>{{ reg.allergyHistory }}</span></div>
      <div v-else class="allergy-none">未记录已知过敏史</div>
      <div class="patient-meta">
        <span>挂号单号 {{ reg.regNo }}</span><span>就诊人联系电话 {{ reg.patientPhone || '—' }}</span>
        <span>身份证 {{ reg.idCard || '—' }}</span><span>挂号时间 {{ reg.regTime }}</span>
      </div>
    </el-card>

    <template v-if="reg">
      <el-alert v-if="!canManage" type="info" :closable="false" show-icon
        title="当前为只读查看。只有该挂号的接诊医生本人可以编辑病历、开检查、开处方、完成就诊或安排复诊。" />

      <el-card v-if="visitStatus === 1" shadow="never">
        <el-empty :description="startHint || '该患者尚未开始接诊'" :image-size="80">
          <el-button v-if="canStartVisit" type="primary" :loading="starting" @click="startVisit">开始接诊</el-button>
        </el-empty>
      </el-card>

      <template v-else>
        <el-alert v-if="visitStatus === 4" type="success" :closable="false" show-icon
          title="本次就诊已完成，以下病历、检查单和处方均为只读。报告出来后可直接查看；如需追加处方，请通过“安排复诊”使用新挂号接诊。">
          <template #default>
            <div v-if="detail?.completion" class="completion-note">
              完成时间：{{ detail.completion.completedTime }}。
              <span v-if="detail.completion.unreportedSummary && detail.completion.unreportedSummary !== '无'">
                未出报告确认：{{ detail.completion.unreportedSummary }}。
              </span>
              <span v-if="detail.completion.unpaidSummary && detail.completion.unpaidSummary !== '无'">
                未缴费留痕：{{ detail.completion.unpaidSummary }}（合计 ¥{{ Number(detail.completion.totalUnpaid || 0).toFixed(2) }}）。
              </span>
            </div>
          </template>
        </el-alert>
        <el-alert v-else-if="!inProgress" type="info" :closable="false"
          :title="`挂号当前为${STATUS[visitStatus]?.text || '非接诊状态'}，单据仅供查看。`" />

        <section class="visit-section">
          <div class="section-heading">
            <div><span class="section-index">01</span><h2>病历</h2></div>
            <span>可多次保存；只有完成就诊时才归档签署</span>
          </div>
          <el-card shadow="never">
            <el-form label-width="78px" :disabled="!editable">
              <div class="form-grid">
                <el-form-item label="主诉"><el-input v-model="recordForm.chiefComplaint" placeholder="如 咳嗽、发热 2 天" /></el-form-item>
                <el-form-item label="现病史"><el-input v-model="recordForm.presentIllness" type="textarea" :rows="2" /></el-form-item>
                <el-form-item label="既往史"><el-input v-model="recordForm.pastHistory" type="textarea" :rows="2" /></el-form-item>
                <el-form-item label="查体"><el-input v-model="recordForm.physicalExam" type="textarea" :rows="2" /></el-form-item>
              </div>
              <el-form-item label="生命体征">
                <div class="vital-row">
                  <el-input-number v-model="recordForm.temperature" :precision="1" :step="0.1" placeholder="体温" controls-position="right" />
                  <el-input-number v-model="recordForm.systolicBp" placeholder="收缩压" controls-position="right" />
                  <el-input-number v-model="recordForm.diastolicBp" placeholder="舒张压" controls-position="right" />
                  <el-input-number v-model="recordForm.pulse" placeholder="脉搏" controls-position="right" />
                  <el-input-number v-model="recordForm.respiratoryRate" placeholder="呼吸" controls-position="right" />
                </div>
              </el-form-item>
              <el-form-item label="诊断" required class="diagnosis-field" :error="diagnosisError">
                <el-input ref="diagnosisInput" v-model="diagnosis" type="textarea" :rows="2" maxlength="255" show-word-limit
                  placeholder="如 急性上呼吸道感染" @input="diagnosisError = ''" />
              </el-form-item>
              <el-form-item label="医嘱">
                <el-input v-model="advice" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="如 多饮水，注意休息，症状加重及时复诊" />
              </el-form-item>
            </el-form>
          </el-card>
        </section>

        <section class="visit-section">
          <div class="section-heading">
            <div><span class="section-index">02</span><h2>检查</h2></div>
            <span>每张检查单独立缴费、检查、出报告；本页可随时追加</span>
          </div>
          <el-card shadow="never">
            <div v-if="editable" class="exam-picker">
              <div class="exam-picker-head"><strong>选择检查项目</strong><span>已选 {{ selectedExams.length }} 项 · ¥{{ selectedExamTotal.toFixed(2) }}</span></div>
              <el-input v-model="examKeyword" clearable placeholder="搜索项目名称或编码" style="max-width:340px" />
              <el-checkbox-group v-model="selectedExams" class="exam-group-list">
                <section v-for="group in examGroups" :key="group.category">
                  <h4>{{ group.label }}</h4>
                  <div>
                    <el-checkbox v-for="item in group.items" :key="item.id" :value="item.id">
                      {{ item.itemName }}（¥{{ Number(item.price).toFixed(2) }}{{ item.fastingRequired ? ' · 空腹' : '' }}）
                    </el-checkbox>
                  </div>
                </section>
              </el-checkbox-group>
            </div>
            <el-empty v-if="!examOrders.length" :image-size="60" description="本次就诊尚未开具检查单" />
            <div v-else class="document-list">
              <article v-for="exam in examOrders" :key="exam.order.id" class="document-card">
                <header>
                  <div><strong>{{ exam.order.orderNo }}</strong><span>{{ exam.order.orderedTime }}</span></div>
                  <el-tag :type="exam.order.status === 4 ? 'success' : exam.order.status === 1 ? 'warning' : 'primary'" effect="light">
                    {{ EXAM_STATUS[exam.order.status] }}
                  </el-tag>
                </header>
                <div class="document-amount">检查费 ¥{{ Number(exam.order.totalAmount).toFixed(2) }}</div>
                <ul>
                  <li v-for="item in exam.items" :key="item.id">
                    <strong>{{ item.itemName }}</strong>
                    <span v-if="item.resultValue">{{ item.resultValue }} {{ item.resultUnit || '—' }}</span>
                    <span v-else>尚未出结果</span>
                    <em v-if="item.conclusion">结论：{{ item.conclusion }}</em>
                  </li>
                </ul>
              </article>
            </div>
          </el-card>
        </section>

        <section class="visit-section">
          <div class="section-heading">
            <div><span class="section-index">03</span><h2>处方</h2></div>
            <span>每次提交新建一张处方，已有处方不会被覆盖</span>
          </div>
          <el-card shadow="never">
            <el-empty v-if="!currentPrescriptions.length" :image-size="60" description="本次就诊尚未提交处方" />
            <div v-else class="document-list">
              <article v-for="pres in currentPrescriptions" :key="pres.id" class="document-card prescription-card">
                <header>
                  <div><strong>{{ pres.presNo }}</strong><span>{{ pres.createTime }}</span></div>
                  <el-tag :type="pres.status === 3 ? 'success' : pres.status === 1 ? 'warning' : 'primary'" effect="light">
                    {{ PRESCRIPTION_STATUS[pres.status] }}
                  </el-tag>
                </header>
                <div class="document-amount">药费 ¥{{ Number(pres.totalAmount).toFixed(2) }} · {{ pres.items.length }} 种药品</div>
                <el-table :data="pres.items" size="small">
                  <el-table-column prop="medicineName" label="药品" min-width="150" />
                  <el-table-column prop="spec" label="规格" width="110" />
                  <el-table-column label="数量" width="70"><template #default="{ row }">{{ row.quantity }}</template></el-table-column>
                  <el-table-column prop="dosage" label="用法" width="95" />
                  <el-table-column prop="frequency" label="频次" width="75" />
                  <el-table-column label="天数" width="65"><template #default="{ row }">{{ row.days }}</template></el-table-column>
                  <el-table-column label="小计" width="95"><template #default="{ row }">¥{{ Number(row.subtotal).toFixed(2) }}</template></el-table-column>
                </el-table>
              </article>
            </div>

            <div v-if="editable" class="new-prescription">
              <div class="prescribe-head">
                <strong>新建处方</strong>
                <el-button link type="primary" @click="addRow">添加药品</el-button>
              </div>
              <el-table :data="rows" :row-class-name="({ rowIndex }) => `medicine-row-${rowIndex}`">
                <el-table-column label="药品" min-width="220">
                  <template #default="{ row }">
                    <div :class="{ 'field-invalid': row.error }">
                      <el-select v-model="row.medicineId" filterable remote :remote-method="searchMedicine" :loading="searching"
                        placeholder="输入药品名称搜索" style="width: 100%" @change="onMedicineChange(row)">
                        <el-option v-for="m in medicineOptions" :key="m.id" :label="`${m.medName} ${m.spec || ''}`" :value="m.id">
                          <span>{{ m.medName }}</span><span class="muted option-tail">{{ m.spec }} · ¥{{ Number(m.price).toFixed(2) }}</span>
                        </el-option>
                      </el-select>
                      <span v-if="row.error" class="field-error">{{ row.error }}</span>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column label="数量" width="105"><template #default="{ row }"><el-input-number v-model="row.quantity" :min="1" :max="999" size="small" /></template></el-table-column>
                <el-table-column label="用法" width="120"><template #default="{ row }"><el-input v-model="row.dosage" size="small" /></template></el-table-column>
                <el-table-column label="频次" width="120"><template #default="{ row }"><el-select v-model="row.frequency" size="small"><el-option v-for="f in FREQUENCIES" :key="f.value" :label="f.label" :value="f.value" /></el-select></template></el-table-column>
                <el-table-column label="天数" width="100"><template #default="{ row }"><el-input-number v-model="row.days" :min="1" :max="90" size="small" /></template></el-table-column>
                <el-table-column label="小计" width="100"><template #default="{ row }">¥{{ subtotal(row).toFixed(2) }}</template></el-table-column>
                <el-table-column label="操作" width="65"><template #default="{ $index }"><el-button link type="danger" @click="removeRow($index)">删除</el-button></template></el-table-column>
              </el-table>
              <div class="prescription-total">本张处方暂计 <strong>¥{{ prescriptionTotal.toFixed(2) }}</strong></div>
            </div>
          </el-card>
        </section>

        <div v-if="editable" class="visit-actions" role="toolbar" aria-label="接诊操作">
          <el-button :loading="recordSaving" @click="saveMedicalRecord(false)">保存病历</el-button>
          <el-button :loading="examSubmitting" @click="orderExams">开具检查</el-button>
          <el-button :loading="submitting" @click="submitPrescription">提交处方</el-button>
          <el-button @click="followUpVisible = true">安排复诊</el-button>
          <el-button type="primary" :loading="completing" @click="completeVisit">完成就诊</el-button>
        </div>
      </template>

      <el-collapse v-if="historyList.length" class="history-collapse">
        <el-collapse-item :title="`该患者历史处方（${historyList.length}）`">
          <div v-for="pres in historyList" :key="pres.id" class="history-row">
            <strong>{{ pres.createTime?.slice(0, 10) }} · {{ pres.presNo }}</strong>
            <span>{{ pres.diagnosis }} · ¥{{ Number(pres.totalAmount).toFixed(2) }}</span>
          </div>
        </el-collapse-item>
      </el-collapse>
    </template>

    <FollowUpDialog v-model="followUpVisible" :reg-id="regId" :patient-name="reg?.patientName || ''" />
  </div>
</template>

<style scoped>
.visit-page { display: grid; gap: 16px; padding-bottom: 20px; }
.patient-card { overflow: visible; }
.patient-head, .patient-identity, .head-actions, .section-heading, .section-heading > div, .document-card header, .document-card header > div { display: flex; align-items: center; }
.patient-head, .section-heading, .document-card header { justify-content: space-between; gap: 16px; }
.patient-head { align-items: flex-start; flex-wrap: wrap; }
.patient-identity { flex-wrap: wrap; gap: 9px; color: var(--ink-secondary); }
.patient-name { color: var(--ink-primary); font-size: 21px; font-weight: 750; }
.head-actions { gap: 12px; color: var(--ink-secondary); font-size: 13px; }
.allergy-risk { display: flex; gap: 10px; margin-top: 14px; padding: 10px 12px; color: #9d2e25; background: #fbecea; border: 1px solid #e8b9b3; border-radius: 9px; }
.allergy-none { margin-top: 12px; color: var(--ink-secondary); font-size: 13px; }
.patient-meta { display: flex; gap: 18px; flex-wrap: wrap; margin-top: 12px; padding-top: 12px; color: var(--ink-secondary); border-top: 1px solid var(--line-hairline); font-size: 13px; }
.completion-note { margin-top: 7px; line-height: 1.7; }
.visit-section { display: grid; gap: 10px; }
.section-heading > div { gap: 9px; }
.section-heading h2 { margin: 0; color: var(--ink-primary); font-size: 19px; }
.section-heading > span { color: var(--ink-secondary); font-size: 13px; }
.section-index { color: var(--accent); font-size: 12px; font-weight: 800; letter-spacing: .08em; }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 18px; }
.vital-row { display: flex; flex-wrap: wrap; gap: 8px; }
.vital-row :deep(.el-input-number) { width: 124px; }
.exam-picker { display: grid; gap: 11px; padding: 14px; background: var(--bg-page); border: 1px solid var(--line); border-radius: 10px; }
.exam-picker-head { display: flex; justify-content: space-between; gap: 12px; }
.exam-picker-head span { color: var(--accent); font-size: 13px; font-weight: 700; }
.exam-group-list { display: grid; gap: 10px; }
.exam-group-list section { display: grid; gap: 6px; }
.exam-group-list h4 { margin: 0; color: var(--ink-secondary); font-size: 13px; }
.exam-group-list section > div { display: grid; grid-template-columns: repeat(auto-fit, minmax(230px, 1fr)); gap: 3px 12px; }
.exam-group-list :deep(.el-checkbox) { margin-right: 0; }
.document-list { display: grid; gap: 12px; }
.document-card { padding: 14px; background: var(--bg-page); border: 1px solid var(--line); border-radius: 11px; }
.document-card header > div { align-items: baseline; gap: 10px; }
.document-card header span { color: var(--ink-secondary); font-size: 12px; }
.document-amount { margin: 5px 0 10px; color: var(--ink-secondary); font-size: 13px; }
.document-card ul { display: grid; gap: 7px; margin: 0; padding: 0; list-style: none; }
.document-card li { display: flex; flex-wrap: wrap; gap: 6px 12px; align-items: baseline; color: var(--ink-secondary); font-size: 13px; }
.document-card li strong { color: var(--ink-primary); }
.document-card li em { color: var(--ink-primary); font-style: normal; }
.new-prescription { margin-top: 18px; padding-top: 16px; border-top: 1px solid var(--line); }
.prescribe-head, .prescription-total { display: flex; align-items: center; justify-content: space-between; }
.prescribe-head { margin-bottom: 10px; }
.prescription-total { justify-content: flex-end; gap: 7px; margin-top: 10px; color: var(--ink-secondary); font-size: 13px; }
.prescription-total strong { color: var(--ink-primary); font-size: 16px; }
.option-tail { float: right; }
.muted { color: var(--ink-secondary); font-size: 13px; }
.field-error { display: block; margin-top: 4px; color: #b9382c; font-size: 12px; }
.field-invalid :deep(.el-select__wrapper) { box-shadow: 0 0 0 1px var(--el-color-danger) inset; }
.visit-actions { position: sticky; z-index: 8; bottom: 12px; display: flex; justify-content: flex-end; gap: 8px; flex-wrap: wrap; padding: 12px; background: rgba(255,255,255,.97); border: 1px solid var(--line-strong); border-radius: 12px; box-shadow: 0 9px 24px rgba(11,61,145,.12); backdrop-filter: blur(10px); }
.visit-actions :deep(.el-button) { min-height: 40px; }
.history-collapse { margin-top: 4px; }
.history-row { display: flex; justify-content: space-between; gap: 14px; padding: 7px 0; color: var(--ink-secondary); font-size: 13px; }
.history-row strong { color: var(--ink-primary); }
@media (max-width: 760px) {
  .form-grid { grid-template-columns: 1fr; }
  .head-actions { width: 100%; align-items: flex-start; flex-direction: column; }
  .visit-actions { position: fixed; right: 12px; bottom: 10px; left: 12px; display: grid; grid-template-columns: 1fr 1fr; }
  .visit-actions :deep(.el-button) { width: 100%; margin-left: 0; }
  .visit-actions :deep(.el-button:last-child) { grid-column: 1 / -1; }
  .visit-page { padding-bottom: 150px; }
}
</style>
