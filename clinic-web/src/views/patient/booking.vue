<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { patientApi } from '../../api/patient'
import PatientPageIntro from '../../components/PatientPageIntro.vue'

const router = useRouter()

const date = ref(today())
const departments = ref([])
const deptId = ref(null)
const doctors = ref([])
const loading = ref(false)
const submitting = ref(false)
const picked = ref(null)

const selectedDept = computed(() => departments.value.find((d) => d.id === deptId.value))

function today() {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

async function loadDepartments() {
  departments.value = (await patientApi.departments()) || []
  if (!deptId.value && departments.value.length) {
    deptId.value = departments.value[0].id
  }
}

async function loadSchedules() {
  if (!deptId.value) {
    doctors.value = []
    return
  }
  loading.value = true
  try {
    doctors.value = (await patientApi.schedules({ deptId: deptId.value, date: date.value })) || []
  } finally {
    loading.value = false
  }
}

function choose(doctor, slot) {
  picked.value = { doctor, slot }
}

function isPicked(slot) {
  return picked.value?.slot?.id === slot.id
}

async function submit() {
  if (!picked.value) {
    ElMessage.warning('请先选择医生与就诊时段')
    return
  }
  submitting.value = true
  try {
    const vo = await patientApi.createRegistration(picked.value.slot.id)
    ElMessage.success(`挂号成功，挂号单号 ${vo.regNo}`)
    picked.value = null
    await loadSchedules()
    router.push('/patient/appointments')
  } finally {
    submitting.value = false
  }
}

watch([deptId, date], () => {
  picked.value = null
  loadSchedules()
})

onMounted(async () => {
  await loadDepartments()
  await loadSchedules()
})
</script>

<template>
  <div class="patient-booking">
    <PatientPageIntro
      eyebrow="Appointment"
      title="选择医生与时间"
      description="先选科室和就诊日期，再从有余号的时段中确认。挂号成功后会跳转到“我的挂号”。"
    >
      <el-button @click="router.push('/patient/appointments')">查看我的挂号</el-button>
    </PatientPageIntro>

    <div class="layout">
    <div class="main">
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <span>选择科室与号源</span>
            <el-date-picker
              v-model="date"
              type="date"
              value-format="YYYY-MM-DD"
              :clearable="false"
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
          <el-empty v-if="!departments.length" description="暂无可挂号科室" :image-size="50" />
        </div>

        <div v-loading="loading" class="doctor-area">
          <div v-for="doctor in doctors" :key="doctor.doctorId" class="doctor-card">
            <div class="doctor-head">
              <span class="doctor-name">{{ doctor.doctorName }}</span>
              <el-tag size="small" type="info">{{ doctor.title || '医师' }}</el-tag>
              <span class="muted">擅长：{{ doctor.specialty || '普通门诊' }}</span>
            </div>
            <div class="slots">
              <el-button
                v-for="s in doctor.slots"
                :key="s.id"
                size="small"
                :type="isPicked(s) ? 'primary' : 'default'"
                :disabled="s.status !== 1 || s.remainNum === 0"
                @click="choose(doctor, s)"
              >
                {{ s.timeSlot }}（余 {{ s.remainNum }}）
              </el-button>
            </div>
          </div>
          <el-empty
            v-if="!loading && !doctors.length"
            :description="`${selectedDept?.name || ''} 该日暂无号源`"
            :image-size="70"
          />
        </div>
      </el-card>
    </div>

    <div class="side">
      <el-card shadow="never">
        <template #header>挂号确认</template>
        <div class="field">
          <span class="label">科室</span>
          <span v-if="selectedDept" class="value">{{ selectedDept.name }}</span>
          <span v-else class="placeholder">未选择</span>
        </div>
        <div class="field">
          <span class="label">医生</span>
          <span v-if="picked" class="value">{{ picked.doctor.doctorName }}（{{ picked.doctor.title }}）</span>
          <span v-else class="placeholder">未选择号源</span>
        </div>
        <div class="field">
          <span class="label">就诊时间</span>
          <span v-if="picked" class="value">{{ date }} {{ picked.slot.timeSlot }}</span>
          <span v-else class="placeholder">未选择号源</span>
        </div>
        <div class="field">
          <span class="label">挂号费</span>
          <span class="money">{{ picked ? `¥${Number(picked.slot.regFee).toFixed(2)}` : '—' }}</span>
        </div>

        <el-button
          type="primary"
          size="large"
          style="width: 100%; margin-top: 8px"
          :loading="submitting"
          :disabled="!picked"
          @click="submit"
        >
          确认挂号
        </el-button>
        <p class="tip">挂号成功后请按时到院就诊，待接诊状态下可自助退号。</p>
      </el-card>
    </div>
  </div>
  </div>
</template>

<style scoped>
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
  width: 300px;
  flex: none;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.card-head > span,
.side :deep(.el-card__header) {
  color: var(--patient-ink);
  font-family: var(--patient-font-display);
  font-size: 19px;
  font-weight: 650;
}

.dept-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.dept-card {
  width: 122px;
  padding: 13px 10px;
  background: #f6f7f2;
  border: 1px solid var(--patient-line);
  border-radius: 13px;
  cursor: pointer;
  text-align: center;
  transition: border-color 0.18s ease, background-color 0.18s ease, transform 0.18s ease;
}

.dept-card:hover {
  border-color: #8eb5ac;
  transform: translateY(-2px);
}

.dept-card.active {
  color: #fff;
  background: var(--patient-teal);
  border-color: var(--patient-teal);
}

.dept-name {
  font-weight: 700;
}

.dept-loc {
  margin-top: 4px;
  font-size: 12px;
  color: var(--patient-muted);
}

.dept-card.active .dept-loc {
  color: #cce3df;
}

.doctor-area {
  margin-top: 12px;
  min-height: 160px;
}

.doctor-card {
  padding: 15px;
  margin-bottom: 10px;
  background: #fbfcf8;
  border: 1px solid var(--patient-line);
  border-radius: 14px;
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

.slots .el-button {
  margin-left: 0;
}

.field {
  display: flex;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px dashed var(--patient-line);
  font-size: 13px;
}

.label {
  color: var(--patient-muted);
}

.value {
  font-weight: 500;
}

.placeholder {
  color: #9aaaa6;
}

.money {
  color: var(--patient-orange-deep);
  font-weight: 600;
}

.muted {
  color: var(--patient-muted);
  font-size: 12px;
}

.tip {
  margin: 10px 0 0;
  font-size: 12px;
  color: var(--patient-muted);
  line-height: 1.6;
}

@media (min-width: 921px) {
  .side {
    position: sticky;
    top: 98px;
  }
}

@media (max-width: 920px) {
  .layout {
    flex-direction: column;
  }

  .main,
  .side {
    width: 100%;
  }
}

@media (max-width: 560px) {
  .card-head {
    align-items: flex-start;
    flex-direction: column;
    gap: 10px;
  }

  .dept-row {
    display: grid;
    grid-template-columns: 1fr 1fr;
  }

  .dept-card {
    width: 100%;
  }

  .doctor-head {
    align-items: flex-start;
    flex-wrap: wrap;
  }

  .doctor-head .muted {
    flex-basis: 100%;
  }

  .slots {
    display: grid;
    grid-template-columns: 1fr 1fr;
  }

  .slots .el-button {
    width: 100%;
    margin: 0;
  }
}
</style>
