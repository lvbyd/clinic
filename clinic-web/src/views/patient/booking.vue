<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { patientApi } from '../../api/patient'
import { experienceApi } from '../../api/experience'
import { usePatientStore } from '../../store/patient'
import { disablePastDate, formatVisitTime, groupSlots, isSlotCurrent, isSlotExpired, localDateKey } from '../../utils/schedule'
import bookingPhoto from '../../assets/illustrations/booking.webp'
import successIllustration from '../../assets/illustrations/success.webp'
import AppEmptyState from '../../components/AppEmptyState.vue'

const router = useRouter()
const route = useRoute()
const patientStore = usePatientStore()

const date = ref(today())
const departments = ref([])
const deptId = ref(null)
const doctors = ref([])
const loading = ref(true)
const submitting = ref(false)
const picked = ref(null)
const favorites = ref([])
const myDoctorsOnly = ref(false)
const favoritesAvailable = ref(true)
const departmentError = ref('')
const scheduleError = ref('')
const findingRecent = ref(false)
const successVisible = ref(false)
const successRegistration = ref(null)
let scheduleRequestSeq = 0

const selectedDept = computed(() => departments.value.find((d) => d.id === deptId.value))
const visibleDoctors = computed(() => myDoctorsOnly.value
  ? doctors.value.filter(doctor => favorites.value.some(item => item.doctorId === doctor.doctorId))
  : doctors.value)

function today() {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

async function loadDepartments() {
  departmentError.value = ''
  try {
    departments.value = (await patientApi.departments()) || []
    if (!deptId.value && departments.value.length) {
      const preferred = departments.value.find(item => item.name === route.query.deptName)
        || departments.value.find(item => String(item.id) === String(route.query.deptId))
      deptId.value = (preferred || departments.value[0]).id
    }
  } catch {
    departments.value = []
    departmentError.value = '暂无法加载科室，请稍后重试'
  }
}

async function loadSchedules() {
  const requestSeq = ++scheduleRequestSeq
  if (!deptId.value) {
    doctors.value = []
    loading.value = false
    return
  }
  const requestDept = deptId.value
  const requestDate = date.value
  loading.value = true
  scheduleError.value = ''
  try {
    const rows = (await patientApi.schedules({ deptId: requestDept, date: requestDate })) || []
    if (requestSeq !== scheduleRequestSeq) return
    doctors.value = route.query.doctorName
      ? [...rows].sort((left, right) =>
        Number(right.doctorName === route.query.doctorName) -
        Number(left.doctorName === route.query.doctorName))
      : rows
  } catch {
    if (requestSeq === scheduleRequestSeq) {
      doctors.value = []
      scheduleError.value = '暂无法加载号源，请稍后重试'
    }
  } finally {
    if (requestSeq === scheduleRequestSeq) loading.value = false
  }
}

function handleDateChange(value) {
  const normalized = typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)
    ? value
    : today()
  date.value = normalized
  picked.value = null
}

function choose(doctor, slot) {
  if (isSlotExpired(date.value, slot.timeSlot)) {
    ElMessage.warning('该时段已经开始，请选择其他时段')
    return
  }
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
    successRegistration.value = vo
    successVisible.value = true
  } finally {
    submitting.value = false
  }
}

function isFavorite(doctorId) {
  return favorites.value.some(item => item.doctorId === doctorId)
}

async function toggleFavorite(doctor) {
  try {
    if (isFavorite(doctor.doctorId)) {
      await experienceApi.unfavorite(doctor.doctorId)
    } else {
      await experienceApi.favorite(doctor.doctorId)
    }
    favorites.value = await experienceApi.favorites()
  } catch {
    // 收藏失败不影响选科室和挂号主流程
  }
}

async function loadFavorites() {
  try {
    favorites.value = await experienceApi.favorites({ silent: true })
    favoritesAvailable.value = true
  } catch {
    favorites.value = []
    myDoctorsOnly.value = false
    favoritesAvailable.value = false
  }
}

async function jumpToNearestAvailable() {
  if (!deptId.value || findingRecent.value) return
  findingRecent.value = true
  try {
    const today = new Date()
    for (let offset = 0; offset < 14; offset++) {
      const target = new Date(today)
      target.setDate(today.getDate() + offset)
      const targetKey = localDateKey(target)
      try {
        const rows = await patientApi.schedules({ deptId: deptId.value, date: targetKey })
        const available = rows.some(row => row.slots?.some(slot =>
          slot.status === 1 && slot.remainNum > 0 && !isSlotExpired(targetKey, slot.timeSlot)
        ))
        if (available) {
          date.value = targetKey
          picked.value = null
          ElMessage.success(`已为您跳到最近有号日期：${targetKey}`)
          return
        }
      } catch {
        // 单个日期失败时继续寻找下一个有号日期
      }
    }
    ElMessage.info('该科室未来 14 天暂时没有可预约号源')
  } finally {
    findingRecent.value = false
  }
}

watch([deptId, date], () => {
  picked.value = null
  loadSchedules()
})

onMounted(async () => {
  const favoritesTask = loadFavorites()
  await loadDepartments()
  if (departmentError.value) {
    loading.value = false
    await favoritesTask
    return
  }
  if (route.query.doctorName && deptId.value) {
    let located = false
    for (let offset = 0; offset < 7 && !located; offset++) {
      const target = new Date()
      target.setDate(target.getDate() + offset)
      const pad = n => String(n).padStart(2, '0')
      const dateKey = `${target.getFullYear()}-${pad(target.getMonth() + 1)}-${pad(target.getDate())}`
      const rows = await patientApi.schedules({ deptId: deptId.value, date: dateKey }).catch(() => null)
      if (!rows) break
      if (rows.some(row => row.doctorName === route.query.doctorName && row.slots?.some(slot => slot.status === 1 && slot.remainNum > 0))) {
        date.value = dateKey
        located = true
      }
    }
    if (!located) {
      ElMessage.info('该医生未来 7 天暂无可约号源，已为您展示同科室其他医生')
    }
  }
  await loadSchedules()
  await favoritesTask
})
</script>

<template>
  <div class="patient-booking">
    <section class="booking-banner">
      <img :src="bookingPhoto" alt="在线预约挂号医疗插画" width="1600" height="1066" loading="lazy" decoding="async" />
      <div class="booking-banner-copy">
        <h1>在线挂号</h1>
        <p>先选科室与日期，再确认仍有号源的医生时段。</p>
        <el-button @click="router.push('/patient/appointments')">查看我的挂号</el-button>
      </div>
    </section>

    <div class="layout">
    <div class="main">
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <span>选择科室与号源</span>
            <el-button
              v-if="favoritesAvailable"
              :type="myDoctorsOnly ? 'primary' : 'default'"
              plain
              @click="myDoctorsOnly = !myDoctorsOnly"
            >
              {{ myDoctorsOnly ? '正在看：我的医生' : '只看我的医生' }}
            </el-button>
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
          <AppEmptyState v-if="!loading && !departments.length" compact title="暂无可挂号科室" description="请稍后重试或联系门诊服务台。" />
        </div>

        <div v-loading="loading" class="doctor-area">
          <div v-for="doctor in visibleDoctors" :key="doctor.doctorId" class="doctor-card">
            <div class="doctor-head">
              <button
                v-if="favoritesAvailable"
                type="button"
                class="favorite-star"
                :class="{ active: isFavorite(doctor.doctorId) }"
                :aria-label="isFavorite(doctor.doctorId) ? '取消收藏医生' : '收藏医生'"
                @click="toggleFavorite(doctor)"
              >{{ isFavorite(doctor.doctorId) ? '★' : '☆' }}</button>
              <span class="doctor-name">{{ doctor.doctorName }}</span>
              <el-tag size="small" type="info">{{ doctor.title || '医师' }}</el-tag>
              <el-tag size="small" type="success">
                余 {{ doctor.slots.reduce((sum, slot) => sum + Number(slot.remainNum || 0), 0) }} 号
              </el-tag>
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
                    :disabled="s.status !== 1 || s.remainNum === 0 || isSlotExpired(date, s.timeSlot)"
                    :class="{ 'slot-current': isSlotCurrent(date, s.timeSlot) }"
                    @click="choose(doctor, s)"
                  >
                    {{ formatVisitTime('', s.timeSlot) }} · ¥{{ Number(s.regFee || 0).toFixed(2) }}（余 {{ s.remainNum }}）
                  </el-button>
                </div>
              </div>
            </div>
          </div>
          <AppEmptyState
            v-if="!loading && (!departments.length || !visibleDoctors.length)"
            :title="departmentError || scheduleError || `${selectedDept?.name || ''} 该日暂无号源`"
            description="可以换一个日期，或查看同科室其他医生。"
          >
            <el-button
              v-if="departmentError"
              type="primary"
              @click="loadDepartments().then(loadSchedules)"
            >
              重新加载
            </el-button>
            <el-button v-else-if="scheduleError" type="primary" @click="loadSchedules">
              重新加载
            </el-button>
            <el-button
              v-else-if="favoritesAvailable && myDoctorsOnly && doctors.length"
              type="primary"
              @click="myDoctorsOnly = false"
            >
              查看同科室其他医生
            </el-button>
            <el-button
              v-else
              type="primary"
              :loading="findingRecent"
              @click="jumpToNearestAvailable"
            >
              跳到最近有号日期
            </el-button>
          </AppEmptyState>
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
          <span class="label">就诊人</span>
          <span class="value">{{ patientStore.selectedLabel }}</span>
        </div>
        <div class="field">
          <span class="label">医生</span>
          <span v-if="picked" class="value">{{ picked.doctor.doctorName }}（{{ picked.doctor.title }}）</span>
          <span v-else class="placeholder">未选择号源</span>
        </div>
        <div class="field">
          <span class="label">就诊时间</span>
          <span v-if="picked" class="value">{{ formatVisitTime(date, picked.slot.timeSlot) }}</span>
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

  <el-dialog v-model="successVisible" title="挂号成功" width="min(520px, 92vw)" class="success-dialog">
    <div class="success-result">
      <img :src="successIllustration" alt="挂号成功插画" loading="lazy" decoding="async" />
      <h2>预约已经安排好</h2>
      <p v-if="successRegistration">
        {{ successRegistration.deptName }} · {{ successRegistration.doctorName }}，{{ formatVisitTime(successRegistration.workDate, successRegistration.timeSlot) }}。请按时到院并在就诊日签到。
      </p>
    </div>
    <template #footer>
      <el-button @click="successVisible = false; router.push('/patient/booking')">继续挂号</el-button>
      <el-button type="primary" @click="router.push('/patient/appointments')">查看我的挂号</el-button>
    </template>
  </el-dialog>
  </div>
</template>

<style scoped>
.success-result{display:flex;align-items:center;flex-direction:column;text-align:center}
.success-result img{display:block;width:min(240px,70vw);height:auto;object-fit:contain}
.success-result h2{margin:8px 0;color:var(--patient-ink);font-size:22px}
.success-result p{max-width:420px;margin:0;color:var(--patient-muted);line-height:1.7}
.favorite-star {
  width: 32px;
  height: 32px;
  color: #9baba8;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 50%;
  font-size: 23px;
  line-height: 1;
}

.favorite-star.active {
  color: #e39a22;
  background: #fff4dd;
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
  background: #f6f9fd;
  border: 1px solid var(--patient-line);
  border-radius: 13px;
  cursor: pointer;
  text-align: center;
  transition: border-color 0.18s ease, background-color 0.18s ease, transform 0.18s ease;
}

.dept-card:hover {
  border-color: #8fbaff;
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
  color: #d9e9ff;
}

.doctor-area {
  margin-top: 12px;
  min-height: 160px;
}

.doctor-card {
  padding: 15px;
  margin-bottom: 10px;
  background: #f8fbff;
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

.slot-groups {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.slot-group-label {
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--patient-muted);
}

.slots .el-button {
  margin-left: 0;
}

.slots .slot-current {
  border-color: var(--patient-teal);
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
    display: flex;
    flex-wrap: nowrap;
    gap: 8px;
    padding-bottom: 6px;
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
  }

  .slots .el-button {
    flex: none;
    margin: 0;
  }
}

.booking-banner {
  position: relative;
  height: 210px;
  margin-bottom: 16px;
  overflow: hidden;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-hero);
}

.booking-banner > img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: 30% center;
}

.booking-banner-copy {
  position: absolute;
  top: 0;
  right: 0;
  bottom: 0;
  display: flex;
  width: 48%;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  padding: 24px;
  background: linear-gradient(90deg, transparent, rgba(244, 247, 251, 0.96) 24%, #fff);
}

.booking-banner-copy h1 {
  margin: 0;
  color: var(--ink-primary);
  font-family: var(--patient-title-font);
  font-size: 28px;
}

.booking-banner-copy p {
  margin: 8px 0 14px;
  color: var(--ink-secondary);
  font-size: 14px;
  line-height: 1.6;
}

@media (max-width: 680px) {
  .booking-banner {
    height: 140px;
  }

  .booking-banner-copy {
    width: 58%;
    padding: 14px;
  }

  .booking-banner-copy h1 {
    font-size: 22px;
  }

  .booking-banner-copy p {
    margin: 4px 0 8px;
    font-size: 13px;
  }
}
</style>
