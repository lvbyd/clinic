<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { clinicApi } from '../../api/clinic'
import { examApi } from '../../api/exam'
import request from '../../utils/request'
import { useStaffBadgesStore } from '../../store/staffBadges'

const route = useRoute()
const router = useRouter()
const regId = Number(route.params.regId)
const staffBadges = useStaffBadgesStore()

const loading = ref(false)
const starting = ref(false)
const submitting = ref(false)
const detail = ref(null)

const diagnosis = ref('')
const advice = ref('')
const diagnosisError = ref('')
const rows = ref([])
const medicineOptions = ref([])
const medicinePool = reactive({})
const searching = ref(false)
const recordSaving = ref(false)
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
const selectedExamTotal = computed(() => examItems.value.filter(item => selectedExams.value.includes(item.id))
  .reduce((sum, item) => sum + Number(item.price || 0), 0))
const recordForm = reactive({ chiefComplaint: '', presentIllness: '', pastHistory: '', physicalExam: '', temperature: null, systolicBp: null, diastolicBp: null })

const FREQUENCIES = [
  { value: 'qd', label: '每日一次' },
  { value: 'bid', label: '每日两次' },
  { value: 'tid', label: '每日三次' },
  { value: 'qid', label: '每日四次' },
  { value: 'prn', label: '必要时' }
]

const STATUS = {
  1: { text: '待接诊', type: 'warning' },
  2: { text: '接诊中', type: 'primary' },
  3: { text: '已开方', type: 'success' }
}
const EXAM_STATUS = { 1: '待缴费', 2: '待检查', 3: '检查中', 4: '已出报告', 5: '已取消', 6: '已退费' }

const reg = computed(() => detail.value?.registration)
const visitStatus = computed(() => reg.value?.visitStatus)
const currentPres = computed(() => (detail.value?.history || []).find((p) => p.regId === regId))
const historyList = computed(() => (detail.value?.history || []).filter((p) => p.regId !== regId))
const total = computed(() => rows.value.reduce((sum, row) => sum + subtotal(row), 0))

function subtotal(row) {
  return Number(row.price || 0) * Number(row.quantity || 0)
}

async function load() {
  loading.value = true
  try {
    detail.value = await clinicApi.visit(regId)
    const record = detail.value?.medicalRecord
    if (record) Object.assign(recordForm, { chiefComplaint: record.chiefComplaint || '', presentIllness: record.presentIllness || '', pastHistory: record.pastHistory || '', physicalExam: record.physicalExam || '', temperature: record.temperature, systolicBp: record.systolicBp, diastolicBp: record.diastolicBp })
    examOrders.value = await examApi.byRegistration(regId).catch(() => [])
    staffBadges.loadBadges({ force: true, withOldest: true })
  } finally {
    loading.value = false
  }
}

async function saveMedicalRecord() {
  recordSaving.value = true
  try {
    await request.put('/record/draft', { regId, recordId: detail.value?.medicalRecord?.id, ...recordForm,
      diagnosis: diagnosis.value, advice: advice.value, allergySnapshot: reg.value?.allergyHistory })
    ElMessage.success('病历草稿已保存')
    await load()
  } finally { recordSaving.value = false }
}

async function orderExams() {
  if (!selectedExams.value.length) return ElMessage.warning('请选择检查项目')
  await examApi.create({ regId, recordId: detail.value?.medicalRecord?.id, itemIds: selectedExams.value })
  ElMessage.success('检查单已开具，请引导患者缴费')
  selectedExams.value = []
  await load()
}

async function completeWithoutPrescription() {
  await saveMedicalRecord()
  await request.post(`/record/${regId}/complete`)
  ElMessage.success('本次就诊已完成')
  router.push('/clinic/queue')
}

async function searchMedicine(keyword) {
  searching.value = true
  try {
    const list = (await clinicApi.medicines(keyword || '')) || []
    medicineOptions.value = list
    list.forEach((m) => {
      medicinePool[m.id] = m
    })
  } finally {
    searching.value = false
  }
}

function defaultRow() {
  return {
    medicineId: null,
    spec: '',
    price: 0,
    quantity: 1,
    dosage: '',
    frequency: 'bid',
    days: 3,
    error: ''
  }
}

function addRow() {
  rows.value.push(defaultRow())
}

function removeRow(index) {
  rows.value.splice(index, 1)
}

function onMedicineChange(row) {
  row.error = ''
  const med = medicinePool[row.medicineId]
  if (med) {
    row.spec = med.spec
    row.price = Number(med.price)
    if (!row.dosage) {
      row.dosage = '口服'
    }
  }
}

async function startVisit() {
  starting.value = true
  try {
    await clinicApi.start(regId)
    ElMessage.success('已开始接诊')
    await load()
  } finally {
    starting.value = false
  }
}

async function submit() {
  diagnosisError.value = ''
  if (!diagnosis.value.trim()) {
    diagnosisError.value = '请先填写诊断，再提交处方'
    await nextTick()
    document.querySelector('.diagnosis-field textarea')?.focus()
    return
  }
  if (!rows.value.length) {
    ElMessage.warning('请先添加一种药品')
    addRow()
    return
  }
  const invalidIndex = rows.value.findIndex((row) => !row.medicineId)
  if (invalidIndex >= 0) {
    rows.value.forEach((row) => {
      if (!row.medicineId) row.error = '请选择药品'
    })
    await nextTick()
    document.querySelector(`.medicine-row-${invalidIndex} .el-select input`)?.focus()
    return
  }
  const confirm = await ElMessageBox.confirm(
    `本次处方共 ${rows.value.length} 种药品，合计 ¥${total.value.toFixed(2)}，确认提交？`,
    '提交处方',
    { type: 'warning' }
  ).catch(() => false)
  if (!confirm) {
    return
  }
  submitting.value = true
  try {
    const presId = await clinicApi.prescribe({
      regId,
      diagnosis: diagnosis.value.trim(),
      advice: advice.value.trim(),
      items: rows.value.map((row) => ({
        medicineId: row.medicineId,
        quantity: row.quantity,
        dosage: row.dosage,
        frequency: row.frequency,
        days: row.days
      }))
    })
    ElMessage.success(`开方成功，处方已生成（ID ${presId}）`)
    await load()
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await Promise.all([load(), searchMedicine(''), examApi.items().then(v => examItems.value = v || [])])
})
</script>

<template>
  <div v-loading="loading" class="visit-page">
    <el-page-header content="接诊详情" @back="router.push('/clinic/queue')" />

    <el-card v-if="reg" shadow="never" class="patient-card">
      <div class="patient-head">
        <div class="patient-identity">
          <span class="patient-name">{{ reg.patientName }}</span>
          <span class="patient-demographic">
            {{ reg.patientGender === 1 ? '男' : reg.patientGender === 2 ? '女' : '性别待确认' }}
            <template v-if="reg.patientAge != null"> · {{ reg.patientAge }} 岁</template>
          </span>
          <span class="patient-status" :class="`status-${reg.visitStatus}`">
            {{ STATUS[reg.visitStatus]?.text || '状态待确认' }}
          </span>
        </div>
        <div class="visit-context">
          <strong>{{ reg.deptName }} · {{ reg.doctorName }}</strong>
          <span>{{ reg.workDate }} {{ reg.timeSlot }}</span>
        </div>
      </div>
      <div v-if="reg.allergyHistory" class="allergy-risk" role="alert">
        <strong>过敏史</strong>
        <span>{{ reg.allergyHistory }}</span>
      </div>
      <div v-else class="allergy-none">未记录已知过敏史</div>
      <div class="patient-meta">
        <span>挂号单号 {{ reg.regNo }}</span>
        <span>手机号 {{ reg.patientPhone || '—' }}</span>
        <span>身份证 {{ reg.idCard || '—' }}</span>
        <span>挂号时间 {{ reg.regTime }}</span>
      </div>
    </el-card>

    <div v-if="reg" class="layout">
      <div class="main">
        <el-card v-if="visitStatus === 1" shadow="never">
          <el-empty description="该患者尚未开始接诊，请点击下方按钮开始" :image-size="80">
            <el-button v-permission="'clinic:prescribe'" type="primary" :loading="starting" @click="startVisit">
              开始接诊
            </el-button>
          </el-empty>
        </el-card>

        <el-card v-else-if="visitStatus === 2" shadow="never">
          <template #header>
            <div class="card-head">
              <span>填写病历与处方</span>
              <span class="muted">处方合计：<strong class="money">¥{{ total.toFixed(2) }}</strong></span>
            </div>
          </template>

          <el-form label-width="70px">
            <el-form-item label="主诉">
              <el-input v-model="recordForm.chiefComplaint" placeholder="如 咳嗽、发热 2 天" />
            </el-form-item>
            <el-form-item label="现病史">
              <el-input v-model="recordForm.presentIllness" type="textarea" :rows="2" />
            </el-form-item>
            <el-form-item label="查体">
              <el-input v-model="recordForm.physicalExam" type="textarea" :rows="2" />
            </el-form-item>
            <el-form-item label="生命体征">
              <div class="vital-row">
                <el-input-number v-model="recordForm.temperature" :precision="1" :step="0.1" placeholder="体温" controls-position="right" />
                <el-input-number v-model="recordForm.systolicBp" placeholder="收缩压" controls-position="right" />
                <el-input-number v-model="recordForm.diastolicBp" placeholder="舒张压" controls-position="right" />
              </div>
            </el-form-item>
            <el-form-item label="诊断" required class="diagnosis-field" :error="diagnosisError">
              <el-input
                v-model="diagnosis"
                type="textarea"
                :rows="2"
                maxlength="255"
                show-word-limit
                placeholder="如 急性上呼吸道感染"
                @input="diagnosisError = ''"
              />
            </el-form-item>
            <el-form-item label="医嘱">
              <el-input v-model="advice" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="如 多饮水，注意休息，症状加重及时复诊" />
            </el-form-item>
          </el-form>

          <div class="exam-picker">
            <div class="exam-picker-head"><strong>检查项目</strong><span>已选 {{ selectedExams.length }} 项 · 合计 ¥{{ selectedExamTotal.toFixed(2) }}</span></div>
            <el-input v-model="examKeyword" clearable placeholder="搜索项目名称或编码" style="max-width:320px" />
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
            <el-button v-permission="'exam:order'" :disabled="!selectedExams.length" @click="orderExams">开具所选检查</el-button>
          </div>
          <div v-if="examOrders.length" class="visit-exams">
            <article v-for="exam in examOrders" :key="exam.order.id">
              <div><strong>{{ exam.order.orderNo }}</strong><span>{{ EXAM_STATUS[exam.order.status] }}</span></div>
              <ul>
                <li v-for="item in exam.items" :key="item.id">
                  {{ item.itemName }}：
                  <template v-if="item.resultValue">{{ item.resultValue }} {{ item.resultUnit || item.unit }}</template>
                  <template v-else>尚未出结果</template>
                  <em v-if="item.conclusion"> · {{ item.conclusion }}</em>
                </li>
              </ul>
            </article>
          </div>

          <div class="prescribe-head"><span>处方明细</span></div>

          <el-table :data="rows" :row-class-name="({ rowIndex }) => `medicine-row-${rowIndex}`">
            <el-table-column label="药品" min-width="220">
              <template #default="{ row }">
                <div :class="{ 'field-invalid': row.error }">
                  <el-select
                    v-model="row.medicineId"
                    filterable
                    remote
                    :remote-method="searchMedicine"
                    :loading="searching"
                    placeholder="输入药品名称搜索"
                    style="width: 100%"
                    @change="onMedicineChange(row)"
                  >
                    <el-option
                      v-for="m in medicineOptions"
                      :key="m.id"
                      :label="`${m.medName} ${m.spec || ''}`"
                      :value="m.id"
                    >
                      <span>{{ m.medName }}</span>
                      <span class="muted" style="float: right">{{ m.spec }} · ¥{{ Number(m.price).toFixed(2) }}</span>
                    </el-option>
                  </el-select>
                  <span v-if="row.error" class="field-error">{{ row.error }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="规格" width="120">
              <template #default="{ row }">{{ row.spec || '—' }}</template>
            </el-table-column>
            <el-table-column label="数量" width="110">
              <template #default="{ row }">
                <el-input-number v-model="row.quantity" :min="1" :max="999" size="small" style="width: 90px" />
              </template>
            </el-table-column>
            <el-table-column label="单价" width="90">
              <template #default="{ row }">¥{{ Number(row.price || 0).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column label="小计" width="100">
              <template #default="{ row }">
                <span class="money">¥{{ subtotal(row).toFixed(2) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="用法" width="130">
              <template #default="{ row }">
                <el-input v-model="row.dosage" size="small" placeholder="口服" />
              </template>
            </el-table-column>
            <el-table-column label="频次" width="130">
              <template #default="{ row }">
                <el-select v-model="row.frequency" size="small" style="width: 100%">
                  <el-option v-for="f in FREQUENCIES" :key="f.value" :label="f.label" :value="f.value" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="天数" width="100">
              <template #default="{ row }">
                <el-input-number v-model="row.days" :min="1" :max="90" size="small" style="width: 80px" />
              </template>
            </el-table-column>
            <el-table-column label="操作" width="70">
              <template #default="{ $index }">
                <el-button link type="danger" @click="removeRow($index)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="submit-bar">
            <div class="submit-summary">
              <span>共 {{ rows.length }} 种药品</span>
              <strong>处方合计 ¥{{ total.toFixed(2) }}</strong>
            </div>
            <div class="submit-actions">
            <el-button v-permission="'record:edit'" :loading="recordSaving" @click="saveMedicalRecord">保存病历</el-button>
            <el-button v-permission="'record:edit'" @click="completeWithoutPrescription">不开药完成就诊</el-button>
            <el-button v-permission="'clinic:prescribe'" @click="addRow">添加药品</el-button>
            <el-button
              v-permission="'clinic:prescribe'"
              type="primary"
              :loading="submitting"
              @click="submit"
            >
              提交处方
            </el-button>
            </div>
          </div>
        </el-card>

        <el-card v-else-if="visitStatus === 8" shadow="never">
          <el-alert type="warning" :closable="false"
            title="检查单尚未全部出具报告，患者当前处于待检查状态。报告完成后可继续开方或完成就诊。" />
        </el-card>

        <el-card v-else shadow="never">
          <template #header>
            <div class="card-head">
              <span>本次处方</span>
              <el-tag v-if="currentPres" type="success" size="small">{{ currentPres.presNo }}</el-tag>
            </div>
          </template>
          <template v-if="currentPres">
            <el-descriptions :column="2" border>
              <el-descriptions-item label="诊断">{{ currentPres.diagnosis }}</el-descriptions-item>
              <el-descriptions-item label="金额">
                <span class="money">¥{{ Number(currentPres.totalAmount).toFixed(2) }}</span>
              </el-descriptions-item>
              <el-descriptions-item label="医嘱" :span="2">{{ currentPres.advice || '—' }}</el-descriptions-item>
              <el-descriptions-item label="开方时间" :span="2">{{ currentPres.createTime }}</el-descriptions-item>
            </el-descriptions>
            <el-table :data="currentPres.items" border size="small" style="margin-top: 12px">
              <el-table-column prop="medicineName" label="药品" min-width="160" />
              <el-table-column prop="spec" label="规格" width="120" />
              <el-table-column prop="quantity" label="数量" width="80" />
              <el-table-column label="单价" width="90">
                <template #default="{ row }">¥{{ Number(row.unitPrice).toFixed(2) }}</template>
              </el-table-column>
              <el-table-column prop="dosage" label="用法" width="110" />
              <el-table-column prop="frequency" label="频次" width="90" />
              <el-table-column prop="days" label="天数" width="80" />
              <el-table-column label="小计" width="100">
                <template #default="{ row }">¥{{ Number(row.subtotal).toFixed(2) }}</template>
              </el-table-column>
            </el-table>
            <el-alert
              type="success"
              :closable="false"
              title="处方已提交，状态为「待缴费」，请引导患者前往收费窗口。患者需要复诊时，请为其创建新的挂号；新挂号可再次接诊和开具处方。"
              style="margin-top: 12px"
            />
            <el-button style="margin-top: 12px" @click="router.push('/clinic/queue')">返回候诊队列</el-button>
          </template>
          <el-empty v-else description="未找到本次处方" :image-size="70" />
        </el-card>
      </div>

      <div class="side">
        <el-card shadow="never">
          <template #header>历史处方（{{ historyList.length }}）</template>
          <el-empty v-if="!historyList.length" description="该患者暂无历史处方" :image-size="60" />
          <el-collapse v-else>
            <el-collapse-item v-for="pres in historyList" :key="pres.id" :name="pres.id">
              <template #title>
                <div class="history-title">
                  <span>{{ pres.createTime?.slice(0, 10) }}</span>
                  <span class="muted">{{ pres.diagnosis }}</span>
                  <span class="money">¥{{ Number(pres.totalAmount).toFixed(2) }}</span>
                </div>
              </template>
              <div class="history-body">
                <div class="muted">{{ pres.presNo }} · {{ pres.doctorName }} · {{ pres.advice || '无医嘱' }}</div>
                <div v-for="item in pres.items" :key="item.medicineId" class="history-item">
                  {{ item.medicineName }} {{ item.spec }} × {{ item.quantity }}
                </div>
              </div>
            </el-collapse-item>
          </el-collapse>
        </el-card>
      </div>
    </div>
  </div>
</template>

<style scoped>
.visit-page {
  min-height: 300px;
}

.patient-card {
  margin: 16px 0;
}

.patient-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.patient-identity {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.patient-name {
  overflow-wrap: anywhere;
  color: var(--ink-primary);
  font-size: 20px;
  font-weight: 720;
}

.patient-demographic {
  color: var(--ink-secondary);
  font-size: 14px;
}

.patient-status {
  padding: 4px 9px;
  border-radius: 999px;
  font-size: 13px;
  font-weight: 650;
}

.status-1 {
  color: #8e4a25;
  background: #faece4;
}

.status-2 {
  color: var(--accent);
  background: var(--bg-accent-soft);
}

.status-3 {
  color: #12633f;
  background: #e6f2eb;
}

.visit-context {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 3px;
  color: var(--ink-secondary);
  font-size: 13px;
  text-align: right;
}

.visit-context strong {
  color: var(--ink-primary);
  font-size: 14px;
}

.allergy-risk {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 14px;
  padding: 10px 12px;
  color: #9d2e25;
  background: #fbecea;
  border: 1px solid #e8b9b3;
  border-radius: 9px;
  font-size: 14px;
}

.allergy-risk strong {
  flex: 0 0 auto;
}

.allergy-risk span {
  overflow-wrap: anywhere;
}

.allergy-none {
  margin-top: 12px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.patient-meta {
  display: flex;
  gap: 18px;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--line-hairline);
  font-size: 13px;
  color: var(--ink-secondary);
  flex-wrap: wrap;
}

.layout {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}

.main {
  flex: 1;
  min-width: 0;
}

.side {
  width: 320px;
  flex: none;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.prescribe-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 20px 0 10px;
  color: var(--ink-primary);
  font-size: 16px;
  font-weight: 700;
}

.submit-bar {
  position: sticky;
  z-index: 5;
  bottom: 12px;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 16px;
  margin: 16px 0 0;
  padding: 12px 14px;
  background: rgba(255, 255, 255, 0.96);
  border: 1px solid var(--line-strong);
  border-radius: 12px;
  box-shadow: 0 8px 20px rgba(24, 34, 36, 0.1);
  backdrop-filter: blur(10px);
}

.submit-summary {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 2px;
  margin-right: auto;
  color: var(--ink-secondary);
  font-size: 13px;
}

.submit-summary strong {
  color: var(--ink-primary);
  font-size: 16px;
  font-variant-numeric: tabular-nums;
}

.submit-actions {
  display: flex;
  gap: 8px;
}

.field-error {
  display: block;
  margin-top: 4px;
  color: #b9382c;
  font-size: 12px;
}

.field-invalid :deep(.el-select__wrapper) {
  box-shadow: 0 0 0 1px var(--el-color-danger) inset;
}

.vital-row { display: flex; flex-wrap: wrap; gap: 8px; }
.vital-row :deep(.el-input-number) { width: 128px; }
.exam-picker {
  display: grid;
  gap: 10px;
  margin: 16px 0;
  padding: 14px;
  background: var(--bg-page);
  border: 1px solid var(--line);
  border-radius: 10px;
}
.exam-picker-head{display:flex;justify-content:space-between;gap:12px}.exam-picker-head span{color:var(--accent);font-size:13px;font-weight:700}.exam-group-list{display:grid;gap:10px}.exam-group-list section{display:grid;gap:6px}.exam-group-list h4{margin:0;color:var(--ink-secondary);font-size:13px}.exam-group-list section>div{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:4px 12px}.exam-group-list :deep(.el-checkbox){margin-right:0}
.visit-exams{display:grid;gap:8px;margin:12px 0}.visit-exams article{padding:12px;background:var(--bg-page);border:1px solid var(--line);border-radius:10px}.visit-exams article>div{display:flex;justify-content:space-between}.visit-exams article>div span{color:var(--accent);font-size:13px}.visit-exams ul{margin:8px 0 0;padding-left:18px;color:var(--ink-secondary);font-size:13px;line-height:1.8}.visit-exams em{font-style:normal;color:var(--ink-primary)}

.money {
  color: var(--ink-primary);
  font-variant-numeric: tabular-nums;
  font-weight: 680;
}

.muted {
  color: var(--ink-secondary);
  font-size: 13px;
}

.history-title {
  display: flex;
  gap: 8px;
  align-items: baseline;
  font-size: 13px;
}

.history-body {
  font-size: 13px;
}

.history-item {
  margin-top: 4px;
  color: #606266;
}

@media (max-width: 900px) {
  .layout {
    flex-direction: column;
  }

  .side {
    width: 100%;
  }
}

@media (max-width: 640px) {
  .visit-page {
    padding-bottom: 132px;
  }

  .visit-context {
    align-items: flex-start;
    text-align: left;
  }

  .submit-bar {
    position: fixed;
    right: 12px;
    bottom: 12px;
    left: 12px;
    align-items: stretch;
    flex-direction: column;
  }

  .submit-summary {
    align-items: flex-start;
  }

  .submit-actions {
    display: grid;
    grid-template-columns: 1fr 1fr;
  }

  .submit-actions :deep(.el-button) {
    width: 100%;
    min-height: 44px;
    margin-left: 0;
  }
}
</style>
