<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { patientApi } from '../../api/patient'
import { useUserStore } from '../../store/user'

const router = useRouter()
const store = useUserStore()
const summary = ref({ waitingCount: 0, pendingChargeCount: 0, pendingChargeAmount: 0, completedCount: 0 })
const recent = ref([])
const loading = ref(false)

const STATUS = {
  1: { text: '待接诊', type: 'warning' },
  2: { text: '接诊中', type: 'primary' },
  3: { text: '已开方', type: 'success' },
  4: { text: '已完成', type: 'info' },
  5: { text: '已退号', type: 'danger' }
}

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 11) {
    return '上午好'
  }
  if (hour < 14) {
    return '中午好'
  }
  if (hour < 18) {
    return '下午好'
  }
  return '晚上好'
})

onMounted(async () => {
  loading.value = true
  try {
    const [s, page] = await Promise.all([
      patientApi.summary(),
      patientApi.registrations({ page: 1, size: 5 })
    ])
    summary.value = s || summary.value
    recent.value = page?.records || []
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div v-loading="loading">
    <el-card shadow="never" class="welcome">
      <div class="welcome-text">
        <h2>{{ greeting }}，{{ store.displayName }}</h2>
        <p>可在线挂号、查看候诊与处方状态，并对未缴费处方直接在线支付。</p>
      </div>
      <div class="actions">
        <el-button type="primary" @click="router.push('/patient/booking')">去挂号</el-button>
        <el-button @click="router.push('/patient/appointments')">我的挂号</el-button>
        <el-button @click="router.push('/patient/prescriptions')">我的处方</el-button>
      </div>
    </el-card>

    <div class="cards">
      <el-card shadow="never" class="stat">
        <div class="label">待就诊</div>
        <div class="value">{{ summary.waitingCount }}</div>
        <div class="hint">待接诊 / 接诊中的挂号</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="label">待缴费</div>
        <div class="value money">{{ summary.pendingChargeCount }}</div>
        <div class="hint">合计 ¥{{ Number(summary.pendingChargeAmount || 0).toFixed(2) }}</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="label">已完成就诊</div>
        <div class="value">{{ summary.completedCount }}</div>
        <div class="hint">含已发药的挂号</div>
      </el-card>
    </div>

    <el-card shadow="never" style="margin-top: 12px">
      <template #header>
        <div class="card-head">
          <span>最近挂号</span>
          <el-button link type="primary" @click="router.push('/patient/appointments')">查看全部</el-button>
        </div>
      </template>

      <el-empty v-if="!recent.length" description="还没有挂号记录，去挂一个号吧" :image-size="70">
        <el-button type="primary" @click="router.push('/patient/booking')">在线挂号</el-button>
      </el-empty>

      <el-table v-else :data="recent" border size="small">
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
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.welcome {
  margin-bottom: 12px;
}

.welcome-text h2 {
  margin: 0 0 8px;
  font-size: 20px;
}

.welcome-text p {
  margin: 0;
  color: #909399;
  font-size: 13px;
}

.actions {
  margin-top: 16px;
  display: flex;
  gap: 10px;
}

.cards {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.stat .label {
  font-size: 13px;
  color: #909399;
}

.stat .value {
  font-size: 26px;
  font-weight: 600;
  margin: 6px 0;
}

.stat .hint {
  font-size: 12px;
  color: #c0c4cc;
}

.money {
  color: #f56c6c;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
</style>
