<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import { examApi } from '../../api/exam'
import { experienceApi } from '../../api/experience'
import { usePatientStore } from '../../store/patient'
import { usePatientNotificationStore } from '../../store/patientNotifications'
import examinationPhoto from '../../assets/illustrations/examination.webp'
import AppEmptyState from '../../components/AppEmptyState.vue'

const patientStore = usePatientStore()
const patientNotificationStore = usePatientNotificationStore()
const rows = ref([])
const loading = ref(true)
const active = ref('reports')
const status = { 1: '待缴费', 2: '待检查', 3: '检查中', 4: '已出报告', 5: '已取消', 6: '已退费' }
const abnormal = { 0: '正常', 1: '偏高', 2: '偏低', 3: '异常' }
const pending = computed(() => rows.value.filter(row => row.order.status === 1))
const waiting = computed(() => rows.value.filter(row => [2, 3].includes(row.order.status)))
const reports = computed(() => rows.value.filter(row => row.order.status === 4))
const shown = computed(() => active.value === 'pending' ? pending.value
  : active.value === 'waiting' ? waiting.value : reports.value)
const reportConclusion = computed(() => reportItem.value?.conclusion || '')

const payVisible = ref(false), paying = ref(false), current = ref(null), payType = ref(2)
const appointVisible = ref(false), appointRow = ref(null), appointDate = ref(tomorrow()), slots = ref([])
const appointReschedule = ref(false), appointSaving = ref(false)
const reportVisible = ref(false), reportItem = ref(null), reportRow = ref(null), trend = ref(null), trendChartRef = ref(), explanation = ref('')
let trendChart

function tomorrow() {
  const d = new Date(Date.now() + 86400000)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

async function load() {
  loading.value = true
  try {
    rows.value = await examApi.mine()
  } catch {
    rows.value = []
  } finally { loading.value = false }
}

function openPay(row) { current.value = row; payType.value = 2; payVisible.value = true }

async function submitPay() {
  if (!current.value) return
  paying.value = true
  try {
    const orderId = current.value.order.id
    await examApi.paySelf(orderId, payType.value)
    ElMessage.success('检查费已缴纳')
    payVisible.value = false
    active.value = 'waiting'
    await load()
    await Promise.allSettled([
      patientStore.loadSummary({ force: true, silent: true }),
      patientNotificationStore.refresh()
    ])
    const paid = rows.value.find(row => row.order.id === orderId)
    if (paid) await openAppointment(paid, false)
  } finally { paying.value = false }
}

async function loadSlots() {
  if (!appointRow.value) return
  slots.value = await experienceApi.slots(appointRow.value.order.id, appointDate.value)
}

async function openAppointment(row, reschedule) {
  appointRow.value = row
  appointReschedule.value = reschedule
  appointDate.value = row.order.appointDate && reschedule ? row.order.appointDate : tomorrow()
  slots.value = await experienceApi.slots(row.order.id, appointDate.value)
  if (!slots.value.length) {
    if (!reschedule) return ElMessage.info('检验项目免预约，缴费后可直接到检验科检查')
    return ElMessage.info('当前检查无须预约')
  }
  appointVisible.value = true
}

async function saveAppointment(slot) {
  if (slot.remaining <= 0) return
  appointSaving.value = true
  try {
    const data = { date: appointDate.value, slot: slot.slotTime }
    if (appointReschedule.value) await experienceApi.reschedule(appointRow.value.order.id, data)
    else await experienceApi.appoint(appointRow.value.order.id, data)
    appointVisible.value = false
    ElMessage.success(appointReschedule.value ? '改期成功，原时段容量已释放' : '预约成功')
    await load()
  } finally { appointSaving.value = false }
}

async function openReport(item, row) {
  reportItem.value = item
  reportRow.value = row
  const itemCode = item.itemCode || row.items.find(i => i.itemName === item.itemName)?.itemCode
  if (!itemCode) return ElMessage.warning('暂无法定位该检查项目')
  trend.value = await experienceApi.examTrend(itemCode)
  explanation.value = item.abnormalFlag === 2 ? trend.value.interpretLow : item.abnormalFlag === 1 ? trend.value.interpretHigh : ''
  reportVisible.value = true
  await nextTick()
  trendChart ||= echarts.init(trendChartRef.value)
  const points = trend.value.rows || []
  trendChart.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 48, right: 24, bottom: 40, top: 30 },
    xAxis: { type: 'category', data: points.map(p => String(p.resultDate).slice(0, 10)) },
    yAxis: { type: 'value', scale: true },
    series: [{ name: item.itemName, type: 'line', smooth: true, data: points.map(p => ({ value: Number(p.resultValue), itemStyle: p.abnormalFlag ? { color: '#d95b4c' } : {} })) }]
  }, true)
}

watch(appointDate, () => { if (appointVisible.value) loadSlots() })
watch(() => patientStore.selectedPatientId, load)
onMounted(load)
onBeforeUnmount(() => trendChart?.dispose())
</script>

<template>
  <div class="patient-exams" v-loading="loading">
    <section class="exam-banner">
      <img :src="examinationPhoto" alt="检查报告与检验服务插画" width="1600" height="1066" loading="lazy" decoding="async" />
      <div class="exam-banner-copy"><h1>检查与报告</h1><p v-if="loading">正在加载检查与报告…</p><p v-else>待缴费 {{ pending.length }} 项 · 待检查 {{ waiting.length }} 项 · 已出报告 {{ reports.length }} 项</p></div>
    </section>
    <el-skeleton v-if="loading" :rows="5" animated aria-label="检查与报告加载中" />
    <el-tabs v-else v-model="active">
      <el-tab-pane name="pending">
        <template #label>待缴费<el-badge v-if="pending.length" :value="pending.length" class="tab-badge" /></template>
      </el-tab-pane>
      <el-tab-pane :label="`待检查 ${waiting.length}`" name="waiting" />
      <el-tab-pane :label="`已出报告 ${reports.length}`" name="reports" />
    </el-tabs>
    <AppEmptyState v-if="!loading && !shown.length" :title="active === 'pending' ? '暂无待缴费检查' : '当前分组暂无检查单'" :description="active === 'pending' ? '有新的检查缴费项目时会显示在这里。' : '可以查看其他分组，或从自助检查开单开始。'">
      <el-button type="primary" @click="$router.push('/patient/self-exam')">查看自助检查项目</el-button>
    </AppEmptyState>
    <el-card v-for="row in (loading ? [] : shown)" :key="row.order.id" shadow="never" class="exam-card">
      <div class="exam-head">
        <div><strong>{{ row.items.map(i => i.itemName).join('、') }}</strong><span>{{ row.order.orderNo }} · {{ row.order.orderedTime }} <em v-if="row.order.source === '自助开单'">自助</em></span></div>
        <div class="exam-side"><strong>¥{{ Number(row.order.totalAmount).toFixed(2) }}</strong><span class="status">{{ status[row.order.status] }}</span></div>
      </div>
      <div v-if="row.fastingRequired" class="fasting">需空腹检查</div>
      <p v-if="row.order.status === 1">缴费后可到检验科/影像科检查，需要预约的项目会在缴费后引导选时段。</p>
      <template v-if="[2, 3].includes(row.order.status)">
        <div v-if="row.order.appointDate" class="appointment-banner">
          <span>预约时间</span><b>{{ row.order.appointDate }} {{ row.order.appointSlot }}</b>
          <el-button v-if="row.order.rescheduleCount === 0" type="primary" plain @click="openAppointment(row, true)">改期（仅限 1 次）</el-button>
        </div>
        <p v-else>已缴费，检验项目可随到随检。</p>
        <el-button v-if="!row.order.appointDate" type="primary" plain @click="openAppointment(row, false)">查询预约时段</el-button>
      </template>
      <div v-if="row.order.status === 1"><el-button type="primary" @click="openPay(row)">立即缴费</el-button></div>
      <template v-if="row.order.status === 4">
        <el-table :data="row.items">
          <el-table-column prop="itemName" label="项目" min-width="140" />
          <el-table-column label="结果">
            <template #default="{ row: item }">
              <span :class="{ abnormal: item.abnormalFlag }">{{ item.resultValue }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="resultUnit" label="单位" />
          <el-table-column prop="referenceRange" label="参考范围" />
          <el-table-column label="异常"><template #default="{ row: item }"><span :class="{ abnormal: item.abnormalFlag }">{{ abnormal[item.abnormalFlag] }}</span></template></el-table-column>
          <el-table-column prop="conclusion" label="检验结论" min-width="180" />
          <el-table-column label="报告"><template #default="{ row: item }"><el-button link type="primary" @click="openReport(item, row)">查看报告</el-button></template></el-table-column>
        </el-table>
        <div v-for="item in row.items.filter(i => i.abnormalFlag)" :key="`tip-${item.itemName}`" class="interpret-card">
          <b>{{ item.itemName }} {{ abnormal[item.abnormalFlag] }}</b>
          <span>结果超出参考范围时可能与近期饮食、活动、用药或疾病状态有关，请勿自行诊断。</span>
        </div>
      </template>
    </el-card>

    <el-dialog v-model="payVisible" title="缴纳检查费" width="min(430px,94vw)">
      <p>检查项目：{{ current?.items.map(i => i.itemName).join('、') }}</p>
      <p>应收金额：<strong>¥{{ Number(current?.order.totalAmount || 0).toFixed(2) }}</strong></p>
      <el-radio-group v-model="payType"><el-radio :value="2">微信</el-radio><el-radio :value="3">支付宝</el-radio><el-radio :value="1">现金</el-radio><el-radio :value="4">医保</el-radio></el-radio-group>
      <template #footer><el-button @click="payVisible=false">取消</el-button><el-button type="primary" :loading="paying" @click="submitPay">确认缴费</el-button></template>
    </el-dialog>

    <el-dialog v-model="appointVisible" :title="appointReschedule ? '修改检查预约' : '选择检查预约时段'" width="min(620px,94vw)">
      <el-date-picker v-model="appointDate" type="date" value-format="YYYY-MM-DD" :disabled-date="date => date.getTime() < Date.now() - 86400000" />
      <div class="slot-grid">
        <button v-for="slot in slots" :key="slot.slotTime" :disabled="slot.remaining <= 0" @click="saveAppointment(slot)">
          <b>{{ slot.slotTime }}</b><span>{{ slot.remaining > 0 ? `余 ${slot.remaining} 位` : '已约满' }}</span>
        </button>
      </div>
      <p class="appoint-tip">每时段容量由医院配置。改期会立即释放原时段；预约日未到检将在次日释放并通知。</p>
    </el-dialog>

    <el-dialog v-model="reportVisible" title="结果解读与历史趋势" width="min(820px,95vw)">
      <section v-if="reportConclusion" class="report-conclusion">
        <span>检验结论</span>
        <strong>{{ reportConclusion }}</strong>
      </section>
      <div class="report-meta"><b>{{ reportItem?.itemName }}</b><span>本次结果：{{ reportItem?.resultValue }} {{ reportItem?.resultUnit }}</span></div>
      <el-alert v-if="explanation" :title="explanation" type="warning" :closable="false" show-icon />
      <div v-if="trend?.hasEnoughHistory" ref="trendChartRef" class="trend-chart" />
      <AppEmptyState v-else compact title="暂无历史数据" description="仅有一次结果时无法绘制趋势，后续复查后会在这里形成对比。" />
      <p class="appoint-tip">参考范围会因实验室和检测方法不同而变化；趋势仅用于复诊沟通，请结合临床由医生判断。</p>
    </el-dialog>
  </div>
</template>

<style scoped>
.patient-exams { padding-bottom:50px; }
.report-conclusion{display:flex;flex-direction:column;gap:5px;margin-bottom:14px;padding:13px 15px;color:#174f91;background:#edf5ff;border:1px solid #c9defb;border-radius:10px}
.report-conclusion span{color:#5b7699;font-size:12px;font-weight:700}
.report-conclusion strong{font-size:15px;line-height:1.65}
.exam-banner{position:relative;height:260px;margin-bottom:16px;overflow:hidden;border-radius:var(--radius-card);background:var(--bg-surface);border:1px solid var(--line)}
.exam-banner>img{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;object-position:center 18%}
.exam-banner-copy{position:absolute;inset:auto auto 0 0;width:68%;padding:24px 28px;color:#fff;background:linear-gradient(90deg,rgba(7,39,91,.88),rgba(7,39,91,.5),transparent)}
.exam-banner-copy h1{margin:0;font-size:30px}.exam-banner-copy p{margin:6px 0 0;font-size:14px}
.exam-card{margin-bottom:12px}.exam-head{display:flex;justify-content:space-between;gap:16px}.exam-head>div:first-child{display:flex;flex-direction:column;gap:4px}.exam-head span{color:var(--ink-secondary);font-size:13px}.exam-head em{padding:2px 6px;color:#0f7569;background:#dff4ef;border-radius:5px;font:normal 11px sans-serif}.exam-side{display:flex;align-items:flex-end;flex-direction:column;gap:5px}.exam-side strong{font-size:18px}.status{padding:3px 8px;color:var(--accent);background:var(--accent-soft);border-radius:999px}.fasting{display:inline-flex;margin-top:10px;padding:4px 8px;color:#8e4a25;background:var(--warning-soft);border-radius:999px;font-size:13px}.appointment-banner{display:flex;align-items:center;gap:14px;padding:12px 14px;margin:12px 0;background:#eef8f5;border-radius:10px}.appointment-banner span{color:#627b77}.appointment-banner b{flex:1}.interpret-card{display:flex;flex-direction:column;gap:4px;padding:12px 14px;margin-top:10px;color:#80541c;background:#fff5e3;border-radius:9px}.abnormal{color:#bb4537;font-weight:800}.slot-grid{display:grid;grid-template-columns:repeat(4,1fr);gap:9px;margin-top:18px}.slot-grid button{display:flex;flex-direction:column;gap:3px;padding:12px;cursor:pointer;background:#f2f8f6;border:1px solid #cfdef3;border-radius:9px}.slot-grid button:disabled{cursor:not-allowed;opacity:.45}.appoint-tip{color:#738581;font-size:12px;line-height:1.7}.report-meta{display:flex;justify-content:space-between;margin-bottom:16px}.trend-chart{height:330px;margin-top:18px}
@media(max-width:680px){.exam-banner{height:180px}.exam-banner-copy{width:82%;padding:16px}.exam-banner-copy h1{font-size:23px}.exam-head{flex-direction:column}.slot-grid{grid-template-columns:repeat(2,1fr)}.appointment-banner{align-items:flex-start;flex-wrap:wrap}}
.tab-badge{margin-left:5px}.tab-badge :deep(.el-badge__content){position:static;transform:none}
</style>
