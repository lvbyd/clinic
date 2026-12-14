<script setup>
import { onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { patientApi } from '../../api/patient'

const activeTab = ref('pending')
const pending = ref([])
const prescriptions = ref([])
const charges = ref([])
const loading = ref(false)

const payVisible = ref(false)
const paying = ref(false)
const current = ref(null)
const payType = ref(1)

const PRES_STATUS = {
  1: { text: '待缴费', type: 'warning' },
  2: { text: '已缴费', type: 'primary' },
  3: { text: '已发药', type: 'success' },
  4: { text: '已退', type: 'info' }
}

const PAY_TYPES = { 1: '现金', 2: '微信', 3: '支付宝', 4: '医保' }
const PAY_STATUS = {
  1: { text: '未支付', type: 'info' },
  2: { text: '已支付', type: 'success' },
  3: { text: '已退款', type: 'danger' }
}

async function loadPending() {
  loading.value = true
  try {
    pending.value = (await patientApi.pendingCharges()) || []
  } finally {
    loading.value = false
  }
}

async function loadPrescriptions() {
  loading.value = true
  try {
    const data = await patientApi.prescriptions({ page: 1, size: 20 })
    prescriptions.value = data?.records || []
  } finally {
    loading.value = false
  }
}

async function loadCharges() {
  loading.value = true
  try {
    const data = await patientApi.charges({ page: 1, size: 20 })
    charges.value = data?.records || []
  } finally {
    loading.value = false
  }
}

function openPay(pres) {
  current.value = pres
  payType.value = 2
  payVisible.value = true
}

async function submitPay() {
  if (!current.value) {
    return
  }
  paying.value = true
  try {
    await patientApi.pay({ presId: current.value.presId, payType: payType.value })
    ElMessage.success(`缴费成功，共 ¥${Number(current.value.totalAmount).toFixed(2)}，请到药房取药`)
    payVisible.value = false
    await Promise.all([loadPending(), loadPrescriptions(), loadCharges()])
  } finally {
    paying.value = false
  }
}

onMounted(loadPending)

watch(activeTab, (tab) => {
  if (tab === 'all') {
    loadPrescriptions()
  } else if (tab === 'charges') {
    loadCharges()
  }
})
</script>

<template>
  <el-tabs v-model="activeTab">
    <el-tab-pane label="待缴费" name="pending">
      <div v-loading="loading">
        <el-empty v-if="!pending.length" description="没有待缴费的处方" :image-size="80" />
        <div v-else class="pending-list">
          <el-card v-for="pres in pending" :key="pres.presId" shadow="never" class="pending-card">
            <div class="head">
              <div>
                <strong>{{ pres.diagnosis }}</strong>
                <span class="muted">处方号 {{ pres.presNo }}</span>
              </div>
              <div class="money">¥{{ Number(pres.totalAmount).toFixed(2) }}</div>
            </div>
            <div class="items">
              <span v-for="item in pres.items" :key="item.medicineName" class="item">
                {{ item.medicineName }} × {{ item.quantity }}
              </span>
            </div>
            <div class="foot">
              <span class="muted">
                挂号费 ¥{{ Number(pres.regFee).toFixed(2) }} + 药费 ¥{{ Number(pres.presAmount).toFixed(2) }}
              </span>
              <el-button type="primary" size="small" @click="openPay(pres)">在线缴费</el-button>
            </div>
          </el-card>
        </div>
      </div>
    </el-tab-pane>

    <el-tab-pane label="全部处方" name="all">
      <div v-loading="loading">
        <el-empty v-if="!prescriptions.length" description="暂无处方记录" :image-size="80" />
        <el-table v-else :data="prescriptions" border size="small">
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
                    <template #default="{ row: item }">¥{{ Number(item.subtotal).toFixed(2) }}</template>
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
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="PRES_STATUS[row.status]?.type" size="small">
                {{ PRES_STATUS[row.status]?.text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="开方时间" width="170" />
          <el-table-column label="操作" width="100">
            <template #default="{ row }">
              <el-button v-if="row.status === 1" link type="primary" @click="openPay(row)">去缴费</el-button>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-tab-pane>

    <el-tab-pane label="缴费记录" name="charges">
      <div v-loading="loading">
        <el-empty v-if="!charges.length" description="暂无缴费记录" :image-size="80" />
        <el-table v-else :data="charges" border size="small">
          <el-table-column prop="chargeNo" label="收费单号" width="190" />
          <el-table-column label="金额" width="110">
            <template #default="{ row }">
              <span class="money">¥{{ Number(row.amount).toFixed(2) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="支付方式" width="100">
            <template #default="{ row }">{{ PAY_TYPES[row.payType] }}</template>
          </el-table-column>
          <el-table-column label="渠道" width="90">
            <template #default="{ row }">{{ row.channel === 2 ? '自助' : '窗口' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="PAY_STATUS[row.payStatus]?.type" size="small">
                {{ PAY_STATUS[row.payStatus]?.text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="payTime" label="缴费时间" width="170" />
          <el-table-column prop="refundReason" label="退费原因" min-width="140">
            <template #default="{ row }">{{ row.refundReason || '—' }}</template>
          </el-table-column>
        </el-table>
      </div>
    </el-tab-pane>
  </el-tabs>

  <el-dialog v-model="payVisible" title="在线缴费" width="460px">
    <template v-if="current">
      <el-descriptions :column="1" border>
        <el-descriptions-item label="处方号">{{ current.presNo }}</el-descriptions-item>
        <el-descriptions-item label="诊断">{{ current.diagnosis }}</el-descriptions-item>
        <el-descriptions-item label="挂号费">¥{{ Number(current.regFee).toFixed(2) }}</el-descriptions-item>
        <el-descriptions-item label="药费">¥{{ Number(current.presAmount).toFixed(2) }}</el-descriptions-item>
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
      <el-alert type="info" :closable="false" title="缴费后请凭处方号到药房取药" />
    </template>
    <template #footer>
      <el-button @click="payVisible = false">取消</el-button>
      <el-button type="primary" :loading="paying" @click="submitPay">确认支付</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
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

.muted {
  color: #909399;
  font-size: 12px;
}

.expand {
  padding: 8px 16px;
}
</style>
