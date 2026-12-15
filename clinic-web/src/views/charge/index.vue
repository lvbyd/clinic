<script setup>
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { chargeApi } from '../../api/charge'

const pendingRef = ref()
const recordRef = ref()
const refundReviewRef = ref()
const route = useRoute()
const tabNames = ['pending', 'records', 'refunds']
const activeTab = ref(tabNames.includes(route.query.tab) ? route.query.tab : 'pending')

const collectVisible = ref(false)
const collecting = ref(false)
const current = ref(null)
const payType = ref(1)

const today = ref({ count: 0, amount: 0, refundCount: 0, refundAmount: 0 })

const PAY_TYPES = { 1: '现金', 2: '微信', 3: '支付宝', 4: '医保' }
const PAY_STATUS = {
  1: { text: '未支付', type: 'info' },
  2: { text: '已支付', type: 'success' },
  3: { text: '已退款', type: 'danger' }
}
const REVIEW_STATUS = {
  1: { text: '待审核', type: 'warning' },
  2: { text: '已通过', type: 'success' },
  3: { text: '已拒绝', type: 'danger' }
}
const PRES_STATUS = {
  1: { text: '未缴费', type: 'warning' },
  2: { text: '待取药', type: 'primary' },
  3: { text: '已取药', type: 'success' },
  4: { text: '已退费', type: 'info' }
}

watch(
  () => route.query.tab,
  (tab) => {
    activeTab.value = tabNames.includes(tab) ? tab : 'pending'
  }
)

function fetchPending(params) {
  return chargeApi.pendingPage(params)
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

function openCollect(row) {
  current.value = row
  payType.value = 1
  collectVisible.value = true
}

async function submitCollect() {
  collecting.value = true
  try {
    await chargeApi.collect({ presId: current.value.presId, payType: payType.value })
    ElMessage.success(`收费成功，应收 ¥${Number(current.value.totalAmount).toFixed(2)}`)
    collectVisible.value = false
    pendingRef.value?.load()
    recordRef.value?.load()
    loadToday()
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
  if (!result) {
    return
  }
  await chargeApi.refund(row.id, result.value)
  ElMessage.success('退费成功，收费、处方、挂号和药品库存已同步')
  recordRef.value?.load()
  loadToday()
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
  if (!result) {
    return
  }
  await chargeApi.approveRefundRequest(row.id, { remark: result.value || '' })
  ElMessage.success('审核通过，退费、退药和库存状态已同步')
  refundReviewRef.value?.load()
  recordRef.value?.load()
  loadToday()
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
  if (!result) {
    return
  }
  await chargeApi.rejectRefundRequest(row.id, { remark: result.value })
  ElMessage.success('申请已驳回，患者可修改原因后重新申请')
  refundReviewRef.value?.load()
}

onMounted(loadToday)
</script>

<template>
  <div>
    <div class="today-bar">
      <el-card shadow="never" class="stat">
        <div class="label">今日收费笔数</div>
        <div class="value">{{ today.count }}</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="label">今日收入</div>
        <div class="value money">¥{{ Number(today.amount || 0).toFixed(2) }}</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="label">今日退费笔数</div>
        <div class="value">{{ today.refundCount }}</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="label">今日退费金额</div>
        <div class="value danger">¥{{ Number(today.refundAmount || 0).toFixed(2) }}</div>
      </el-card>
    </div>

    <el-tabs v-model="activeTab">
      <el-tab-pane label="待收费" name="pending">
        <TablePage
          v-if="activeTab === 'pending'"
          ref="pendingRef"
          title="待收费处方"
          :fetch="fetchPending"
          :show-status="false"
          keyword-placeholder="处方号 / 患者姓名"
        >
          <template #default="{ rows, loading }">
            <el-table v-loading="loading" :data="rows" border stripe>
              <el-table-column prop="presNo" label="处方号" width="180" />
              <el-table-column prop="regNo" label="挂号单号" width="170" />
              <el-table-column label="患者" width="120">
                <template #default="{ row }">
                  {{ row.patientName }}（{{ row.patientGender === 1 ? '男' : '女' }}）
                </template>
              </el-table-column>
              <el-table-column prop="diagnosis" label="诊断" min-width="150" />
              <el-table-column label="挂号费" width="100">
                <template #default="{ row }">¥{{ Number(row.regFee).toFixed(2) }}</template>
              </el-table-column>
              <el-table-column label="处方金额" width="110">
                <template #default="{ row }">¥{{ Number(row.presAmount).toFixed(2) }}</template>
              </el-table-column>
              <el-table-column label="应收合计" width="110">
                <template #default="{ row }">
                  <span class="money">¥{{ Number(row.totalAmount).toFixed(2) }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="createTime" label="开方时间" width="170" />
              <el-table-column label="操作" width="90" fixed="right">
                <template #default="{ row }">
                  <el-button v-permission="'charge:add'" type="primary" link @click="openCollect(row)">
                    收费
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
          title="收费记录"
          :fetch="fetchRecords"
          :show-status="false"
          keyword-placeholder="收费单号"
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
              </el-select>
            </el-form-item>
          </template>

          <template #default="{ rows, loading }">
            <el-table v-loading="loading" :data="rows" border stripe>
              <el-table-column prop="chargeNo" label="收费单号" width="180" />
              <el-table-column prop="patientName" label="患者" width="100" />
              <el-table-column prop="regNo" label="挂号单号" width="170" />
              <el-table-column label="金额" width="110">
                <template #default="{ row }">
                  <span class="money">¥{{ Number(row.amount).toFixed(2) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="拆分" width="150">
                <template #default="{ row }">
                  <span class="muted">挂号 {{ Number(row.regFee).toFixed(2) }}</span>
                  <br />
                  <span class="muted">处方 {{ Number(row.presAmount).toFixed(2) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="支付方式" width="100">
                <template #default="{ row }">{{ PAY_TYPES[row.payType] }}</template>
              </el-table-column>
              <el-table-column label="状态" width="100">
                <template #default="{ row }">
                  <el-tag :type="PAY_STATUS[row.payStatus]?.type" size="small">
                    {{ PAY_STATUS[row.payStatus]?.text }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="cashierName" label="收费员" width="100" />
              <el-table-column prop="payTime" label="收费时间" width="170" />
              <el-table-column label="退费" min-width="160">
                <template #default="{ row }">
                  <div v-if="row.payStatus === 3">
                    <span class="muted">{{ row.refundTime }}</span>
                    <div class="muted">{{ row.refundReason || '未填写原因' }}</div>
                  </div>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="90" fixed="right">
                <template #default="{ row }">
                  <el-button
                    v-if="row.payStatus === 2"
                    v-permission="'charge:refund'"
                    type="danger"
                    link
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

      <el-tab-pane label="退费审核" name="refunds">
        <TablePage
          v-if="activeTab === 'refunds'"
          ref="refundReviewRef"
          title="患者退费申请"
          :fetch="fetchRefundRequests"
          :show-status="false"
          keyword-placeholder="申请号 / 患者 / 收费单号"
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
            <el-table v-loading="loading" :data="rows" border stripe>
              <el-table-column prop="requestNo" label="申请号" width="190" />
              <el-table-column prop="applyTime" label="申请时间" width="170" />
              <el-table-column label="患者" width="130">
                <template #default="{ row }">
                  {{ row.patientName }}
                  <div class="muted">{{ row.patientPhone }}</div>
                </template>
              </el-table-column>
              <el-table-column prop="chargeNo" label="收费单号" width="180" />
              <el-table-column label="金额" width="100">
                <template #default="{ row }">
                  <span class="money">¥{{ Number(row.amount).toFixed(2) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="取药状态" width="100">
                <template #default="{ row }">
                  <el-tag :type="PRES_STATUS[row.presStatus]?.type" size="small">
                    {{ PRES_STATUS[row.presStatus]?.text }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="reason" label="申请原因" min-width="180" />
              <el-table-column label="审核状态" width="100">
                <template #default="{ row }">
                  <el-tag :type="REVIEW_STATUS[row.status]?.type" size="small">
                    {{ REVIEW_STATUS[row.status]?.text }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="审核信息" min-width="180">
                <template #default="{ row }">
                  <template v-if="row.status !== 1">
                    <div>{{ row.reviewerName }} · {{ row.reviewTime }}</div>
                    <div class="muted">{{ row.reviewRemark || '无审核意见' }}</div>
                  </template>
                  <span v-else class="muted">等待处理</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="150" fixed="right">
                <template #default="{ row }">
                  <template v-if="row.status === 1">
                    <el-button
                      v-permission="'charge:refund'"
                      link
                      type="success"
                      @click="approveRequest(row)"
                    >
                      通过
                    </el-button>
                    <el-button
                      v-permission="'charge:refund'"
                      link
                      type="danger"
                      @click="rejectRequest(row)"
                    >
                      驳回
                    </el-button>
                  </template>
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
        <el-descriptions :column="1" border>
          <el-descriptions-item label="患者">
            {{ current.patientName }}（{{ current.patientGender === 1 ? '男' : '女' }}）
          </el-descriptions-item>
          <el-descriptions-item label="处方号">{{ current.presNo }}</el-descriptions-item>
          <el-descriptions-item label="诊断">{{ current.diagnosis }}</el-descriptions-item>
          <el-descriptions-item label="挂号费">¥{{ Number(current.regFee).toFixed(2) }}</el-descriptions-item>
          <el-descriptions-item label="处方金额">¥{{ Number(current.presAmount).toFixed(2) }}</el-descriptions-item>
          <el-descriptions-item label="应收合计">
            <span class="money big">¥{{ Number(current.totalAmount).toFixed(2) }}</span>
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
        <el-alert
          type="info"
          :closable="false"
          title="收费后处方状态变为「已缴费」，患者即可到药房取药。"
        />
      </template>
      <template #footer>
        <el-button @click="collectVisible = false">取消</el-button>
        <el-button type="primary" :loading="collecting" @click="submitCollect">确认收费</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.today-bar {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 12px;
}

.stat .label {
  font-size: 13px;
  color: #909399;
}

.stat .value {
  margin-top: 6px;
  font-size: 22px;
  font-weight: 600;
}

.money {
  color: #f56c6c;
  font-weight: 600;
}

.money.big {
  font-size: 18px;
}

.danger {
  color: #f56c6c;
  font-weight: 600;
}

.muted {
  color: #909399;
  font-size: 12px;
}
</style>
