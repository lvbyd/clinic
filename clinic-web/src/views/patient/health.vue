<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as echarts from 'echarts'
import { experienceApi } from '../../api/experience'
import { usePatientStore } from '../../store/patient'
import AppEmptyState from '../../components/AppEmptyState.vue'
import triageIllustration from '../../assets/illustrations/triage.webp'
import selfExamIllustration from '../../assets/illustrations/self-exam.webp'
import consultationIllustration from '../../assets/illustrations/consultation.webp'
import archiveIllustration from '../../assets/illustrations/health-management.webp'

const route = useRoute()
const router = useRouter()
const patientStore = usePatientStore()
const feature = computed(() => route.meta.feature)
const loading = ref(true)
const chartRef = ref()
let chart

// 症状自查
const options = ref({})
const bodyPart = ref('')
const selectedSymptoms = ref([])
const triageResult = ref(null)
const bodyParts = computed(() => Object.keys(options.value))

// 自助开单
const examItems = ref([])
const pickedItems = ref([])
const confirmRepeat = ref(false)
const createdOrder = ref(null)
const examTotal = computed(() => examItems.value.filter(i => pickedItems.value.includes(i.id))
  .reduce((sum, item) => sum + Number(item.price), 0))

// 在线复诊
const consultDoctors = ref([])
const consultations = ref([])
const chatOpen = ref(false)
const activeConsult = ref(null)
const chatMessages = ref([])
const chatText = ref('')
const startOpen = ref(false)
const startForm = reactive({ doctorId: null, content: '' })

// 健康档案
const archive = ref([])
const records = ref([])
const recordType = ref('血压')
const recordForm = reactive({ value1: '', value2: '', measuredAt: '', note: '' })
const reminders = ref([])
const reminderForm = reactive({ prescriptionId: null, time: '08:00' })
const dispensedPrescriptions = computed(() => {
  const map = new Map()
  archive.value.flatMap(v => v.prescriptions || []).filter(p => p.status >= 3)
    .forEach(p => map.set(p.prescriptionId, { id: p.prescriptionId, label: `${p.presNo} · ${p.medicineName}` }))
  return [...map.values()]
})

async function load() {
  loading.value = true
  try {
    if (feature.value === 'triage') {
      options.value = (await experienceApi.triageOptions()).tree
      triageResult.value = null
    } else if (feature.value === 'self-exam') {
      examItems.value = await experienceApi.selfExamItems()
    } else if (feature.value === 'consultation') {
      const [doctorResult, consultResult] = await Promise.allSettled([
        experienceApi.consultationDoctors(), experienceApi.consultations()
      ])
      consultDoctors.value = doctorResult.status === 'fulfilled' ? doctorResult.value : []
      consultations.value = consultResult.status === 'fulfilled' ? consultResult.value : []
    } else if (feature.value === 'archive') {
      const archiveResult = await Promise.allSettled([experienceApi.archive()])
      archive.value = archiveResult[0].status === 'fulfilled' ? archiveResult[0].value : []
      await loadRecords()
      try {
        reminders.value = await experienceApi.reminders()
      } catch {
        reminders.value = []
      }
    }
  } catch {
    if (feature.value === 'triage') options.value = {}
    if (feature.value === 'self-exam') examItems.value = []
  } finally {
    loading.value = false
    if (feature.value === 'archive') {
      chart?.dispose()
      chart = null
      await nextTick()
      drawTrend()
    }
  }
}

async function runTriage() {
  if (!selectedSymptoms.value.length) return ElMessage.warning('请至少选择一个症状')
  triageResult.value = await experienceApi.triage(selectedSymptoms.value)
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

async function submitSelfExam() {
  if (!pickedItems.value.length) return ElMessage.warning('请选择检查项目')
  try {
    createdOrder.value = await experienceApi.selfExamOrder({
      itemIds: pickedItems.value, confirmRepeat: confirmRepeat.value
    })
  } catch (error) {
    if (String(error.message).includes('7 天内')) confirmRepeat.value = true
    throw error
  }
}

async function payCreated() {
  await ElMessageBox.confirm(`确认使用微信支付 ¥${examTotal.value.toFixed(2)}？`, '缴纳检查费', {
    confirmButtonText: '确认支付', cancelButtonText: '稍后支付', type: 'info'
  })
  await experienceApi.paySelfExam(createdOrder.value)
  ElMessage.success('缴费成功，检查单已进入待检查队列')
  pickedItems.value = []
  createdOrder.value = null
  await load()
}

function startConsult(doctor) {
  startForm.doctorId = doctor.doctorId
  startForm.content = ''
  startOpen.value = true
}

async function createConsultation() {
  if (startForm.content.trim().length < 5) return ElMessage.warning('请较完整地描述本次病情')
  const id = await experienceApi.startConsultation(startForm)
  startOpen.value = false
  await load()
  await openChat({ id })
}

async function openChat(item) {
  activeConsult.value = item
  chatMessages.value = (await experienceApi.consultationMessages(item.id)).messages
  chatOpen.value = true
}

async function sendMessage() {
  if (!chatText.value.trim()) return
  await experienceApi.consultationMessage(activeConsult.value.id, chatText.value.trim())
  chatText.value = ''
  await openChat(activeConsult.value)
  await load()
}

async function addRecord() {
  if (!recordForm.value1) return ElMessage.warning('请填写测量值')
  await experienceApi.addHealthRecord({
    type: recordType.value,
    value1: recordForm.value1,
    value2: recordType.value === '血压' ? recordForm.value2 : null,
    measuredAt: recordForm.measuredAt || undefined,
    note: recordForm.note
  })
  Object.assign(recordForm, { value1: '', value2: '', measuredAt: '', note: '' })
  await loadRecords()
  ElMessage.success('健康记录已保存')
}

async function loadRecords() {
  try {
    records.value = await experienceApi.healthRecords(recordType.value)
  } catch {
    records.value = []
  }
  await nextTick()
  drawTrend()
}

async function saveReminder() {
  if (!reminderForm.prescriptionId) return ElMessage.warning('请选择已发药处方')
  await experienceApi.saveReminder({ prescriptionId: reminderForm.prescriptionId, time: reminderForm.time })
  reminders.value = await experienceApi.reminders()
  ElMessage.success('用药提醒已保存')
}

function drawTrend() {
  if (!chartRef.value) return
  if (!chart) chart = echarts.init(chartRef.value)
  const ordered = [...records.value].reverse()
  const series = recordType.value === '血压'
    ? [{ name: '收缩压', type: 'line', data: ordered.map(r => r.value1), smooth: true },
       { name: '舒张压', type: 'line', data: ordered.map(r => r.value2), smooth: true }]
    : [{ name: recordType.value, type: 'line', data: ordered.map(r => r.value1), smooth: true }]
  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { top: 0 },
    grid: { left: 45, right: 20, bottom: 38, top: 42 },
    xAxis: { type: 'category', data: ordered.map(r => String(r.measuredAt).slice(5, 10)) },
    yAxis: { type: 'value', scale: true },
    series: series.map(s => ({ ...s, symbolSize: 7, lineStyle: { width: 3 } }))
  }, true)
}

function switchFeature(path) {
  router.push(path)
}

watch(feature, load)
watch(recordType, loadRecords)
watch(() => patientStore.selectedPatientId, load)
onMounted(load)
onBeforeUnmount(() => chart?.dispose())
</script>

<template>
  <section class="patient-feature health-page" v-loading="loading">
    <nav class="feature-tabs" aria-label="健康服务">
      <button :class="{ active: feature === 'triage' }" @click="switchFeature('/patient/triage')">症状自查</button>
      <button :class="{ active: feature === 'self-exam' }" @click="switchFeature('/patient/self-exam')">自助开单</button>
      <button :class="{ active: feature === 'consultation' }" @click="switchFeature('/patient/consultation')">在线复诊</button>
      <button :class="{ active: feature === 'archive' }" @click="switchFeature('/patient/archive')">健康档案</button>
    </nav>

    <!-- 三步症状自查 -->
    <el-skeleton v-if="loading" :rows="6" animated aria-label="健康服务加载中" />
    <template v-else-if="feature === 'triage'">
      <figure class="feature-illustration"><img :src="triageIllustration" alt="症状自查导诊插画" loading="lazy" decoding="async" /></figure>
      <header class="feature-head"><h1>症状自查</h1><p>按身体部位选择症状，获得就诊科室建议。</p></header>
      <div class="steps"><span :class="{ on: !bodyPart }">1 选部位</span><span :class="{ on: bodyPart && !selectedSymptoms.length }">2 选症状</span><span :class="{ on: triageResult }">3 看结果</span></div>
      <div v-if="triageResult" class="result-panel" :class="{ emergency: triageResult.emergency }">
        <el-alert v-if="triageResult.emergency" title="可能属于急症，请立即拨打 120 或前往急诊" type="error" :closable="false" show-icon />
        <h2>{{ triageResult.emergency ? '请立即寻求急救' : '建议就诊科室' }}</h2>
        <p>{{ triageResult.advice }}</p>
        <div class="recommend-grid">
          <article v-for="dept in triageResult.recommendations" :key="dept.deptId">
            <h3>{{ dept.deptName }}</h3><p>{{ dept.location }} · 命中 {{ dept.hits }} 项</p>
            <el-button type="primary" @click="router.push({ path: '/patient/booking', query: { deptId: dept.deptId } })">一键挂号</el-button>
          </article>
        </div>
        <el-button @click="triageResult = null">重新自查</el-button>
      </div>
      <template v-else>
        <h2>哪里不舒服？</h2>
        <div class="choice-grid">
          <button v-for="part in bodyParts" :key="part" :class="{ picked: bodyPart === part }" @click="bodyPart = part; selectedSymptoms = []">{{ part }}</button>
        </div>
        <div v-if="bodyPart" class="symptom-box">
          <h2>选择相关症状（可多选）</h2>
          <el-checkbox-group v-model="selectedSymptoms">
            <el-checkbox-button v-for="symptom in options[bodyPart]" :key="symptom.id" :value="symptom.symptom">{{ symptom.symptom }}</el-checkbox-button>
          </el-checkbox-group>
          <el-button type="primary" @click="runTriage">查看建议</el-button>
        </div>
      </template>
      <p class="disclaimer">自查结果不能替代医生诊断，如有胸痛、呼吸困难等急症请立即拨打 120。</p>
    </template>

    <!-- 自助开单 -->
    <template v-else-if="feature === 'self-exam'">
      <figure class="feature-illustration"><img :src="selfExamIllustration" alt="自助检查开单插画" loading="lazy" decoding="async" /></figure>
      <header class="feature-head"><h1>自助检查开单</h1><p>常规检验无需挂号。选择项目、确认缴费后直接到检验科检查。</p></header>
      <el-alert title="自助开单仅适用于常规复查，不适用于首次诊断或急症。异常结果建议挂号复诊。" type="warning" :closable="false" show-icon />
      <div class="exam-list">
        <label v-for="item in examItems" :key="item.id" class="exam-row">
          <el-checkbox v-model="pickedItems" :value="item.id" />
          <div><h3>{{ item.itemName }} <em v-if="item.fastingRequired">需空腹</em></h3><p>{{ item.specimen || '常规检验' }} · {{ item.itemCode }}</p></div>
          <strong>¥{{ Number(item.price).toFixed(2) }}</strong>
        </label>
      </div>
      <div class="checkout">
        <div><small>已选 {{ pickedItems.length }} 项</small><b>合计 ¥{{ examTotal.toFixed(2) }}</b></div>
        <el-button v-if="!createdOrder" type="primary" :disabled="!pickedItems.length" @click="submitSelfExam">一键开单</el-button>
        <el-button v-else type="primary" @click="payCreated">去缴费</el-button>
      </div>
      <el-checkbox v-model="confirmRepeat">7 天内重复项目，确认需要复查</el-checkbox>
      <p v-if="createdOrder" class="created-tip">检查单已创建（编号 {{ createdOrder }}），缴费后将自动进入检验科队列。</p>
    </template>

    <!-- 在线复诊 -->
    <template v-else-if="feature === 'consultation'">
      <figure class="feature-illustration"><img :src="consultationIllustration" alt="在线复诊插画" loading="lazy" decoding="async" /></figure>
      <header class="feature-head"><h1>在线复诊</h1><p>面向 180 天内面诊过的复诊患者，由原就诊医生图文回复。</p></header>
      <el-alert title="不适用于急症和初诊。胸痛、呼吸困难、意识改变等请立即拨打 120。" type="error" :closable="false" show-icon />
      <h2>选择原就诊医生</h2>
      <div class="doctor-grid">
        <article v-for="doctor in consultDoctors" :key="doctor.doctorId">
          <span class="doctor-avatar">{{ doctor.doctorName.slice(0,1) }}</span>
          <div><h3>{{ doctor.doctorName }} <small>{{ doctor.title }}</small></h3><p>{{ doctor.deptName }} · {{ doctor.specialty }}</p><small>最近面诊 {{ String(doctor.lastVisit).slice(0,10) }}</small></div>
          <el-button type="primary" @click="startConsult(doctor)">发起复诊</el-button>
        </article>
      </div>
      <AppEmptyState v-if="!loading && !consultDoctors.length" title="暂无可复诊医生" description="180 天内完成面诊后，可以向原就诊医生发起在线复诊。">
        <el-button type="primary" @click="router.push('/patient/booking')">预约面诊</el-button>
      </AppEmptyState>
      <h2>我的复诊</h2>
      <div class="consult-list">
        <button v-for="item in consultations" :key="item.id" @click="openChat(item)">
          <div><b>{{ item.doctorName }} · {{ item.deptName }}</b><p>{{ item.status }} · {{ String(item.lastMessageTime || item.createTime).slice(0,16) }}</p></div><span>进入对话 →</span>
        </button>
      </div>
    </template>

    <!-- 健康档案 -->
    <template v-else-if="feature === 'archive'">
      <figure class="feature-illustration"><img :src="archiveIllustration" alt="健康档案管理插画" loading="lazy" decoding="async" /></figure>
      <header class="feature-head"><h1>健康档案</h1><p>把每一次就诊、用药和检查按时间串联起来。</p></header>
      <el-tabs>
        <el-tab-pane label="就诊时间轴">
          <div class="timeline">
            <article v-for="visit in archive" :key="visit.registrationId">
              <time>{{ visit.visitDate }}</time><i /><div><h3>{{ visit.deptName }} · {{ visit.doctorName }}</h3><p>{{ visit.diagnosis || '未记录诊断' }} {{ visit.advice }}</p><el-collapse><el-collapse-item title="处方、检查与缴费详情"><p>处方：{{ (visit.prescriptions || []).map(p => `${p.medicineName} ×${p.quantity}`).join('、') || '无' }}</p><p>检查：{{ (visit.exams || []).map(e => e.itemName).join('、') || '无' }}</p><p>缴费：{{ (visit.charges || []).map(c => `¥${c.amount}`).join('、') || '无' }}</p></el-collapse-item></el-collapse></div>
            </article>
            <AppEmptyState v-if="!loading && !archive.length" title="暂无就诊记录" description="完成一次就诊后，这里会自动生成健康时间轴。" />
          </div>
        </el-tab-pane>
        <el-tab-pane label="健康趋势">
          <div class="record-form">
            <el-select v-model="recordType"><el-option v-for="t in ['血压','血糖','体重']" :key="t" :label="t" :value="t" /></el-select>
            <el-input v-model="recordForm.value1" :placeholder="recordType === '血压' ? '收缩压' : recordType === '血糖' ? '血糖 mmol/L' : '体重 kg'" />
            <el-input v-if="recordType === '血压'" v-model="recordForm.value2" placeholder="舒张压" />
            <el-input v-model="recordForm.measuredAt" type="datetime-local" />
            <el-button type="primary" @click="addRecord">保存记录</el-button>
          </div>
          <div ref="chartRef" class="trend-chart" />
          <AppEmptyState v-if="!loading && !records.length" compact title="暂无健康趋势" description="记录 3 次后趋势更清楚。" />
        </el-tab-pane>
        <el-tab-pane label="用药提醒">
          <div class="record-form"><el-select v-model="reminderForm.prescriptionId"><el-option v-for="p in dispensedPrescriptions" :key="p.id" :label="p.label" :value="p.id" /></el-select><el-input v-model="reminderForm.time" type="time" /><el-button type="primary" @click="saveReminder">保存每日提醒</el-button></div>
          <p v-for="r in reminders" :key="r.id" class="reminder-row">{{ String(r.remindTime).slice(0,5) }} · {{ r.medicines }}</p>
          <AppEmptyState v-if="!loading && !reminders.length" compact title="暂无用药提醒" description="处方发药后可设置每日站内提醒。" />
        </el-tab-pane>
      </el-tabs>
    </template>

    <el-dialog v-model="startOpen" title="发起在线复诊" width="min(560px,92vw)">
      <el-form label-position="top"><el-form-item label="本次需要咨询什么"><el-input v-model="startForm.content" type="textarea" :rows="5" placeholder="请描述当前症状、持续时间和用药情况" /></el-form-item></el-form>
      <template #footer><el-button @click="startOpen=false">取消</el-button><el-button type="primary" @click="createConsultation">发送给医生</el-button></template>
    </el-dialog>
    <el-dialog v-model="chatOpen" :title="`与 ${activeConsult?.doctorName || '医生'} 的复诊对话`" width="min(650px,94vw)">
      <div class="chat-box"><div v-for="m in chatMessages" :key="m.id" :class="['bubble', m.senderType === '患者' ? 'mine' : 'doctor']"><span>{{ m.senderType }}</span><p>{{ m.content }}</p></div></div>
      <div class="chat-input"><el-input v-model="chatText" type="textarea" :rows="2" placeholder="补充症状或用药反馈" @keydown.ctrl.enter="sendMessage" /><el-button type="primary" @click="sendMessage">发送</el-button></div>
    </el-dialog>
  </section>
</template>

<style scoped>
.health-page { max-width: 1120px; margin:0 auto; padding:24px 0 70px; }
.feature-tabs { display:flex; gap:6px; padding:5px; margin-bottom:28px; background:#e9f1fb; border-radius:12px; width:fit-content; }
.feature-tabs button { padding:10px 17px; color:var(--patient-muted); cursor:pointer; background:transparent; border:0; border-radius:9px; font:inherit; }
.feature-tabs button.active { color:#fff; background:var(--patient-teal); box-shadow:0 5px 12px rgba(18,83,76,.16); }
.feature-illustration { height:132px;margin:0 0 18px;overflow:hidden;background:#e8f1ff;border:1px solid var(--patient-line);border-radius:12px }
.feature-illustration img { display:block;width:100%;height:100%;object-fit:cover;object-position:center 38% }
.feature-head { margin-bottom:24px; }.eyebrow { margin:0; color:var(--patient-teal); font-size:12px; font-weight:800; letter-spacing:.16em; }
h1 { margin:4px 0 8px; font:700 36px/1.15 var(--patient-title-font); }.feature-head p:last-child { margin:0; color:var(--patient-muted); }
h2 { margin:28px 0 14px; font-size:19px; }.steps { display:flex; gap:8px; margin:26px 0; }.steps span { padding:7px 12px; color:var(--patient-muted); background:#e9f1fb; border-radius:99px; font-size:12px; }.steps .on { color:#fff; background:var(--patient-teal); }
.choice-grid { display:grid; grid-template-columns:repeat(4,1fr); gap:12px; }.choice-grid button { min-height:64px; cursor:pointer; background:#fff; border:1px solid var(--patient-line); border-radius:12px; font:inherit; }.choice-grid button.picked { color:var(--patient-teal); background:#eef5ff; border-color:var(--patient-teal); font-weight:800; }
.symptom-box { margin-top:24px; padding:24px; background:var(--patient-paper); border:1px solid var(--patient-line); border-radius:16px; }.symptom-box .el-checkbox-group { display:flex; gap:8px; flex-wrap:wrap; margin-bottom:22px; }.symptom-box :deep(.el-checkbox-button__inner) { border:1px solid var(--patient-line)!important; border-radius:9px!important; }
.disclaimer { margin-top:26px; padding:14px 18px; color:#80541c; background:#fff4de; border-radius:10px; }.result-panel { padding:25px; background:#fff; border:1px solid var(--patient-line); border-radius:16px; }.result-panel.emergency { border-color:#d95b4c; }.recommend-grid,.doctor-grid { display:grid; grid-template-columns:repeat(2,1fr); gap:14px; }.recommend-grid article,.doctor-grid article,.timeline article>div { padding:20px; background:var(--patient-paper); border:1px solid var(--patient-line); border-radius:14px; }.recommend-grid h3,.doctor-grid h3 { margin:0 0 6px; }.recommend-grid p,.doctor-grid p { color:var(--patient-muted); }
.exam-list { margin:20px 0; background:var(--patient-paper); border:1px solid var(--patient-line); border-radius:14px; }.exam-row { display:flex; align-items:center; gap:14px; padding:17px 20px; border-bottom:1px solid var(--patient-line); cursor:pointer; }.exam-row:last-child{border:0}.exam-row div{flex:1}.exam-row h3{margin:0;font-size:16px}.exam-row p{margin:4px 0 0;color:var(--patient-muted);font-size:13px}.exam-row em{padding:2px 6px;color:#a65b0e;background:#fff1d6;border-radius:5px;font:normal 11px sans-serif}.exam-row strong{color:#a13d2d}.checkout{display:flex;align-items:center;justify-content:space-between;padding:18px 20px;margin-bottom:12px;background:var(--patient-paper);border-radius:14px}.checkout div{display:flex;flex-direction:column}.checkout b{font-size:22px}.created-tip{color:#166a5d;font-weight:700}.doctor-grid article{display:flex;align-items:center;gap:13px}.doctor-avatar{display:grid;width:46px;height:46px;place-items:center;color:#fff;background:var(--patient-teal);border-radius:50%}.doctor-grid article div{flex:1}.consult-list button{display:flex;width:100%;justify-content:space-between;align-items:center;padding:17px 20px;margin-bottom:9px;color:inherit;text-align:left;cursor:pointer;background:#fff;border:1px solid var(--patient-line);border-radius:12px}.consult-list p{margin:4px 0 0;color:var(--patient-muted)}.timeline{display:flex;flex-direction:column}.timeline article{display:grid;grid-template-columns:110px 18px 1fr;gap:14px}.timeline time{padding-top:20px;color:var(--patient-muted)}.timeline i{position:relative;width:10px;height:10px;margin:25px 0 0 3px;background:var(--patient-teal);border-radius:50%}.timeline i:after{content:'';position:absolute;top:10px;left:3px;width:2px;height:calc(100% + 150px);background:#cfddda}.timeline h3{margin:0}.record-form{display:grid;grid-template-columns:repeat(5,1fr);gap:10px;margin-bottom:18px}.trend-chart{height:330px;margin-top:20px;background:#fff;border-radius:14px}.reminder-row{padding:13px 16px;background:#fff;border-bottom:1px solid var(--patient-line)}.chat-box{min-height:260px;max-height:430px;overflow:auto;padding:8px;background:#f3f6f5;border-radius:10px}.bubble{max-width:75%;margin:10px;padding:10px 13px;background:#fff;border-radius:12px}.bubble.mine{margin-left:auto;color:#fff;background:var(--patient-teal)}.bubble span{font-size:10px;opacity:.65}.bubble p{margin:4px 0 0;line-height:1.55}.chat-input{display:flex;gap:8px;align-items:flex-end;margin-top:12px}
@media(max-width:760px){.feature-tabs{width:100%;overflow:auto}.feature-tabs button{flex:1 0 auto}.choice-grid{grid-template-columns:repeat(2,1fr)}.recommend-grid,.doctor-grid{grid-template-columns:1fr}.timeline article{grid-template-columns:1fr}.timeline i{display:none}.record-form{grid-template-columns:1fr}.health-page{padding-inline:16px}}
</style>
