<script setup>
import { computed, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { pharmacyApi } from '../../api/pharmacy'

const tableRef = ref()
const drawerVisible = ref(false)
const detail = ref(null)
const loadingDetail = ref(false)
const dispensing = ref(false)

const STATUS = {
  1: { text: '待缴费', type: 'warning' },
  2: { text: '已缴费', type: 'primary' },
  3: { text: '已发药', type: 'success' },
  4: { text: '已退药', type: 'info' }
}

const hasShortage = computed(() => (detail.value?.items || []).some((item) => item.shortage))

function fetchData(params) {
  return pharmacyApi.dispensePage(params)
}

async function openDetail(row) {
  drawerVisible.value = true
  loadingDetail.value = true
  detail.value = null
  try {
    detail.value = await pharmacyApi.dispenseDetail(row.presId)
  } finally {
    loadingDetail.value = false
  }
}

async function doDispense() {
  if (!detail.value) {
    return
  }
  if (hasShortage.value) {
    ElMessage.warning('存在可用批次库存不足的药品，无法发药')
    return
  }
  const confirm = await ElMessageBox.confirm(
    `确认发药：${detail.value.patientName} / ${detail.value.presNo}？退药时药品将按本次发药批次回补。`,
    '发药确认',
    { type: 'warning' }
  ).catch(() => false)
  if (!confirm) {
    return
  }
  dispensing.value = true
  try {
    const result = await pharmacyApi.dispense(detail.value.presId)
    ElMessage.success(`发药成功：${result.presNo}，共 ${result.itemCount} 种药品`)
    drawerVisible.value = false
    tableRef.value.load()
  } finally {
    dispensing.value = false
  }
}
</script>

<template>
  <TablePage ref="tableRef" title="发药队列" :fetch="fetchData" :show-status="false" keyword-placeholder="处方号 / 患者姓名">
    <template #search="{ query }">
      <el-form-item>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px">
          <el-option label="已缴费（待发药）" :value="2" />
          <el-option label="已发药" :value="3" />
          <el-option label="已退药" :value="4" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="presNo" label="处方号" width="180" />
        <el-table-column prop="patientName" label="患者" width="100" />
        <el-table-column prop="doctorName" label="开方医生" width="110" />
        <el-table-column prop="diagnosis" label="诊断" min-width="160" />
        <el-table-column label="金额" width="100">
          <template #default="{ row }">
            <span class="money">¥{{ Number(row.totalAmount).toFixed(2) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="itemCount" label="药品数" width="80" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="STATUS[row.status]?.type" size="small">{{ STATUS[row.status]?.text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="开方时间" width="170" />
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">查看明细</el-button>
            <el-button
              v-if="row.status === 1 || row.status === 2"
              v-permission="'pharmacy:dispense'"
              link
              type="success"
              @click="openDetail(row)"
            >
              发药
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </TablePage>

  <el-drawer v-model="drawerVisible" title="处方明细与发药" size="720px">
    <div v-loading="loadingDetail">
      <template v-if="detail">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="处方号">{{ detail.presNo }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="STATUS[detail.status]?.type" size="small">{{ STATUS[detail.status]?.text }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="患者">{{ detail.patientName }}（{{ detail.patientGender === 1 ? '男' : '女' }}）</el-descriptions-item>
          <el-descriptions-item label="手机号">{{ detail.patientPhone || '—' }}</el-descriptions-item>
          <el-descriptions-item label="科室 / 医生">{{ detail.deptName }} / {{ detail.doctorName }}</el-descriptions-item>
          <el-descriptions-item label="金额">
            <span class="money">¥{{ Number(detail.totalAmount).toFixed(2) }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="诊断" :span="2">{{ detail.diagnosis }}</el-descriptions-item>
          <el-descriptions-item label="医嘱" :span="2">{{ detail.advice || '—' }}</el-descriptions-item>
        </el-descriptions>

        <el-alert
          v-if="detail.allergyHistory"
          type="error"
          :closable="false"
          :title="`过敏史：${detail.allergyHistory}`"
          style="margin: 12px 0"
        />

        <el-table :data="detail.items" border size="small">
          <el-table-column prop="medicineName" label="药品" min-width="150" />
          <el-table-column prop="spec" label="规格" width="120" />
          <el-table-column prop="quantity" label="应发" width="80" />
          <el-table-column prop="availableQuantity" label="可用库存" width="100">
            <template #default="{ row }">
              <span :class="row.shortage ? 'danger' : ''">{{ row.availableQuantity }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="stockTotal" label="总库存" width="90" />
          <el-table-column label="单价" width="90">
            <template #default="{ row }">¥{{ Number(row.unitPrice).toFixed(2) }}</template>
          </el-table-column>
          <el-table-column label="小计" width="100">
            <template #default="{ row }">¥{{ Number(row.subtotal).toFixed(2) }}</template>
          </el-table-column>
          <el-table-column label="校验" width="90">
            <template #default="{ row }">
              <el-tag :type="row.shortage ? 'danger' : 'success'" size="small">
                {{ row.shortage ? '不足' : '可发' }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>

        <el-alert
          v-if="hasShortage"
          type="warning"
          :closable="false"
          title="存在可用批次库存不足的药品（已过期批次不计入可用库存），请先入库后再发药。"
          style="margin-top: 12px"
        />

        <div class="drawer-footer">
          <el-button @click="drawerVisible = false">关闭</el-button>
          <el-button
            v-permission="'pharmacy:dispense'"
            type="primary"
            :loading="dispensing"
            :disabled="detail.status === 3 || detail.status === 4 || hasShortage"
            @click="doDispense"
          >
            确认发药
          </el-button>
        </div>
      </template>
    </div>
  </el-drawer>
</template>

<style scoped>
.money {
  color: #f56c6c;
  font-weight: 600;
}

.danger {
  color: #f56c6c;
  font-weight: 600;
}

.drawer-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 16px;
}
</style>
