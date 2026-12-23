<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { isVoluntaryLogout } from '../../utils/authSession'
import { patientApi } from '../../api/patient'
import PatientPageIntro from '../../components/PatientPageIntro.vue'
import { examApi } from '../../api/exam'
import AppEmptyState from '../../components/AppEmptyState.vue'
import {
  CHARGE_RECORD_SORT_KEY,
  PENDING_SORT_KEY,
  formatDateTime,
  normalizeSort,
  readStoredSort,
  writeStoredSort
} from '../../utils/pendingSort'
import pharmacyIllustration from '../../assets/illustrations/pharmacy.webp'
import { usePatientStore } from '../../store/patient'
import { usePatientNotificationStore } from '../../store/patientNotifications'

const router = useRouter()
const patientStore = usePatientStore()
const patientNotificationStore = usePatientNotificationStore()
const activeTab = ref('pending')
const pendingItems = ref([])
const pendingSort = ref(readStoredSort(PENDING_SORT_KEY))
const recordSort = ref(readStoredSort(CHARGE_RECORD_SORT_KEY))
const prescriptions = ref([])
const charges = ref([])
const loading = ref(true)
const presPage = ref(1)
const presSize = ref(10)
const presTotal = ref(0)
const chargePage = ref(1)
const chargeSize = ref(10)
const chargeTotal = ref(0)
const nowMs = ref(Date.now())
let countdownTimer
let refreshingTimedOut = false
let pendingRequestSeq = 0

const payVisible = ref(false)
const paying = ref(false)
const current = ref(null)
const payType = ref(1)
const refundVisible = ref(false)
const refunding = ref(false)
const refundCharge = ref(null)
const refundReason = ref('')
const unifiedPending = computed(() => pendingItems.value.map(item => {
  const base = {
    ...item,
    displayAmount: Number(item.totalAmount || 0),
    displayTime: item.createTime
  }
  if (item.chargeKind === 'registration') {
    return {
      ...base,
      displayName: item.displayName || '门诊挂号费',
      displayNo: item.bizNo || item.regNo
    }
  }
  if (item.chargeKind === 'exam') {
    return {
      ...base,
      examOrderId: item.examOrderId,
      displayName: item.displayName || (item.items || []).map(line => line.name).join('、'),
      displayNo: item.bizNo,
      fastingRequired: Boolean(item.fastingRequired)
    }
  }
  return {
    ...base,
    presNo: item.bizNo,
    displayName: item.displayName || item.diagnosis,
    displayNo: item.bizNo,
    items: (item.items || []).map(line => ({ medicineName: line.name, quantity: line.quantity }))
  }
}))
const pendingTotal = computed(() => unifiedPending.value.reduce((sum, item) => sum + item.displayAmount, 0))
const hasExpiredRegistration = computed(() => unifiedPending.value.some(item =>
  item.chargeKind === 'registration' && item.paymentDeadline && deadlineTimestamp(item.paymentDeadline) <= nowMs.value))

const PRES_STATUS = {
  1: { text: '待缴费', type: 'warning' },
  2: { text: '已缴费 · 待取药', type: 'primary' },
  3: { text: '已取药', type: 'success' },
  4: { text: '已退费', type: 'info' }
}

const PAY_TYPES = { 1: '现金', 2: '微信', 3: '支付宝', 4: '医保' }
const PAY_STATUS = {
  1: { text: '未支付', type: 'info' },
  2: { text: '已支付', type: 'success' },
  3: { text: '已退款', type: 'danger' }
}
const PICKUP_STATUS = {
  1: { text: '尚未缴费', type: 'warning' },
  2: { text: '待取药', type: 'primary' },
  3: { text: '已取药', type: 'success' },
  4: { text: '已退费', type: 'info' }
}
const REFUND_REQUEST_STATUS = {
  1: { text: '待审核', type: 'warning' },
  2: { text: '审核通过', type: 'success' },
  3: { text: '已驳回', type: 'danger' }
}

async function loadPending() {
  const requestSeq = ++pendingRequestSeq
  loading.value = true
  try {
    const rows = []
    const size = 200
    let page = 1
    let total = 0
    do {
      const data = await patientApi.pendingUnified({ page, size, sort: pendingSort.value })
      const records = data?.records || []
      rows.push(...records)
      total = Number(data?.total || 0)
      if (!records.length) break
      page += 1
    } while (rows.length < total && page <= 20)
    if (requestSeq === pendingRequestSeq) pendingItems.value = rows
  } catch {
    if (requestSeq === pendingRequestSeq) pendingItems.value = []
  } finally {
    if (requestSeq === pendingRequestSeq) loading.value = false
  }
}

function changePendingSort(value) {
  const next = normalizeSort(value)
  if (next === pendingSort.value) return
  pendingSort.value = next
  writeStoredSort(PENDING_SORT_KEY, next)
  loadPending()
}

function changeRecordSort(value) {
  const next = normalizeSort(value)
  if (next === recordSort.value) return
  recordSort.value = next
  writeStoredSort(CHARGE_RECORD_SORT_KEY, next)
  loadCharges(1)
}

async function loadPrescriptions(page = presPage.value) {
  loading.value = true
  try {
    presPage.value = page
    const data = await patientApi.prescriptions({ page: page, size: presSize.value })
    prescriptions.value = data?.records || []
    presTotal.value = Number(data?.total || 0)
  } finally {
    loading.value = false
  }
}

function changePresSize(size) {
  presSize.value = size
  loadPrescriptions(1)
}

async function loadCharges(page = chargePage.value) {
  loading.value = true
  try {
    chargePage.value = page
    const data = await patientApi.charges({ page: page, size: chargeSize.value, sort: recordSort.value })
    charges.value = data?.records || []
    chargeTotal.value = Number(data?.total || 0)
  } finally {
    loading.value = false
  }
}

function changeChargeSize(size) {
  chargeSize.value = size
  loadCharges(1)
}

async function refreshStatuses() {
  try {
    await Promise.all([loadPending(), loadPrescriptions(), loadCharges()])
    ElMessage.success('取药与退款状态已刷新')
  } catch {
    // 请求层负责提示常规错误；登出后过期的刷新不再弹出成功提示。
  }
}

function openPay(pres) {
  current.value = pres
  payType.value = 2
  payVisible.value = true
}

function deadlineTimestamp(value) {
  const text = String(value || '').trim()
  if (!text) return Number.NaN
  return new Date(text.includes('T') ? text : text.replace(' ', 'T')).getTime()
}

function registrationCountdown(row) {
  if (row.chargeKind !== 'registration' || !row.paymentDeadline) return ''
  const deadline = deadlineTimestamp(row.paymentDeadline)
  if (!Number.isFinite(deadline)) return '--:--'
  const remaining = Math.max(0, Math.ceil((deadline - nowMs.value) / 1000))
  const minutes = Math.floor(remaining / 60)
  const seconds = remaining % 60
  return `${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`
}

function registrationDeadlineClock(row) {
  const deadline = deadlineTimestamp(row.paymentDeadline)
  if (!Number.isFinite(deadline)) return '—'
  const date = new Date(deadline)
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

function registrationPaymentExpired(row) {
  return row.chargeKind === 'registration' && Boolean(row.paymentDeadline)
    && deadlineTimestamp(row.paymentDeadline) <= nowMs.value
}

async function submitPay() {
  if (!current.value) {
    return
  }
  paying.value = true
  try {
    if (current.value.chargeKind === 'exam') {
      await examApi.paySelf(current.value.examOrderId, payType.value)
      ElMessage.success('检查费已缴纳，请到检验科检查')
    } else if (current.value.chargeKind === 'registration') {
      await patientApi.payRegistrationCharge(current.value.chargeId, payType.value)
      ElMessage.success('挂号费已缴纳，到院后可以直接签到候诊')
    } else {
      await patientApi.pay({ presId: current.value.presId, payType: payType.value })
      ElMessage.success(`缴费成功，共 ¥${Number(current.value.totalAmount).toFixed(2)}，当前状态为待取药`)
    }
    payVisible.value = false
    if (current.value.chargeKind === 'prescription') activeTab.value = 'all'
    await refreshAfterPayment()
  } finally {
    paying.value = false
  }
}

async function payAll() {
  const failures = []
  paying.value = true
  try {
    for (const item of [...unifiedPending.value]) {
      try {
        if (item.chargeKind === 'exam') await examApi.paySelf(item.examOrderId, 2)
        else if (item.chargeKind === 'registration') {
          await patientApi.payRegistrationCharge(item.chargeId, 2)
        } else await patientApi.pay({ presId: item.presId, payType: 2 })
      } catch (error) {
        failures.push(`${item.displayName}：${error?.message || '缴费失败'}`)
      }
    }
    if (!isVoluntaryLogout()) {
      if (failures.length) ElMessage.error(`部分项目缴费失败：${failures.join('；')}`)
      else ElMessage.success('全部待缴费项目已缴清')
    }
    await refreshAfterPayment()
  } finally { paying.value = false }
}

async function refreshAfterPayment() {
  await Promise.allSettled([
    loadPending(),
    loadPrescriptions(),
    loadCharges(),
    patientStore.loadSummary({ force: true, silent: true }),
    patientNotificationStore.refresh()
  ])
}

function canApplyRefund(row) {
  return row.payStatus === 2
    && [2, 3].includes(row.presStatus)
    && (!row.refundRequest || row.refundRequest.status === 3)
}

function openRefund(row) {
  refundCharge.value = row
  refundReason.value = ''
  refundVisible.value = true
}

async function submitRefund() {
  if (!refundCharge.value || !refundReason.value.trim()) {
    ElMessage.warning('请填写退费原因')
    return
  }
  refunding.value = true
  try {
    await patientApi.createRefundRequest({
      chargeId: refundCharge.value.id,
      reason: refundReason.value.trim()
    })
    ElMessage.success('退费申请已提交，请等待工作人员审核')
    refundVisible.value = false
    await loadCharges()
  } finally {
    refunding.value = false
  }
}

onMounted(async () => {
  if (!patientStore.loaded) {
    await patientStore.load({ silent: true }).catch(() => {})
  }
  await loadPending()
  countdownTimer = window.setInterval(() => {
    nowMs.value = Date.now()
    if (!refreshingTimedOut && hasExpiredRegistration.value) {
      // 到点后重新读取：后端会把挂号置为“超时已取消”，并移除待缴挂号费。
      refreshingTimedOut = true
      loadPending().finally(() => { refreshingTimedOut = false })
    }
  }, 1000)
})

onBeforeUnmount(() => {
  window.clearInterval(countdownTimer)
})

watch(activeTab, (tab) => {
  if (tab === 'all') {
    loadPrescriptions()
  } else if (tab === 'charges') {
    loadCharges()
  }
})
</script>

<template>
  <div class="patient-prescriptions">
    <PatientPageIntro
      title="缴费与取药"
      description="待缴费处方可以直接在线处理；未缴挂号显示 30 分钟缴费倒计时，超时自动取消并释放号源。符合条件的已缴收费单可申请退费审核。"
    >
      <el-button @click="refreshStatuses">刷新状态</el-button>
    </PatientPageIntro>

    <section class="pickup-guide">
      <img :src="pharmacyIllustration" alt="药房取药引导插画" loading="lazy" decoding="async" />
      <div><strong>缴费后到药房取药</strong><span>缴清处方费后显示“待取药”，药师完成发药后状态更新为“已取药”。</span></div>
    </section>

    <el-tabs v-model="activeTab">
    <el-tab-pane label="待缴费" name="pending">
      <el-skeleton v-if="loading" :rows="5" animated />
      <div v-else>
        <div v-if="unifiedPending.length" class="pending-summary">
          <span>待缴项目 {{ unifiedPending.length }} 项</span>
          <strong>待缴总金额 ¥{{ pendingTotal.toFixed(2) }}</strong>
          <div class="pending-sort">
            <span class="sort-label">排序</span>
            <el-radio-group :model-value="pendingSort" size="small" @change="changePendingSort">
              <el-radio-button value="desc">最新优先</el-radio-button>
              <el-radio-button value="asc">最早优先</el-radio-button>
            </el-radio-group>
          </div>
          <el-button type="primary" :loading="paying" :disabled="hasExpiredRegistration" @click="payAll">
            {{ hasExpiredRegistration ? '缴费已超时，正在刷新' : '一键缴清全部' }}
          </el-button>
        </div>
        <AppEmptyState
          v-if="!loading && !unifiedPending.length"
          title="没有待缴费项目"
          description="新的挂号费、检查费和处方费会显示在这里。"
        />
        <div v-else class="pending-list">
          <el-card v-for="pres in unifiedPending" :key="`${pres.chargeKind}-${pres.chargeId || pres.presId || pres.examOrderId}`" shadow="never" class="pending-card">
            <div class="head">
              <div>
                <span class="type-tag" :class="pres.chargeKind">{{ pres.chargeKind === 'exam' ? '检查' : pres.chargeKind === 'registration' ? '挂号' : '处方' }}</span>
                <strong>{{ pres.displayName }}</strong>
                <span class="muted">{{ pres.chargeKind === 'exam' ? '检查单' : pres.chargeKind === 'registration' ? '挂号单' : '处方号' }} {{ pres.displayNo }} · {{ formatDateTime(pres.displayTime || pres.createTime) }}</span>
              </div>
              <div class="money">¥{{ Number(pres.displayAmount).toFixed(2) }}</div>
            </div>
            <div v-if="pres.chargeKind === 'prescription'" class="items">
              <span v-for="item in pres.items" :key="item.medicineName" class="item">
                {{ item.medicineName }} × {{ item.quantity }}
              </span>
            </div>
            <div v-else-if="pres.chargeKind === 'exam'" class="items"><span v-if="pres.fastingRequired" class="item fasting">需空腹</span></div>
            <div v-else class="items registration-payment-window">
              <span class="item">挂号成功后即可缴纳，无须等待医生开方</span>
              <div
                v-if="pres.paymentDeadline"
                class="registration-countdown"
                :class="{ expired: registrationPaymentExpired(pres) }"
              >
                <span>缴费倒计时</span>
                <strong>{{ registrationCountdown(pres) }}</strong>
                <small>
                  {{ registrationPaymentExpired(pres)
                    ? '缴费已超时，正在刷新挂号状态'
                    : `请于 ${registrationDeadlineClock(pres)} 前缴费，超时自动取消并释放号源` }}
                </small>
              </div>
            </div>
            <div class="foot">
              <span class="muted">
                {{ pres.chargeKind === 'exam' ? (pres.fastingRequired ? '请空腹后到检验科检查' : '缴费后进入待检查') : pres.chargeKind === 'registration' ? '缴费成功后激活 7 天有效期，从号源当天起可到院签到' : `药费 ¥${Number(pres.presAmount).toFixed(2)}` }}
              </span>
              <el-button
                type="primary"
                size="small"
                :disabled="registrationPaymentExpired(pres)"
                @click="openPay(pres)"
              >
                {{ registrationPaymentExpired(pres) ? '已超时' : '立即缴费' }}
              </el-button>
            </div>
          </el-card>
        </div>
      </div>
    </el-tab-pane>

    <el-tab-pane label="全部处方" name="all">
      <div v-loading="loading">
        <el-alert
          type="info"
          :closable="false"
          title="缴费成功后显示“待取药”；药房完成发药后自动变为“已取药”。"
          style="margin-bottom: 12px"
        />
        <el-skeleton v-if="loading" :rows="5" animated />
        <AppEmptyState v-else-if="!prescriptions.length" title="暂无处方记录" description="医生开具处方后可以在这里查看药品与用法。" />
        <template v-else>
          <el-table :data="prescriptions" border size="small">
            <el-table-column type="expand">
              <template #default="{ row }">
                <div class="expand">
                  <div class="muted">医嘱：{{ row.advice || '无' }}</div>
                  <el-table :data="row.items" border size="small" style="margin-top: 8px">
                    <el-table-column prop="medicineName" label="药品" min-width="150" />
                    <el-table-column prop="spec" label="规格" width="120" />
                    <el-table-column prop="quantity" label="数量" width="80" />
                    <el-table-column prop="dosage" label="用法" width="110" />
                    <el-table-column prop="frequency" label="频次" width="90" />
                    <el-table-column prop="days" label="天数" width="80" />
                    <el-table-column label="小计" width="100">
                      <template #default="{ row: item }">
                        ¥{{ Number(item.subtotal).toFixed(2) }}
                      </template>
                    </el-table-column>
                  </el-table>
                </div>
              </template>
            </el-table-column>
            <el-table-column prop="presNo" label="处方号" width="180" />
            <el-table-column prop="diagnosis" label="诊断" min-width="150" />
            <el-table-column label="金额" width="110">
              <template #default="{ row }">
                <span class="money">¥{{ Number(row.totalAmount).toFixed(2) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="缴费与取药状态" width="160">
              <template #default="{ row }">
                <el-tag :type="PRES_STATUS[row.status]?.type" size="small">
                  {{ PRES_STATUS[row.status]?.text }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createTime" label="开方时间" width="170" />
            <el-table-column label="操作" width="100">
              <template #default="{ row }">
                <el-button v-if="row.status === 1" link type="primary" @click="openPay(row)">
                  去缴费
                </el-button>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination
            v-model:current-page="presPage"
            v-model:page-size="presSize"
            class="pagination"
            background
            layout="total, sizes, prev, pager, next"
            :page-sizes="[10, 20, 50]"
            :total="presTotal"
            @current-change="loadPrescriptions"
            @size-change="changePresSize"
          />
        </template>
      </div>
    </el-tab-pane>

    <el-tab-pane label="缴费记录" name="charges">
      <div v-loading="loading">
        <div class="record-toolbar">
          <el-alert
            type="info"
            :closable="false"
            title="退费申请提交后需等待工作人员审核；审核通过后系统同步办理退药、退款和状态更新。"
          />
          <el-radio-group :model-value="recordSort" size="small" @change="changeRecordSort">
            <el-radio-button value="desc">最新优先</el-radio-button>
            <el-radio-button value="asc">最早优先</el-radio-button>
          </el-radio-group>
        </div>
        <el-skeleton v-if="loading" :rows="5" animated />
        <AppEmptyState v-else-if="!charges.length" title="暂无缴费记录" description="完成缴费后，收费单和电子发票会显示在这里。" />
        <template v-else>
          <el-table :data="charges" border size="small">
            <el-table-column prop="chargeNo" label="收费单号" width="190" />
            <el-table-column label="金额" width="100">
              <template #default="{ row }">
                <span class="money">¥{{ Number(row.amount).toFixed(2) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="缴费状态" width="100">
              <template #default="{ row }">
                <el-tag :type="PAY_STATUS[row.payStatus]?.type" size="small">
                  {{ PAY_STATUS[row.payStatus]?.text }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="取药状态" width="110">
              <template #default="{ row }">
                <el-tag :type="PICKUP_STATUS[row.presStatus]?.type" size="small">
                  {{ PICKUP_STATUS[row.presStatus]?.text || '—' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="退款审核" min-width="190">
              <template #default="{ row }">
                <template v-if="row.refundRequest">
                  <el-tag
                    :type="REFUND_REQUEST_STATUS[row.refundRequest.status]?.type"
                    size="small"
                  >
                    {{ REFUND_REQUEST_STATUS[row.refundRequest.status]?.text }}
                  </el-tag>
                  <div class="muted">申请原因：{{ row.refundRequest.reason }}</div>
                  <div v-if="row.refundRequest.reviewRemark" class="muted">
                    审核意见：{{ row.refundRequest.reviewRemark }}
                  </div>
                </template>
                <span v-else class="muted">
                  {{ row.payStatus === 3 ? row.refundReason || '已退款' : '未申请' }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="缴费时间" width="170">
              <template #default="{ row }">{{ formatDateTime(row.payTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="190" fixed="right">
              <template #default="{ row }">
                <el-button
                  v-if="row.payStatus === 2"
                  link
                  type="primary"
                  @click="router.push(`/patient/invoice/${row.id}`)"
                >
                  电子发票
                </el-button>
                <el-button
                  v-if="canApplyRefund(row)"
                  link
                  type="danger"
                  @click="openRefund(row)"
                >
                  {{ row.refundRequest?.status === 3 ? '重新申请' : '申请退费' }}
                </el-button>
                <span v-else-if="row.refundRequest?.status === 1" class="muted">等待审核</span>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination
            v-model:current-page="chargePage"
            v-model:page-size="chargeSize"
            class="pagination"
            background
            layout="total, sizes, prev, pager, next"
            :page-sizes="[10, 20, 50]"
            :total="chargeTotal"
            @current-change="loadCharges"
            @size-change="changeChargeSize"
          />
        </template>
      </div>
    </el-tab-pane>
    </el-tabs>

  <el-dialog v-model="payVisible" title="在线缴费" width="460px">
    <template v-if="current">
      <el-descriptions :column="1" border>
        <el-descriptions-item :label="current.chargeKind === 'registration' ? '挂号单号' : current.chargeKind === 'exam' ? '检查单号' : '处方号'">
          {{ current.chargeKind === 'registration' ? (current.bizNo || current.regNo) : current.bizNo }}
        </el-descriptions-item>
        <template v-if="current.chargeKind === 'registration'">
          <el-descriptions-item label="挂号费">¥{{ Number(current.regFee).toFixed(2) }}</el-descriptions-item>
          <el-descriptions-item label="缴费截止">{{ formatDateTime(current.paymentDeadline) }}</el-descriptions-item>
          <el-descriptions-item label="剩余时间">
            <strong
              class="dialog-countdown"
              :class="{ expired: registrationPaymentExpired(current) }"
            >
              {{ registrationPaymentExpired(current) ? '已超时' : registrationCountdown(current) }}
            </strong>
          </el-descriptions-item>
        </template>
        <template v-else-if="current.chargeKind === 'exam'">
          <el-descriptions-item label="检查项目">{{ current.displayName }}</el-descriptions-item>
          <el-descriptions-item label="检查费">¥{{ Number(current.totalAmount).toFixed(2) }}</el-descriptions-item>
        </template>
        <template v-else>
          <el-descriptions-item label="诊断">{{ current.diagnosis }}</el-descriptions-item>
          <el-descriptions-item label="挂号费">¥{{ Number(current.regFee).toFixed(2) }}</el-descriptions-item>
          <el-descriptions-item label="药费">¥{{ Number(current.presAmount).toFixed(2) }}</el-descriptions-item>
        </template>
        <el-descriptions-item label="应付合计">
          <span class="money big">¥{{ Number(current.totalAmount).toFixed(2) }}</span>
        </el-descriptions-item>
      </el-descriptions>
      <el-form label-width="80px" style="margin-top: 12px">
        <el-form-item label="支付方式">
          <el-radio-group v-model="payType">
            <el-radio :value="2">微信</el-radio>
            <el-radio :value="3">支付宝</el-radio>
            <el-radio :value="1">现金</el-radio>
            <el-radio :value="4">医保</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <el-alert
        :type="current.chargeKind === 'registration' && registrationPaymentExpired(current) ? 'error' : 'info'"
        :closable="false"
        :title="current.chargeKind === 'registration'
          ? (registrationPaymentExpired(current)
            ? '挂号缴费已超时，系统将取消挂号并释放号源，请重新挂号。'
            : '缴费成功后挂号才生效，有效期从号源当天起计算 7 天。')
          : current.chargeKind === 'exam'
            ? '缴费后请到检验科或影像科完成检查，报告出具后可在患者端查看。'
            : '缴费后请凭处方号到药房取药'"
      />
    </template>
    <template #footer>
      <el-button @click="payVisible = false">取消</el-button>
      <el-button
        type="primary"
        :loading="paying"
        :disabled="Boolean(current) && registrationPaymentExpired(current)"
        @click="submitPay"
      >
        确认支付
      </el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="refundVisible" title="申请退费" width="500px">
    <template v-if="refundCharge">
      <el-alert
        type="warning"
        :closable="false"
        :title="refundCharge.presStatus === 3
          ? '药品已取走。审核通过后，系统将按原发药批次办理退药并退款。'
          : '药品尚未领取。审核通过后，系统将直接办理退款并取消后续取药。'"
        style="margin-bottom: 14px"
      />
      <el-descriptions :column="1" border>
        <el-descriptions-item label="收费单号">{{ refundCharge.chargeNo }}</el-descriptions-item>
        <el-descriptions-item label="退费金额">
          <span class="money">¥{{ Number(refundCharge.amount).toFixed(2) }}</span>
        </el-descriptions-item>
      </el-descriptions>
      <el-form label-position="top" style="margin-top: 14px">
        <el-form-item label="申请原因">
          <el-input
            v-model="refundReason"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请说明取消或退药退费的原因"
          />
        </el-form-item>
      </el-form>
    </template>
    <template #footer>
      <el-button @click="refundVisible = false">取消</el-button>
      <el-button type="primary" :loading="refunding" @click="submitRefund">
        提交审核
      </el-button>
    </template>
  </el-dialog>
  </div>
</template>

<style scoped>
.pickup-guide{display:flex;align-items:center;gap:16px;margin-bottom:16px;padding:14px 18px;background:#fff;border:1px solid var(--patient-line);border-radius:12px;box-shadow:var(--shadow-card)}
.pickup-guide img{display:block;width:118px;height:72px;object-fit:cover;border-radius:8px}
.pickup-guide div{display:flex;min-width:0;flex-direction:column;gap:4px}
.pickup-guide strong{color:var(--patient-ink);font-size:16px}.pickup-guide span{color:var(--patient-muted);line-height:1.6}
@media(max-width:640px){.pickup-guide img{width:88px;height:64px}}
.pending-summary{display:flex;align-items:center;gap:14px;flex-wrap:wrap;margin-bottom:12px;padding:14px 16px;background:var(--bg-surface);border:1px solid var(--line);border-radius:var(--radius-card)}.pending-summary span{color:var(--ink-secondary);font-size:14px}.pending-summary strong{color:var(--patient-orange-deep);font-size:20px;font-variant-numeric:tabular-nums}.pending-sort{margin-left:auto;display:flex;align-items:center;gap:8px}.pending-sort .sort-label{font-size:12px;color:var(--patient-muted)}.pending-summary .el-button{margin-left:0}.record-toolbar{display:flex;align-items:center;gap:12px;margin-bottom:12px}.record-toolbar .el-alert{flex:1;margin-bottom:0}.type-tag{display:inline-flex;margin-right:8px;padding:2px 7px;border-radius:999px;font-size:12px;font-weight:700}.type-tag.prescription{color:var(--accent);background:var(--accent-soft)}.type-tag.registration{color:#275f9f;background:#e8f1fc}.type-tag.exam{color:#8e4a25;background:var(--warning-soft)}
.pending-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(360px, 1fr));
  gap: 12px;
}

.pending-card .head {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 8px;
}

.pending-card .muted {
  margin-left: 8px;
  font-size: 12px;
  color: #909399;
}

.items {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin: 10px 0;
}

.registration-payment-window {
  align-items: stretch;
}

.registration-countdown {
  display: grid;
  grid-template-columns: auto auto;
  align-items: baseline;
  justify-content: space-between;
  gap: 3px 12px;
  width: 100%;
  padding: 10px 12px;
  color: #8a4a17;
  background: #fff7e8;
  border: 1px solid #f0d4a8;
  border-radius: 9px;
}

.registration-countdown > span {
  color: #8b5a2b;
  font-size: 12px;
  font-weight: 700;
}

.registration-countdown strong {
  color: #c2412d;
  font-size: 20px;
  font-variant-numeric: tabular-nums;
  letter-spacing: .04em;
}

.registration-countdown small {
  grid-column: 1 / -1;
  color: #7d674e;
  font-size: 12px;
  line-height: 1.5;
}

.registration-countdown.expired {
  color: #8b3a32;
  background: #fff1ef;
  border-color: #efc0ba;
}

.registration-countdown.expired strong {
  color: #a52e25;
}

.item {
  padding: 2px 8px;
  border-radius: 4px;
  background: #f4f4f5;
  font-size: 12px;
  color: #606266;
}

.foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.money {
  color: #f56c6c;
  font-weight: 600;
}

.money.big {
  font-size: 18px;
}

.dialog-countdown {
  color: #c2412d;
  font-size: 18px;
  font-variant-numeric: tabular-nums;
  letter-spacing: .04em;
}

.dialog-countdown.expired {
  color: #a52e25;
}

.muted {
  color: #909399;
  font-size: 12px;
}

.expand {
  padding: 8px 16px;
}

.pagination {
  justify-content: flex-end;
  margin-top: 12px;
}

.patient-prescriptions {
  min-width: 0;
}

@media (max-width: 720px) {
  .patient-prescriptions :deep(.el-tabs__nav-wrap) {
    overflow-x: auto;
  }

  .patient-prescriptions :deep(.el-tabs__nav-prev),
  .patient-prescriptions :deep(.el-tabs__nav-next) {
    display: none;
  }

  .patient-prescriptions :deep(.el-tabs__nav-wrap.is-scrollable) {
    padding-inline: 0;
  }

  .pending-list {
    grid-template-columns: 1fr;
  }

  .pending-card .head,
  .foot {
    align-items: flex-start;
    flex-direction: column;
    gap: 9px;
  }

  .pending-card .muted {
    display: block;
    margin: 4px 0 0;
  }

  .foot .el-button {
    width: 100%;
  }
}
</style>
