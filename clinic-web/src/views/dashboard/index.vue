<script setup>
import { computed, onMounted, ref } from 'vue'
import { useUserStore } from '../../store/user'
import { registrationApi } from '../../api/registration'

const store = useUserStore()
const summary = ref({ total: 0, waiting: 0, cancelled: 0 })

onMounted(async () => {
  if (store.hasPerm('reg:view')) {
    summary.value = (await registrationApi.summary().catch(() => null)) || summary.value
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
    hint: 'M4 接入接诊队列'
  },
  { label: '待发药', value: '—', hint: 'M5 接入' },
  { label: '近效期药品', value: '—', hint: 'M5 接入' }
])
</script>

<template>
  <div>
    <el-alert
      title="M3 排班号源与挂号已上线"
      type="success"
      :closable="false"
      description="排班管理可单条新增或批量生成号源，挂号台支持患者检索、快速建档、选科室医生时段挂号与退号回补，号源扣减走乐观锁。"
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
