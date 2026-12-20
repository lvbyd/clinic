<script setup>
import { onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { chargeApi } from '../../api/charge'
import { paymentApi } from '../../api/payment'
import { examApi } from '../../api/exam'
import { useStaffBadgesStore } from '../../store/staffBadges'

const pendingRef = ref()
const recordRef = ref()
const refundReviewRef = ref()
const route = useRoute()
const tabNames = ['pending', 'records', 'refunds']
const activeTab = ref(tabNames.includes(route.query.tab) ? route.query.tab : 'pending')
const now = ref(new Date())
const staffBadges = useStaffBadgesStore()
const paymentVisible = ref(false), paymentRows = ref([]), paymentLoading = ref(false)
let clockTimer

const collectVisible = ref(false)
const collecting = ref(false)
const current = ref(null)
const payType = ref(1)

const today = ref({
  count: 0,
  amount: 0,
  refundCount: 0,
  refundAmount: 0,
  pendingCount: 0,
  pendingAmount: 0,
  pendingRefundCount: 0
})

const PAY_TYPES = { 1: '现金', 2: '微信', 3: '支付宝', 4: '医保' }
const PAY_STATUS = { 1: '未支付', 2: '已支付', 3: '已退款', 4: '已关闭' }
const REVIEW_STATUS = { 1: '待审核', 2: '已通过', 3: '已拒绝' }
const PRES_STATUS = { 1: '未缴费', 2: '待取药', 3: '已取药', 4: '已退费' }

watch(
  () => route.query.tab,
  (tab) => {
    activeTab.value = tabNames.includes(tab) ? tab : 'pending'
  }
)

async function fetchPending(params) {
  const [prescriptionPage, examRows, registrationRows] = await Promise.all([
    chargeApi.pendingPage(params),
    examApi.pendingForCharge({ keyword: params.keyword }),
    chargeApi.pendingRegistrations({ keyword: params.keyword })
  ])
  let registrations = (registrationRows || []).map(row => ({
    chargeKind: 'registration',
    chargeId: row.chargeId,
    presNo: row.chargeNo,
    regId: row.regId,
    regNo: row.regNo,
    patientName: row.patientName,
    patientGender: row.patientGender,
    diagnosis: '门诊挂号费',
    regFee: row.regFee,
    presAmount: 0,
    examAmount: 0,
    totalAmount: row.totalAmount,
    createTime: row.createTime
  }))
  let exams = (examRows || []).map(row => ({
    chargeKind: 'exam',
    examOrderId: row.order.id,
    presNo: row.order.orderNo,
    regId: row.order.regId,
    regNo: '',
    patientName: row.patientName,
    patientGender: row.patientGender,
    diagnosis: `检查：${row.items.map(item => item.itemName).join('、')}${row.fastingRequired ? '（空腹）' : ''}`,
    regFee: 0,
    presAmount: 0,
    examAmount: row.order.totalAmount,
    totalAmount: row.order.totalAmount,
    createTime: row.order.orderedTime
  }))
  const prescriptions = ['exam', 'registration'].includes(params.kind) ? [] : (prescriptionPage?.records || [])
  if (params.kind === 'exam') registrations = []
  else if (params.kind === 'prescription') exams = []
  else if (params.kind === 'registration') exams = []
  const records = params.kind === 'exam' ? exams
    : params.kind === 'prescription' ? prescriptions
      : params.kind === 'registration' ? registrations
        : [...registrations, ...exams, ...prescriptions]
  return {
    ...prescriptionPage,
    total: records.length,
    records
  }
}

function fetchRecords(params) {
  return chargeApi.page(params)
}

function fetchRefundRequests(params) {
  return chargeApi.refundRequests(params)
}

async function loadToday() {
  today.value = (await chargeApi.today().catch(() => null)) || today.value
}

function waitingText(value) {
  const time = new Date(value).getTime()
  if (!Number.isFinite(time)) return '等待时长待刷新'
  const minutes = Math.max(0, Math.floor((now.value.getTime() - time) / 60000))
  if (minutes < 1) return '不到 1 分钟'
  if (minutes < 60) return `${minutes} 分钟`
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  return rest ? `${hours} 小时 ${rest} 分钟` : `${hours} 小时`
}

function openCollect(row) {
  current.value = row
  payType.value = 1
  collectVisible.value = true
}

async function openPayments(row) {
  paymentVisible.value = true; paymentLoading.value = true
  try { paymentRows.value = await paymentApi.byCharge(row.id) } finally { paymentLoading.value = false }
}

async function submitCollect() {
  collecting.value = true
  try {
    if (current.value.chargeKind === 'exam') {
      await examApi.pay(current.value.examOrderId, { payType: payType.value,
        idempotencyKey: `window-exam-pay:${current.value.presNo}` })
    } else if (current.value.chargeKind === 'registration') {
      await chargeApi.collectRegistration(current.value.chargeId, payType.value)
    } else {
      await chargeApi.collect({ presId: current.value.presId, payType: payType.value })
    }
    ElMessage.success(`收费成功，应收 ¥${Number(current.value.totalAmount).toFixed(2)}`)
    collectVisible.value = false
    pendingRef.value?.load()
    recordRef.value?.load()
    await loadToday()
    staffBadges.loadBadges({ force: true, withOldest: true })
  } finally {
    collecting.value = false
  }
}

async function refund(row) {
  const result = await ElMessageBox.prompt(
    row.presStatus === 3
      ? `该处方已发药。确认后将按原发药批次退回库存并退费 ¥${Number(row.amount).toFixed(2)}，请填写原因`
      : `退费金额 ¥${Number(row.amount).toFixed(2)}，请填写退费原因`,
    `退费：${row.chargeNo}`,
    { inputValue: '患者取消就诊', confirmButtonText: '确认退费', cancelButtonText: '取消' }
  ).catch(() => null)
  if (!result) return
  await chargeApi.refund(row.id, result.value)
  ElMessage.success('退费成功，收费、处方、挂号和药品库存已同步')
  recordRef.value?.load()
  await loadToday()
  staffBadges.loadBadges({ force: true, withOldest: true })
}

async function approveRequest(row) {
  const result = await ElMessageBox.prompt(
    `确认通过 ${row.patientName} 的退费申请？${row.presStatus === 3
      ? '审核通过后将同步退药并恢复原批次库存。'
      : '审核通过后将直接退款并取消后续取药。'}`,
    `审核通过：${row.requestNo}`,
    {
      inputValue: '',
      inputPlaceholder: '审核备注（选填）',
      confirmButtonText: '确认通过',
      cancelButtonText: '取消'
    }
  ).catch(() => null)
  if (!result) return
  await chargeApi.approveRefundRequest(row.id, { remark: result.value || '' })
  ElMessage.success('审核通过，退费、退药和库存状态已同步')
  refundReviewRef.value?.load()
  recordRef.value?.load()
  await loadToday()
  staffBadges.loadBadges({ force: true, withOldest: true })
}

async function rejectRequest(row) {
  const result = await ElMessageBox.prompt(
    `请填写驳回 ${row.patientName} 退费申请的原因`,
    `驳回申请：${row.requestNo}`,
    {
      inputPlaceholder: '驳回原因',
      confirmButtonText: '确认驳回',
      cancelButtonText: '取消',
      inputValidator: (value) => Boolean(value?.trim()) || '请填写驳回原因'
    }
  ).catch(() => null)
  if (!result) return
  await chargeApi.rejectRefundRequest(row.id, { remark: result.value })
  ElMessage.success('申请已驳回，患者可修改原因后重新申请')
  refundReviewRef.value?.load()
  await loadToday()
  staffBadges.loadBadges({ force: true, withOldest: true })
}

onMounted(() => {
  loadToday()
  clockTimer = window.setInterval(() => {
    now.value = new Date()
  }, 60000)
})

onBeforeUnmount(() => {
  window.clearInterval(clockTimer)
})
</script>

<template>
  <div class="charge-page">
    <section class="charge-summary" aria-label="收费工作摘要">
      <div class="summary-primary">
        <span>待收费（挂号 / 处方 / 检查全口径）</span>
        <strong>{{ today.pendingCount }} 张</strong>
        <em>合计应收 ¥{{ Number(today.pendingAmount || 0).toFixed(2) }}</em>
      </div>
      <div class="summary-secondary">
        <span>今日已收费 {{ today.count }} 笔 · ¥{{ Number(today.amount || 0).toFixed(2) }}</span>
        <span>今日退费 {{ today.refundCount }} 笔 · ¥{{ Number(today.refundAmount || 0).toFixed(2) }}</span>
        <span>待审核退费 {{ today.pendingRefundCount }} 笔</span>
        <span>
          挂号 {{ today.pendingRegistrationCount || 0 }} 笔 ¥{{ Number(today.pendingRegistrationAmount || 0).toFixed(2) }}
          · 检查 {{ today.pendingExamCount || 0 }} 张 ¥{{ Number(today.pendingExamAmount || 0).toFixed(2) }}
          · 处方 {{ today.pendingPrescriptionCount || 0 }} 张 ¥{{ Number(today.pendingPrescriptionAmount || 0).toFixed(2) }}
        </span>
      </div>
    </section>

    <el-tabs v-model="activeTab" class="charge-tabs">
      <el-tab-pane name="pending">
        <template #label>
          <span>待收费</span>
          <b v-if="today.pendingCount > 0" class="tab-badge">{{ today.pendingCount }}</b>
        </template>
        <TablePage
          v-if="activeTab === 'pending'"
          ref="pendingRef"
          :fetch="fetchPending"
          :initial-query="{ kind: route.query.kind }"
          :show-status="false"
          keyword-placeholder="处方号 / 患者姓名"
          empty-title="暂无待收费处方"
          empty-description="医生开方后，待收费处方会按等待顺序出现在这里。"
        >
          <template #default="{ rows, loading }">
            <el-table v-loading="loading" :data="rows">
              <el-table-column label="患者与诊断" min-width="210">
                <template #default="{ row }">
                  <div class="primary-cell">
                    <strong>{{ row.patientName || '姓名待确认' }}</strong>
                    <span>{{ row.patientGender === 1 ? '男' : row.patientGender === 2 ? '女' : '性别待确认' }}</span>
                  </div>
                  <small>{{ row.diagnosis || '诊断待补充' }}</small>
                </template>
              </el-table-column>
              <el-table-column label="应收合计" width="140" align="right">
                <template #default="{ row }">
                  <strong class="amount">¥{{ Number(row.totalAmount || 0).toFixed(2) }}</strong>
                </template>
              </el-table-column>
              <el-table-column label="构成" width="150">
                <template #default="{ row }">
                  <span class="breakdown">
                    <template v-if="row.chargeKind === 'registration'">挂号费</template>
                    <template v-else>挂号 ¥{{ Number(row.regFee || 0).toFixed(2) }} · 处方 ¥{{ Number(row.presAmount || 0).toFixed(2) }}</template>
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="等待" min-width="170">
                <template #default="{ row }">
                  <strong class="secondary-strong">已等待 {{ waitingText(row.createTime) }}</strong>
                  <small>{{ row.presNo }} · {{ row.regNo }}</small>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="144" fixed="right" align="right">
                <template #default="{ row }">
                  <el-button
                    v-permission="'charge:add'"
                    type="primary"
                    class="core-action collect-fee-button"
                    @click="openCollect(row)"
                  >
                    {{ row.chargeKind === 'exam' ? '收取检查费' : row.chargeKind === 'registration' ? '收取挂号费' : '收费' }}
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </TablePage>
      </el-tab-pane>

      <el-tab-pane label="收费记录" name="records">
        <TablePage
          v-if="activeTab === 'records'"
          ref="recordRef"
          :fetch="fetchRecords"
          :initial-query="{ date: route.query.date, payStatus: Number(route.query.payStatus) || undefined }"
          :show-status="false"
          keyword-placeholder="收费单号"
          empty-title="暂无收费记录"
          empty-description="完成收费后，支付与退费记录会保留在这里。"
        >
          <template #search="{ query }">
            <el-form-item>
              <el-date-picker
                v-model="query.date"
                type="date"
                placeholder="收费日期"
                value-format="YYYY-MM-DD"
                clearable
                style="width: 150px"
              />
            </el-form-item>
            <el-form-item>
              <el-select v-model="query.payStatus" placeholder="全部状态" clearable style="width: 120px">
                <el-option label="已支付" :value="2" />
                <el-option label="已退款" :value="3" />
                <el-option label="已关闭" :value="4" />
              </el-select>
            </el-form-item>
          </template>

          <template #default="{ rows, loading }">
            <el-table v-loading="loading" :data="rows">
              <el-table-column label="患者" min-width="150">
                <template #default="{ row }">
                  <strong class="secondary-strong">{{ row.patientName }}</strong>
                  <small>{{ row.chargeNo }} · {{ row.regNo }}</small>
                </template>
              </el-table-column>
              <el-table-column label="金额" width="120" align="right">
                <template #default="{ row }">
                  <strong class="amount">¥{{ Number(row.amount).toFixed(2) }}</strong>
                </template>
              </el-table-column>
              <el-table-column label="支付与状态" width="150">
                <template #default="{ row }">
                  <span class="neutral-tag" :class="{ refunded: row.payStatus === 3 }">
                    {{ PAY_STATUS[row.payStatus] || '状态待确认' }}
                  </span>
                  <small>{{ PAY_TYPES[row.payType] || '支付方式待确认' }}</small>
                </template>
              </el-table-column>
              <el-table-column label="收费信息" min-width="190">
                <template #default="{ row }">
                  <span>{{ row.payTime || '—' }}</span>
                  <small v-if="row.payStatus === 3">{{ row.refundTime }} · {{ row.refundReason || '未填写原因' }}</small>
                  <small v-else>{{ row.cashierName || '挂号收费员待确认' }}</small>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="164" fixed="right" align="right">
                <template #default="{ row }">
                  <el-button v-permission="'payment:view'" text @click="openPayments(row)">流水</el-button>
                  <el-button
                    v-if="row.payStatus === 2"
                    v-permission="'charge:refund'"
                    type="danger"
                    plain
                    @click="refund(row)"
                  >
                    {{ row.presStatus === 3 ? '退药退费' : '退费' }}
                  </el-button>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </TablePage>
      </el-tab-pane>

      <el-tab-pane name="refunds">
        <template #label>
          <span>退费审核</span>
          <b v-if="today.pendingRefundCount > 0" class="tab-badge">{{ today.pendingRefundCount }}</b>
        </template>
        <TablePage
          v-if="activeTab === 'refunds'"
          ref="refundReviewRef"
          :fetch="fetchRefundRequests"
          :show-status="false"
          keyword-placeholder="申请号 / 患者 / 收费单号"
          empty-title="暂无退费申请"
          empty-description="患者提交退费申请后，会在这里等待审核。"
        >
          <template #search="{ query }">
            <el-form-item>
              <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px">
                <el-option label="待审核" :value="1" />
                <el-option label="已通过" :value="2" />
                <el-option label="已拒绝" :value="3" />
              </el-select>
            </el-form-item>
          </template>

          <template #default="{ rows, loading }">
            <el-table v-loading="loading" :data="rows">
              <el-table-column label="患者与原因" min-width="220">
                <template #default="{ row }">
                  <div class="primary-cell">
                    <strong>{{ row.patientName }}</strong>
                    <span>{{ row.patientPhone || '无手机号' }}</span>
                  </div>
                  <small>{{ row.reason || '未填写申请原因' }}</small>
                </template>
              </el-table-column>
              <el-table-column label="金额" width="110" align="right">
                <template #default="{ row }">
                  <strong class="amount">¥{{ Number(row.amount).toFixed(2) }}</strong>
                </template>
              </el-table-column>
              <el-table-column label="审核状态" width="120">
                <template #default="{ row }">
                  <span class="neutral-tag" :class="{ pending: row.status === 1 }">
                    {{ REVIEW_STATUS[row.status] || '状态待确认' }}
                  </span>
                  <small>{{ PRES_STATUS[row.presStatus] || '取药状态待确认' }}</small>
                </template>
              </el-table-column>
              <el-table-column label="申请信息" min-width="190">
                <template #default="{ row }">
                  <span>申请 {{ row.applyTime }}</span>
                  <small>{{ row.requestNo }} · {{ row.chargeNo }}</small>
                  <small v-if="row.status !== 1">{{ row.reviewRemark || '无审核意见' }}</small>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="172" fixed="right" align="right">
                <template #default="{ row }">
                  <div v-if="row.status === 1" class="row-actions">
                    <el-button
                      v-permission="'charge:refund'"
                      type="primary"
                      class="core-action"
                      @click="approveRequest(row)"
                    >
                      通过
                    </el-button>
                    <el-button
                      v-permission="'charge:refund'"
                      type="danger"
                      plain
                      @click="rejectRequest(row)"
                    >
                      驳回
                    </el-button>
                  </div>
                  <span v-else class="muted">已处理</span>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </TablePage>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="collectVisible" title="收费确认" width="520px">
      <template v-if="current">
        <div class="dialog-patient">
          <strong>{{ current.patientName }}</strong>
          <span>{{ current.diagnosis }}</span>
        </div>
        <el-descriptions :column="3" border>
          <el-descriptions-item label="挂号费">¥{{ Number(current.regFee).toFixed(2) }}</el-descriptions-item>
          <el-descriptions-item label="处方金额">¥{{ Number(current.presAmount).toFixed(2) }}</el-descriptions-item>
          <el-descriptions-item label="应收合计">
            <strong class="amount big">¥{{ Number(current.totalAmount).toFixed(2) }}</strong>
          </el-descriptions-item>
        </el-descriptions>

        <el-form label-width="80px" style="margin-top: 16px">
          <el-form-item label="支付方式">
            <el-radio-group v-model="payType">
              <el-radio :value="1">现金</el-radio>
              <el-radio :value="2">微信</el-radio>
              <el-radio :value="3">支付宝</el-radio>
              <el-radio :value="4">医保</el-radio>
            </el-radio-group>
          </el-form-item>
        </el-form>
        <p class="dialog-note">
          {{ current.chargeKind === 'registration' ? '收费后患者可在就诊日到院签到候诊。' : '收费后处方状态变为「已缴费」，患者即可到药房取药。' }}
        </p>
      </template>
      <template #footer>
        <el-button @click="collectVisible = false">取消</el-button>
        <el-button type="primary" :loading="collecting" @click="submitCollect">确认收费</el-button>
      </template>
    </el-dialog>
    <el-drawer v-model="paymentVisible" title="支付流水" size="620px">
      <el-table v-loading="paymentLoading" :data="paymentRows">
        <el-table-column prop="paidTime" label="时间" width="170" />
        <el-table-column label="类型" width="80"><template #default="{ row }">{{ row.refundOfId ? '退款' : '支付' }}</template></el-table-column>
        <el-table-column label="金额" align="right"><template #default="{ row }">¥{{ Number(row.amount).toFixed(2) }}</template></el-table-column>
        <el-table-column label="渠道"><template #default="{ row }">{{ PAY_TYPES[row.channel] }}</template></el-table-column>
        <el-table-column prop="remark" label="备注" />
      </el-table>
    </el-drawer>
  </div>
</template>

<style scoped>
.charge-page {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 12px;
  min-width: 0;
}

.charge-page > *,
.charge-tabs,
.charge-tabs :deep(.el-tabs__content),
.charge-tabs :deep(.el-tab-pane) {
  min-width: 0;
  max-width: 100%;
}

.charge-summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  padding: 16px 20px;
  background: var(--bg-surface);
  border: 1px solid var(--line-hairline);
  border-radius: 14px;
}

.summary-primary {
  display: flex;
  align-items: baseline;
  gap: 10px;
  color: var(--ink-secondary);
  font-size: 14px;
}

.summary-primary strong {
  color: var(--ink-primary);
  font-size: 24px;
  font-variant-numeric: tabular-nums;
}

.summary-primary em {
  color: #934927;
  font-size: 16px;
  font-style: normal;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
}

.summary-secondary {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 6px 16px;
  color: var(--ink-secondary);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.charge-tabs :deep(.el-tabs__header) {
  margin-bottom: 12px;
}

.tab-badge {
  display: inline-grid;
  min-width: 21px;
  height: 21px;
  margin-left: 6px;
  padding: 0 5px;
  color: #fff;
  background: var(--el-color-warning);
  border-radius: 999px;
  font-size: 11px;
  line-height: 21px;
  place-items: center;
}

.primary-cell {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 4px 8px;
}

.primary-cell strong,
.secondary-strong {
  color: var(--ink-primary);
  font-weight: 680;
}

.primary-cell span,
.primary-cell + small,
.secondary-strong + small,
.breakdown,
.muted {
  color: var(--ink-secondary);
  font-size: 13px;
}

.primary-cell + small,
.secondary-strong + small {
  display: block;
  margin-top: 3px;
}

.amount,
.secondary-strong,
.breakdown {
  display: block;
}

.amount {
  color: var(--ink-primary);
  font-size: 16px;
  font-variant-numeric: tabular-nums;
  font-weight: 720;
}

.amount.big {
  font-size: 20px;
}

.neutral-tag {
  display: inline-flex;
  padding: 3px 8px;
  color: #12633f;
  background: #e6f2eb;
  border-radius: 999px;
  font-size: 13px;
  font-weight: 650;
}

.neutral-tag.refunded {
  color: #9d2e25;
  background: #fbecea;
}

.neutral-tag.pending {
  color: #8e4a25;
  background: #eef4fb;
}

.row-actions {
  display: flex;
  justify-content: flex-end;
  gap: 6px;
}

.collect-fee-button {
  min-width: 116px;
  justify-content: center;
  white-space: nowrap;
}

.dialog-patient {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 14px;
}

.dialog-patient strong {
  font-size: 18px;
}

.dialog-patient span,
.dialog-note {
  color: var(--ink-secondary);
  font-size: 13px;
  line-height: 1.6;
}

@media (max-width: 900px) {
  .charge-summary {
    align-items: flex-start;
    flex-direction: column;
  }

  .summary-secondary {
    justify-content: flex-start;
    overflow-wrap: anywhere;
  }
}

@media (max-width: 520px) {
  .summary-primary {
    flex-wrap: wrap;
  }

  .row-actions {
    min-width: 154px;
  }
}
</style>
