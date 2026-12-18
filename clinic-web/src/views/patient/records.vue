<script setup>
  import { onMounted, ref } from 'vue'
import request from '../../utils/request'
import { patientApi } from '../../api/patient'
import AppEmptyState from '../../components/AppEmptyState.vue'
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
<template>
  <div class="records-page">
    <AppEmptyState v-if="!rows.length" title="暂无已完成病历" description="医生完成接诊并签署病历后，会按时间显示在这里。" />
    <div v-else class="record-timeline">
      <article v-for="r in rows" :key="r.id">
        <span class="timeline-dot" aria-hidden="true" />
        <div class="record-card">
          <time>{{ r.signedTime || r.createTime }}</time>
          <h2>{{ r.diagnosis || '门诊病历' }}</h2>
          <p><b>主诉：</b>{{ r.chiefComplaint || '未记录' }}</p>
          <p><b>诊断：</b>{{ r.diagnosis || '未记录' }}</p>
          <p><b>医嘱：</b>{{ r.advice || '未记录' }}</p>
        </div>
      </article>
    </div>
  </div>
</template>

<style scoped>
.records-page{max-width:980px;margin:0 auto;padding:12px 0 56px}
.record-timeline{position:relative;display:grid;gap:14px}
.record-timeline::before{content:"";position:absolute;top:9px;bottom:9px;left:7px;width:2px;background:#c8dcff}
.record-timeline article{position:relative;display:grid;grid-template-columns:16px minmax(0,1fr);gap:14px}
.timeline-dot{position:relative;z-index:1;width:16px;height:16px;margin-top:22px;background:var(--accent);border:4px solid #e8f1ff;border-radius:50%}
.record-card{padding:18px 20px;background:#fff;border:1px solid var(--line);border-radius:12px;box-shadow:var(--shadow-card)}
.record-card time{color:var(--ink-muted);font-size:13px}.record-card h2{margin:7px 0 10px;color:#0b3d91;font-size:18px}
.record-card p{margin:7px 0;color:var(--ink-secondary);line-height:1.65}
</style>
