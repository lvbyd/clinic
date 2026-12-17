<script setup>
  import { onMounted, ref } from 'vue'
import request from '../../utils/request'
import { patientApi } from '../../api/patient'
const rows = ref([])
onMounted(async () => {
  try {
    const profile = await patientApi.profile()
    rows.value = await request.get(`/record/patient/${profile.id}`)
  } catch {
    rows.value = []
  }
})
</script>
<template><div><el-empty v-if="!rows.length" description="暂无已完成病历"/><el-card v-for="r in rows" :key="r.id" shadow="never" style="margin-bottom:12px">
  <template #header>{{ r.signedTime || r.createTime }}</template><p><b>诊断：</b>{{ r.diagnosis }}</p><p><b>医嘱：</b>{{ r.advice }}</p><p><b>主诉：</b>{{ r.chiefComplaint }}</p>
</el-card></div></template>
