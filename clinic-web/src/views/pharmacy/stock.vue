<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { pharmacyApi } from '../../api/pharmacy'

const route = useRoute()
const tableRef = ref()
const activeRisk = ref('')
const summary = ref({ lowStock: 0, nearExpiry: 0, expired: 0 })
const summaryLoading = ref(false)

const batchVisible = ref(false)
const batchRows = ref([])
const batchLoading = ref(false)
const currentMed = ref(null)

const inboundVisible = ref(false)
const inboundRef = ref()
const inbound = reactive({
  medicineId: null,
  medName: '',
  batchNo: '',
  productionDate: '',
  expireDate: '',
  quantity: 1,
  remark: ''
})
const inboundRules = {
  batchNo: [{ required: true, message: '请输入批号', trigger: 'blur' }],
  expireDate: [{ required: true, message: '请选择有效期', trigger: 'change' }],
  quantity: [{ required: true, message: '请输入数量', trigger: 'blur' }]
}

const logVisible = ref(false)
const logRows = ref([])
const logLoading = ref(false)
const logMed = ref(null)
const traceVisible = ref(false), traceRows = ref([]), traceLoading = ref(false), traceBatch = ref('')

const BATCH_STATE = { 1: '正常', 2: '近效期', 3: '已过期' }
const LOG_TYPE = { 1: '入库', 2: '发药', 3: '退药', 4: '报损' }

const emptyTitle = computed(() => {
  const copy = {
    low: '暂无低库存药品',
    near: '暂无近效期药品',
    expired: '暂无过期批次'
  }
  return copy[activeRisk.value] || '暂无药品库存记录'
})

function fetchData(params) {
  return pharmacyApi.stockPage(params)
}

async function loadSummary() {
  summaryLoading.value = true
  try {
    summary.value = (await pharmacyApi.stockSummary()) || summary.value
  } finally {
    summaryLoading.value = false
  }
}

async function applyRisk(type) {
  const next = activeRisk.value === type ? '' : type
  activeRisk.value = next
  const query = tableRef.value?.query
  if (!query) return
  query.page = 1
  query.warnOnly = next === 'low' ? true : undefined
  query.risk = next === 'near' || next === 'expired' ? next : undefined
  tableRef.value.search()
}

async function openBatches(row) {
  currentMed.value = row
  batchVisible.value = true
  batchLoading.value = true
  try {
    batchRows.value = (await pharmacyApi.batches(row.id)) || []
  } finally {
    batchLoading.value = false
  }
}

function openInbound(row) {
  currentMed.value = row
  Object.assign(inbound, {
    medicineId: row.id,
    medName: row.medName,
    batchNo: '',
    productionDate: '',
    expireDate: '',
    quantity: 1,
    remark: ''
  })
  inboundVisible.value = true
}

async function submitInbound() {
  const valid = await inboundRef.value.validate().catch(() => false)
  if (!valid) return
  await pharmacyApi.createBatch({
    medicineId: inbound.medicineId,
    batchNo: inbound.batchNo,
    productionDate: inbound.productionDate || null,
    expireDate: inbound.expireDate,
    quantity: inbound.quantity,
    remark: inbound.remark
  })
  ElMessage.success('入库成功，库存已更新')
  inboundVisible.value = false
  tableRef.value.load()
  await loadSummary()
  if (batchVisible.value && currentMed.value?.id === inbound.medicineId) {
    batchRows.value = (await pharmacyApi.batches(inbound.medicineId)) || []
  }
}

async function openLogs(row) {
  logMed.value = row
  logVisible.value = true
  logLoading.value = true
  try {
    const data = await pharmacyApi.logs({ medicineId: row.id, page: 1, size: 20 })
    logRows.value = data?.records || []
  } finally {
    logLoading.value = false
  }
}

async function openTrace(batchNo) {
  traceBatch.value = batchNo; traceVisible.value = true; traceLoading.value = true
  try {
    traceRows.value = await pharmacyApi.trace?.(batchNo) || []
  } catch {
    traceRows.value = []
  } finally { traceLoading.value = false }
}

onMounted(loadSummary)
</script>

<template>
  <div class="stock-page">
    <section class="risk-summary" :aria-busy="summaryLoading" aria-label="库存风险摘要">
      <button type="button" :class="{ active: activeRisk === 'low' }" @click="applyRisk('low')">
        <span>低库存</span>
        <strong>{{ summary.lowStock }}</strong>
        <small>种药品低于预警值</small>
      </button>
      <button type="button" :class="{ active: activeRisk === 'near' }" @click="applyRisk('near')">
        <span>近效期</span>
        <strong>{{ summary.nearExpiry }}</strong>
        <small>种药品需优先使用</small>
      </button>
      <button type="button" class="danger" :class="{ active: activeRisk === 'expired' }" @click="applyRisk('expired')">
        <span>已过期</span>
        <strong>{{ summary.expired }}</strong>
        <small>种药品存在过期批次</small>
      </button>
      <p>点击风险项筛选药品；入库用于补充批次，流水用于核对出入库去向。</p>
    </section>

    <TablePage
      ref="tableRef"
      :fetch="fetchData"
      :initial-query="{ warnOnly: route.query.warnOnly === '1' ? true : undefined }"
      :show-status="false"
      keyword-placeholder="药品名称 / 编码"
      :empty-title="emptyTitle"
      empty-description="可清除当前风险筛选，或使用右上角“更多筛选”调整条件。"
      @reset="activeRisk = ''"
    >
      <template #default="{ rows, loading }">
        <el-table v-loading="loading" :data="rows">
          <el-table-column label="药品" min-width="220">
            <template #default="{ row }">
              <div class="primary-cell">
                <strong>{{ row.medName }}</strong>
                <span>{{ row.spec || '规格待确认' }}</span>
              </div>
              <small>{{ row.medCode }} · {{ row.type || '未分类' }}</small>
            </template>
          </el-table-column>
          <el-table-column label="现有库存" width="130" align="right">
            <template #default="{ row }">
              <strong class="stock-number" :class="{ danger: row.warn }">{{ row.stockTotal }}</strong>
              <small>预警值 {{ row.warnStock }}</small>
            </template>
          </el-table-column>
          <el-table-column label="风险" min-width="170">
            <template #default="{ row }">
              <div class="risk-line">
                <span v-if="row.warn" class="risk-pill danger">低库存</span>
                <span v-if="row.nearExpiryCount > 0" class="risk-pill warning">近效期 {{ row.nearExpiryCount }}</span>
                <span v-if="row.expiredCount > 0" class="risk-pill danger">过期 {{ row.expiredCount }}</span>
                <span v-if="!row.warn && row.nearExpiryCount === 0 && row.expiredCount === 0" class="normal">正常</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="单价" width="100" align="right">
            <template #default="{ row }">¥{{ Number(row.price).toFixed(2) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="190" fixed="right" align="right">
            <template #default="{ row }">
              <div class="row-actions">
                <el-button
                  v-permission="'stock:edit'"
                  type="primary"
                  class="core-action"
                  @click="openInbound(row)"
                >
                  入库
                </el-button>
                <el-button text @click="openBatches(row)">批次</el-button>
                <el-button text @click="openLogs(row)">流水</el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </TablePage>

    <el-drawer v-model="batchVisible" :title="`批次明细 · ${currentMed?.medName || ''}`" size="640px">
      <el-table v-loading="batchLoading" :data="batchRows">
        <el-table-column prop="batchNo" label="批号" width="140" />
        <el-table-column prop="expireDate" label="有效期至" width="120" />
        <el-table-column prop="quantity" label="剩余数量" width="100" align="right" />
        <el-table-column prop="expireDays" label="剩余天数" width="100" align="right" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="risk-pill" :class="row.state === 3 ? 'danger' : row.state === 2 ? 'warning' : 'normal'">
              {{ BATCH_STATE[row.state] || '待确认' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" align="right">
          <template #default="{ row }">
            <el-button v-permission="'stock:edit'" text type="primary" @click="openInbound(currentMed)">补货</el-button>
            <el-button v-permission="'dispense:trace'" text @click="openTrace(row.batchNo)">追溯</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="drawer-tip">发药按有效期升序优先出库，已过期批次不会参与发药。</div>
    </el-drawer>

    <el-dialog v-model="inboundVisible" title="批次入库" width="520px">
      <el-form ref="inboundRef" :model="inbound" :rules="inboundRules" label-width="90px">
        <el-form-item label="药品"><el-input :model-value="inbound.medName" disabled /></el-form-item>
        <el-form-item label="批号" prop="batchNo">
          <el-input v-model="inbound.batchNo" maxlength="32" placeholder="同批号补货会自动累加" />
        </el-form-item>
        <el-form-item label="生产日期">
          <el-date-picker v-model="inbound.productionDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="有效期至" prop="expireDate">
          <el-date-picker v-model="inbound.expireDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="入库数量" prop="quantity">
          <el-input-number v-model="inbound.quantity" :min="1" :max="99999" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="inbound.remark" maxlength="120" placeholder="如 供应商到货 / 盘盈" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="inboundVisible = false">取消</el-button>
        <el-button type="primary" :loading="false" @click="submitInbound">确认入库</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="logVisible" :title="`库存流水 · ${logMed?.medName || ''}`" size="720px">
      <el-table v-loading="logLoading" :data="logRows">
        <el-table-column prop="createTime" label="时间" width="170" />
        <el-table-column label="类型" width="80">
          <template #default="{ row }">{{ LOG_TYPE[row.type] || '未知' }}</template>
        </el-table-column>
        <el-table-column prop="quantity" label="数量" width="80" align="right" />
        <el-table-column prop="batchNo" label="批号" width="140" />
        <el-table-column prop="bizNo" label="业务单号" width="170" />
        <el-table-column prop="operatorName" label="操作人" width="100" />
        <el-table-column prop="remark" label="备注" min-width="160" />
      </el-table>
    </el-drawer>
    <el-dialog v-model="traceVisible" :title="`批次追溯 · ${traceBatch}`" width="720px">
      <el-table v-loading="traceLoading" :data="traceRows">
        <el-table-column prop="presNo" label="处方号"/><el-table-column prop="patientName" label="患者"/>
        <el-table-column prop="patientPhone" label="手机号"/><el-table-column prop="quantity" label="发药数量"/>
        <el-table-column prop="returnedQuantity" label="退回数量"/><el-table-column prop="dispensedTime" label="发药时间"/>
      </el-table>
    </el-dialog>
  </div>
</template>

<style scoped>
.stock-page {
  display: grid;
  gap: 12px;
}

.risk-summary {
  display: grid;
  grid-template-columns: repeat(3, minmax(150px, 220px)) minmax(220px, 1fr);
  gap: 8px;
  align-items: stretch;
  padding: 12px;
  background: var(--bg-surface);
  border: 1px solid var(--line-hairline);
  border-radius: 14px;
}

.risk-summary button {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 3px 8px;
  min-height: 68px;
  padding: 10px 12px;
  color: var(--ink-secondary);
  text-align: left;
  background: #f8faf9;
  border: 1px solid var(--line-hairline);
  border-radius: 9px;
  cursor: pointer;
  font: inherit;
}

.risk-summary button:hover,
.risk-summary button.active {
  border-color: var(--accent);
  background: var(--bg-accent-soft);
}

.risk-summary button.danger strong {
  color: #b9382c;
}

.risk-summary button > span {
  font-size: 13px;
  font-weight: 650;
}

.risk-summary button strong {
  grid-row: 1 / span 2;
  grid-column: 2;
  color: var(--ink-primary);
  font-size: 25px;
  font-variant-numeric: tabular-nums;
  line-height: 1;
}

.risk-summary button small {
  color: var(--ink-secondary);
  font-size: 12px;
}

.risk-summary p {
  align-self: center;
  margin: 0;
  padding: 0 10px;
  color: var(--ink-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.primary-cell {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 4px 8px;
}

.primary-cell strong {
  color: var(--ink-primary);
  font-weight: 680;
}

.primary-cell span,
.primary-cell + small,
.stock-number + small {
  color: var(--ink-secondary);
  font-size: 13px;
}

.primary-cell + small,
.stock-number + small {
  display: block;
  margin-top: 3px;
}

.stock-number {
  display: block;
  color: var(--ink-primary);
  font-size: 19px;
  font-variant-numeric: tabular-nums;
}

.stock-number.danger {
  color: #b9382c;
}

.risk-line,
.row-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 5px;
}

.risk-line {
  justify-content: flex-start;
}

.risk-pill {
  display: inline-flex;
  padding: 3px 7px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 650;
}

.risk-pill.danger {
  color: #a52e25;
  background: #fbecea;
}

.risk-pill.warning {
  color: #8e4a25;
  background: #eef4fb;
}

.risk-pill.normal,
.normal {
  color: #12633f;
  background: #e6f2eb;
}

.drawer-tip {
  margin-top: 12px;
  color: var(--ink-secondary);
  font-size: 13px;
}

@media (max-width: 1000px) {
  .risk-summary {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .risk-summary p {
    grid-column: 1 / -1;
  }
}

@media (max-width: 600px) {
  .risk-summary {
    grid-template-columns: 1fr;
  }

  .risk-summary p {
    grid-column: auto;
  }
}
</style>
