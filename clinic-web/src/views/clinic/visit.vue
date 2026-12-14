<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { clinicApi } from '../../api/clinic'

const route = useRoute()
const router = useRouter()
const regId = Number(route.params.regId)

const loading = ref(false)
const starting = ref(false)
const submitting = ref(false)
const detail = ref(null)

const diagnosis = ref('')
const advice = ref('')
const rows = ref([])
const medicineOptions = ref([])
const medicinePool = reactive({})
const searching = ref(false)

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
  } finally {
    loading.value = false
  }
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
  return { medicineId: null, spec: '', price: 0, quantity: 1, dosage: '', frequency: 'bid', days: 3 }
}

function addRow() {
  rows.value.push(defaultRow())
}

function removeRow(index) {
  rows.value.splice(index, 1)
}

function onMedicineChange(row) {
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
  if (!diagnosis.value.trim()) {
    ElMessage.warning('请填写诊断')
    return
  }
  if (!rows.value.length) {
    ElMessage.warning('请至少添加一种药品')
    return
  }
  if (rows.value.some((row) => !row.medicineId)) {
    ElMessage.warning('存在未选择药品的明细行')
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
  await Promise.all([load(), searchMedicine('')])
})
</script>

<template>
  <div v-loading="loading" class="visit-page">
    <el-page-header content="接诊详情" @back="router.push('/clinic/queue')" />

    <el-card v-if="reg" shadow="never" class="patient-card">
      <div class="patient-head">
        <div class="patient-name">
          {{ reg.patientName }}
          <span class="muted">{{ reg.patientGender === 1 ? '男' : '女' }}</span>
          <el-tag :type="STATUS[reg.visitStatus]?.type" size="small" style="margin-left: 8px">
            {{ STATUS[reg.visitStatus]?.text }}
          </el-tag>
        </div>
        <div class="muted">
          {{ reg.regNo }} · {{ reg.deptName }} · {{ reg.doctorName }} · {{ reg.workDate }} {{ reg.timeSlot }}
        </div>
      </div>
      <div class="patient-meta">
        <span>身份证：{{ reg.idCard || '—' }}</span>
        <span>手机号：{{ reg.patientPhone || '—' }}</span>
        <span>挂号时间：{{ reg.regTime }}</span>
      </div>
      <el-alert
        v-if="reg.allergyHistory"
        type="error"
        :closable="false"
        :title="`过敏史：${reg.allergyHistory}`"
        class="allergy"
      />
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
            <el-form-item label="诊断" required>
              <el-input v-model="diagnosis" type="textarea" :rows="2" maxlength="255" show-word-limit placeholder="如 急性上呼吸道感染" />
            </el-form-item>
            <el-form-item label="医嘱">
              <el-input v-model="advice" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="如 多饮水，注意休息，症状加重及时复诊" />
            </el-form-item>
          </el-form>

          <div class="prescribe-head">
            <span>处方明细</span>
            <el-button v-permission="'clinic:prescribe'" size="small" @click="addRow">添加药品</el-button>
          </div>

          <el-table :data="rows" border size="small">
            <el-table-column label="药品" min-width="220">
              <template #default="{ row }">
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
            <el-button @click="addRow">添加药品</el-button>
            <el-button
              v-permission="'clinic:prescribe'"
              type="primary"
              :loading="submitting"
              @click="submit"
            >
              提交处方
            </el-button>
          </div>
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
              title="处方已提交，状态为「待缴费」，请引导患者前往收费窗口。"
              style="margin-top: 12px"
            />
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
  margin: 12px 0;
}

.patient-head {
  display: flex;
  align-items: baseline;
  gap: 12px;
  flex-wrap: wrap;
}

.patient-name {
  font-size: 16px;
  font-weight: 600;
}

.patient-meta {
  display: flex;
  gap: 18px;
  margin-top: 8px;
  font-size: 13px;
  color: #606266;
  flex-wrap: wrap;
}

.allergy {
  margin-top: 10px;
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
  margin: 6px 0 10px;
  font-weight: 600;
}

.submit-bar {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 12px;
}

.money {
  color: #f56c6c;
  font-weight: 600;
}

.muted {
  color: #909399;
  font-size: 12px;
}

.history-title {
  display: flex;
  gap: 8px;
  align-items: baseline;
  font-size: 13px;
}

.history-body {
  font-size: 12px;
}

.history-item {
  margin-top: 4px;
  color: #606266;
}
</style>
