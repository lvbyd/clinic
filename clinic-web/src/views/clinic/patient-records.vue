<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import MedicalRecordBrowser from '../../components/records/MedicalRecordBrowser.vue'

const route = useRoute()
const patientId = computed(() => Number(route.params.patientId))
</script>

<template>
  <MedicalRecordBrowser
    mode="doctor"
    :patient-id="patientId"
    title="患者历次病历"
    description="仅展示当前接诊关系或本科室接诊患者的已完成病历。可按年份和诊断快速查找。"
  />
</template>
