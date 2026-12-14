<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import TablePage from '../../components/TablePage.vue'
import { clinicApi } from '../../api/clinic'
import { departmentApi } from '../../api/basic'
import { useUserStore } from '../../store/user'

const router = useRouter()
const store = useUserStore()
const depts = ref([])

const STATUS = {
  1: { text: '待接诊', type: 'warning' },
  2: { text: '接诊中', type: 'primary' },
  3: { text: '已开方', type: 'success' }
}

function fetchData(params) {
  return clinicApi.queue(params)
}

onMounted(async () => {
  if (store.hasPerm('basic:view')) {
    depts.value = (await departmentApi.options().catch(() => [])) || []
  }
})

function openVisit(row) {
  router.push(`/clinic/visit/${row.regId}`)
}
</script>

<template>
  <TablePage
    ref="tableRef"
    title="候诊队列"
    :fetch="fetchData"
    :show-keyword="false"
    :show-status="false"
    keyword-placeholder="患者姓名 / 挂号号"
  >
    <template #search="{ query }">
      <el-form-item>
        <el-date-picker
          v-model="query.date"
          type="date"
          placeholder="就诊日期"
          value-format="YYYY-MM-DD"
          clearable
          style="width: 150px"
        />
      </el-form-item>
      <el-form-item>
        <el-select v-model="query.visitStatus" placeholder="全部状态" clearable style="width: 130px">
          <el-option label="待接诊" :value="1" />
          <el-option label="接诊中" :value="2" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="depts.length">
        <el-select v-model="query.deptId" placeholder="全部科室" clearable style="width: 130px">
          <el-option v-for="d in depts" :key="d.id" :label="d.name" :value="d.id" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="regNo" label="挂号单号" width="180" />
        <el-table-column label="患者" min-width="150">
          <template #default="{ row }">
            <div class="patient">
              <strong>{{ row.patientName }}</strong>
              <span class="muted">{{ row.patientGender === 1 ? '男' : '女' }}</span>
            </div>
            <div v-if="row.allergyHistory" class="allergy">过敏：{{ row.allergyHistory }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="deptName" label="科室" width="100" />
        <el-table-column prop="doctorName" label="医生" width="100" />
        <el-table-column label="时段" width="140">
          <template #default="{ row }">{{ row.workDate }} {{ row.timeSlot }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="STATUS[row.visitStatus]?.type" size="small">
              {{ STATUS[row.visitStatus]?.text }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="regTime" label="挂号时间" width="170" />
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.visitStatus === 1"
              v-permission="'clinic:prescribe'"
              type="primary"
              link
              @click="openVisit(row)"
            >
              接诊
            </el-button>
            <el-button
              v-else-if="row.visitStatus === 2"
              v-permission="'clinic:prescribe'"
              type="warning"
              link
              @click="openVisit(row)"
            >
              继续接诊
            </el-button>
            <span v-else class="muted">已处理</span>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </TablePage>
</template>

<style scoped>
.patient {
  display: flex;
  gap: 8px;
  align-items: baseline;
}

.muted {
  color: #909399;
  font-size: 12px;
}

.allergy {
  margin-top: 2px;
  font-size: 12px;
  color: #f56c6c;
}
</style>
