<script setup>
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import AppEmptyState from '../AppEmptyState.vue'
import MedicalRecordDetail from './MedicalRecordDetail.vue'
import { recordApi } from '../../api/record'

const props = defineProps({
  mode: { type: String, default: 'patient' }
})

const route = useRoute()
const loading = ref(true)
const error = ref('')
const record = ref(null)

async function load() {
  loading.value = true
  error.value = ''
  record.value = null
  try {
    record.value = await recordApi.detail(Number(route.params.recordId))
  } catch (requestError) {
    error.value = requestError?.message || '无法读取本次病历，请稍后重试'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="record-detail-page" :class="`mode-${props.mode}`">
    <div v-if="loading" class="detail-skeleton" aria-label="正在读取病历">
      <el-skeleton :rows="8" animated />
    </div>
    <MedicalRecordDetail v-else-if="record" :record="record" :mode="mode" />
    <AppEmptyState
      v-else
      title="无法查看这份病历"
      :description="error || '病历不存在，或当前账号没有查看权限。'"
    >
      <el-button type="primary" @click="load">重新加载</el-button>
    </AppEmptyState>
  </div>
</template>

<style scoped>
.record-detail-page {
  width: min(1000px, 100%);
  min-height: 360px;
  margin: 0 auto;
}

.detail-skeleton {
  padding: 24px;
  background: #fff;
  border: 1px solid #dce5f0;
  border-radius: 15px;
}
</style>
