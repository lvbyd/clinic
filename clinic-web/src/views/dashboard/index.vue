<script setup>
import { computed } from 'vue'
import { useUserStore } from '../../store/user'

const store = useUserStore()

const cards = computed(() => [
  { label: '今日挂号', value: '—', hint: 'M3 接入' },
  { label: '待接诊', value: '—', hint: 'M4 接入' },
  { label: '待发药', value: '—', hint: 'M5 接入' },
  { label: '近效期药品', value: '—', hint: 'M5 接入' }
])
</script>

<template>
  <div>
    <el-alert
      title="M1 工程骨架已就绪"
      type="success"
      :closable="false"
      description="登录、鉴权、统一响应、全局异常、动态菜单、路由守卫均已打通。业务模块将在后续里程碑接入。"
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
