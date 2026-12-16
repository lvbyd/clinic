<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import PatientPageIntro from '../../components/PatientPageIntro.vue'
import { patientApi } from '../../api/patient'

const router = useRouter()
const tableRef = ref()

const STATUS = {
  1: { text: '待接诊', type: 'warning' },
  2: { text: '接诊中', type: 'primary' },
  3: { text: '已开方', type: 'success' },
  4: { text: '已完成', type: 'info' },
  5: { text: '已退号', type: 'danger' },
  6: { text: '已退费', type: 'danger' }
}

function fetchData(params) {
  return patientApi.registrations({
    page: params.page,
    size: params.size,
    visitStatus: params.visitStatus
  })
}

async function cancel(row) {
  const result = await ElMessageBox.prompt('请填写退号原因', `退号：${row.regNo}`, {
    inputValue: '行程有变，暂不就诊',
    confirmButtonText: '确认退号',
    cancelButtonText: '取消'
  }).catch(() => null)
  if (!result) {
    return
  }
  await patientApi.cancel(row.regId, result.value)
  ElMessage.success('退号成功，号源已释放')
  tableRef.value.load()
}

function goPrescriptions() {
  router.push('/patient/prescriptions')
}

function rebook(row) {
  router.push({
    path: '/patient/booking',
    query: {
      deptName: row.deptName || undefined,
      doctorName: row.doctorName || undefined
    }
  })
}
</script>

<template>
  <div class="patient-appointments">
    <PatientPageIntro
      eyebrow="Visits"
      title="我的挂号"
      description="查看候诊状态、就诊时间与历史记录。待接诊的挂号可以在这里申请退号。"
    >
      <el-button @click="router.push('/patient/prescriptions')">查看缴费取药</el-button>
    </PatientPageIntro>

    <TablePage
      ref="tableRef"
      title="挂号记录"
      :fetch="fetchData"
      :show-keyword="false"
      :show-status="false"
      empty-title="还没有挂号记录"
      empty-description="选择方便的时段完成预约后，挂号记录会显示在这里。"
    >
    <template #toolbar>
      <el-button type="primary" @click="router.push('/patient/booking')">在线挂号</el-button>
    </template>

    <template #search="{ query }">
      <el-form-item>
        <el-select v-model="query.visitStatus" placeholder="全部状态" clearable style="width: 140px">
          <el-option label="待接诊" :value="1" />
          <el-option label="接诊中" :value="2" />
          <el-option label="已开方" :value="3" />
          <el-option label="已完成" :value="4" />
          <el-option label="已退号" :value="5" />
          <el-option label="已退费" :value="6" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="regNo" label="挂号单号" width="180" />
        <el-table-column prop="deptName" label="科室" width="100" />
        <el-table-column prop="doctorName" label="医生" width="100" />
        <el-table-column label="就诊时间" width="190">
          <template #default="{ row }">{{ row.workDate }} {{ row.timeSlot }}</template>
        </el-table-column>
        <el-table-column label="挂号费" width="100">
          <template #default="{ row }">¥{{ Number(row.regFee).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="STATUS[row.visitStatus]?.type" size="small">
              {{ STATUS[row.visitStatus]?.text }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="regTime" label="挂号时间" width="170" />
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.visitStatus === 1" type="danger" plain @click="cancel(row)">
              退号
            </el-button>
            <el-button
              v-if="[3, 4, 6].includes(row.visitStatus)"
              type="primary"
              plain
              @click="goPrescriptions"
            >
              查看处方
            </el-button>
            <el-button
              v-if="[3, 4, 6].includes(row.visitStatus)"
              type="primary"
              plain
              @click="rebook(row)"
            >
              再次挂号
            </el-button>
            <span v-if="[2, 5].includes(row.visitStatus)" class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
    </template>
    </TablePage>
  </div>
</template>

<style scoped>
.muted {
  color: #909399;
}
</style>
