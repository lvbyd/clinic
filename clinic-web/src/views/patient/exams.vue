<script setup>
import { computed, onMounted, ref } from 'vue'
import { examApi } from '../../api/exam'
import examinationPhoto from '../../assets/images/generated/examination.jpg'
const rows = ref([]), loading = ref(true)
const status = { 1: '待缴费', 2: '待检查', 3: '检查中', 4: '已出报告', 5: '已取消', 6: '已退费' }
const abnormal = { 0: '正常', 1: '偏高', 2: '偏低', 3: '异常' }
const waitingCount = computed(() => rows.value.filter(row => [1, 2, 3].includes(row.order.status)).length)
const reportCount = computed(() => rows.value.filter(row => row.order.status === 4).length)
onMounted(async () => { try { rows.value = await examApi.mine() } finally { loading.value = false } })
</script>
<template><div class="patient-exams" v-loading="loading">
  <section class="exam-banner">
    <img :src="examinationPhoto" alt="检验师操作血液分析仪" width="1600" height="1066" loading="lazy" decoding="async" />
    <div class="exam-banner-copy">
      <h1>检查报告</h1>
      <p>待检查 {{ waitingCount }} 项 · 已出报告 {{ reportCount }} 项</p>
    </div>
  </section>
  <el-empty v-if="!rows.length" description="暂无检查单" />
  <el-card v-for="row in rows" :key="row.order.id" shadow="never" style="margin-bottom:12px">
    <template #header><strong>{{ row.order.orderNo }} · {{ status[row.order.status] }}</strong></template>
    <el-table :data="row.items">
      <el-table-column prop="itemName" label="项目"/><el-table-column prop="resultValue" label="结果"/>
      <el-table-column prop="referenceRange" label="参考范围"/><el-table-column label="异常"><template #default="{row:item}">{{ abnormal[item.abnormalFlag] }}</template></el-table-column>
      <el-table-column prop="conclusion" label="结论"/>
    </el-table>
  </el-card>
</div></template>
<style scoped>
.exam-banner { position:relative; height:260px; margin-bottom:16px; overflow:hidden; border-radius:var(--radius-card); background:var(--bg-surface); border:1px solid var(--line); }
.exam-banner > img { position:absolute; inset:0; width:100%; height:100%; object-fit:cover; object-position:center 18%; }
.exam-banner-copy { position:absolute; inset:auto auto 0 0; padding:24px 28px; color:#fff; background:linear-gradient(90deg,rgba(8,42,38,.88),rgba(8,42,38,.5),transparent); width:62%; }
.exam-banner-copy h1 { margin:0; font-size:30px; }
.exam-banner-copy p { margin:6px 0 0; font-size:14px; }
@media(max-width:680px){.exam-banner{height:180px}.exam-banner-copy{width:78%;padding:16px}.exam-banner-copy h1{font-size:23px}}
</style>
