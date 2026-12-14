<script setup>
import { computed, onMounted, ref } from 'vue'
import { useUserStore } from '../../store/user'
import { registrationApi } from '../../api/registration'
import { pharmacyApi } from '../../api/pharmacy'
import { chargeApi } from '../../api/charge'

const store = useUserStore()
const summary = ref({ total: 0, waiting: 0, cancelled: 0 })
const dispenseCount = ref(0)
const todayRevenue = ref(0)

onMounted(async () => {
  if (store.hasPerm('reg:view')) {
    summary.value = (await registrationApi.summary().catch(() => null)) || summary.value
  }
  if (store.hasPerm('pharmacy:view')) {
    const data = await pharmacyApi.dispensePage({ page: 1, size: 1 }).catch(() => null)
    dispenseCount.value = Number(data?.total || 0)
  }
  if (store.hasPerm('charge:view')) {
    const data = await chargeApi.today().catch(() => null)
    todayRevenue.value = Number(data?.amount || 0)
  }
})

const cards = computed(() => [
  {
    label: '今日挂号',
    value: store.hasPerm('reg:view') ? summary.value.total : '—',
    hint: 'M3 已接入'
  },
  {
    label: '待接诊',
    value: store.hasPerm('reg:view') ? summary.value.waiting : '—',
    hint: 'M4 已接入'
  },
  {
    label: '待发药',
    value: store.hasPerm('pharmacy:view') ? dispenseCount.value : '—',
    hint: 'M5 已接入'
  },
  {
    label: '今日收入',
    value: store.hasPerm('charge:view') ? `¥${todayRevenue.value.toFixed(2)}` : '—',
    hint: 'M6 已接入'
  }
])
</script>

<template>
  <div>
    <el-alert
      title="M6 收费与报表已上线"
      type="success"
      :closable="false"
      description="收费台按「挂号费 + 处方金额」合并收费，收费后处方转为已缴费并解锁发药；支持未发药处方退费；报表提供门诊量、收入、科室、药品消耗与时段热度统计。"
      style="margin-bottom: 16px"
    />

    <div class="cards">
      <el-card v-for="card in cards" :key="card.label" shadow="never" class="card">
        <div class="label">{{ card.label }}</div>
        <div class="value">{{ card.value }}</div>
        <div class="hint">{{ card.hint }}</div>
      </el-card>
    </div>

    <el-card shadow="never" style="margin-top: 16px">
      <template #header>当前登录信息</template>
      <el-descriptions :column="3" border>
        <el-descriptions-item label="账号">{{ store.user?.username }}</el-descriptions-item>
        <el-descriptions-item label="姓名">{{ store.displayName }}</el-descriptions-item>
        <el-descriptions-item label="角色">{{ store.roleName }}</el-descriptions-item>
        <el-descriptions-item label="可访问菜单" :span="3">
          {{ store.menus.map((m) => m.title).join(' / ') }}
        </el-descriptions-item>
      </el-descriptions>
    </el-card>
  </div>
</template>

<style scoped>
.cards {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.card .label {
  font-size: 13px;
  color: #909399;
}

.card .value {
  font-size: 26px;
  font-weight: 600;
  margin: 6px 0;
}

.card .hint {
  font-size: 12px;
  color: #c0c4cc;
}
</style>
