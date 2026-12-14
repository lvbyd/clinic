<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { pharmacyApi } from '../../api/pharmacy'

const tableRef = ref()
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

const BATCH_STATE = {
  1: { text: '正常', type: 'success' },
  2: { text: '近效期', type: 'warning' },
  3: { text: '已过期', type: 'danger' }
}

const LOG_TYPE = { 1: '入库', 2: '发药', 3: '退药', 4: '报损' }

function fetchData(params) {
  return pharmacyApi.stockPage(params)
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
  if (!valid) {
    return
  }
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
</script>

<template>
  <TablePage ref="tableRef" title="药品库存" :fetch="fetchData" :show-status="false" keyword-placeholder="药品名称 / 编码">
    <template #search="{ query }">
      <el-form-item>
        <el-checkbox v-model="query.warnOnly">只看库存预警</el-checkbox>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="medCode" label="编码" width="90" />
        <el-table-column prop="medName" label="药品名称" min-width="150" />
        <el-table-column prop="spec" label="规格" width="120" />
        <el-table-column prop="type" label="分类" width="100" />
        <el-table-column label="单价" width="90">
          <template #default="{ row }">¥{{ Number(row.price).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="库存" width="100">
          <template #default="{ row }">
            <span :class="row.warn ? 'danger' : 'ok'">{{ row.stockTotal }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="warnStock" label="预警值" width="90" />
        <el-table-column label="批次" width="80">
          <template #default="{ row }">{{ row.batchCount }}</template>
        </el-table-column>
        <el-table-column label="近效期" width="90">
          <template #default="{ row }">
            <el-tag v-if="row.nearExpiryCount > 0" type="warning" size="small">{{ row.nearExpiryCount }}</el-tag>
            <span v-else class="muted">0</span>
          </template>
        </el-table-column>
        <el-table-column label="已过期" width="90">
          <template #default="{ row }">
            <el-tag v-if="row.expiredCount > 0" type="danger" size="small">{{ row.expiredCount }}</el-tag>
            <span v-else class="muted">0</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openBatches(row)">批次</el-button>
            <el-button v-permission="'stock:edit'" link type="success" @click="openInbound(row)">入库</el-button>
            <el-button link type="info" @click="openLogs(row)">流水</el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </TablePage>

  <el-drawer v-model="batchVisible" :title="`批次明细 · ${currentMed?.medName || ''}`" size="640px">
    <el-table v-loading="batchLoading" :data="batchRows" border size="small">
      <el-table-column prop="batchNo" label="批号" width="140" />
      <el-table-column prop="productionDate" label="生产日期" width="110" />
      <el-table-column prop="expireDate" label="有效期至" width="110" />
      <el-table-column prop="quantity" label="剩余数量" width="100" />
      <el-table-column prop="expireDays" label="剩余天数" width="100" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="BATCH_STATE[row.state]?.type" size="small">{{ BATCH_STATE[row.state]?.text }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="90">
        <template #default="{ row }">
          <el-button v-permission="'stock:edit'" link type="primary" @click="openInbound(currentMed)">补货</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div class="drawer-tip">发药按有效期升序优先出库，已过期批次不会参与发药。</div>
  </el-drawer>

  <el-dialog v-model="inboundVisible" title="批次入库" width="520px">
    <el-form ref="inboundRef" :model="inbound" :rules="inboundRules" label-width="90px">
      <el-form-item label="药品">
        <el-input :model-value="inbound.medName" disabled />
      </el-form-item>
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
      <el-button type="primary" @click="submitInbound">确认入库</el-button>
    </template>
  </el-dialog>

  <el-drawer v-model="logVisible" :title="`库存流水 · ${logMed?.medName || ''}`" size="720px">
    <el-table v-loading="logLoading" :data="logRows" border size="small">
      <el-table-column label="类型" width="80">
        <template #default="{ row }">
          <el-tag :type="row.type === 1 ? 'success' : 'warning'" size="small">{{ LOG_TYPE[row.type] }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="quantity" label="数量" width="80" />
      <el-table-column prop="batchNo" label="批号" width="140" />
      <el-table-column prop="bizNo" label="业务单号" width="170" />
      <el-table-column prop="operatorName" label="操作人" width="100" />
      <el-table-column prop="remark" label="备注" min-width="160" />
      <el-table-column prop="createTime" label="时间" width="170" />
    </el-table>
  </el-drawer>
</template>

<style scoped>
.ok {
  color: #67c23a;
  font-weight: 600;
}

.danger {
  color: #f56c6c;
  font-weight: 600;
}

.muted {
  color: #909399;
}

.drawer-tip {
  margin-top: 12px;
  font-size: 12px;
  color: #909399;
}
</style>
