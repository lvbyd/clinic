<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { examApi } from '../../api/exam'
import examinationPhoto from '../../assets/images/generated/examination.jpg'
const rows = ref([]), loading = ref(true), active = ref('pending')
const payVisible = ref(false), paying = ref(false), current = ref(null), payType = ref(2)
const status = { 1: '待缴费', 2: '待检查', 3: '检查中', 4: '已出报告', 5: '已取消', 6: '已退费' }
const abnormal = { 0: '正常', 1: '偏高', 2: '偏低', 3: '异常' }
const pending = computed(() => rows.value.filter(row => row.order.status === 1))
const waiting = computed(() => rows.value.filter(row => [2, 3].includes(row.order.status)))
const reports = computed(() => rows.value.filter(row => row.order.status === 4))
const shown = computed(() => active.value === 'pending' ? pending.value : active.value === 'waiting' ? waiting.value : reports.value)
async function load() { loading.value = true; try { rows.value = await examApi.mine() } finally { loading.value = false } }
function openPay(row) { current.value = row; payType.value = 2; payVisible.value = true }
async function submitPay() {
  if (!current.value) return
  paying.value = true
  try { await examApi.paySelf(current.value.order.id, payType.value); ElMessage.success('检查费已缴纳，请到检验科检查'); payVisible.value = false; active.value = 'waiting'; await load() }
  finally { paying.value = false }
}
onMounted(load)
</script>
<template><div class="patient-exams" v-loading="loading">
  <section class="exam-banner"><img :src="examinationPhoto" alt="检验师操作血液分析仪" width="1600" height="1066" loading="lazy" decoding="async" /><div class="exam-banner-copy"><h1>检查报告</h1><p>待缴费 {{ pending.length }} 项 · 待检查 {{ waiting.length }} 项 · 已出报告 {{ reports.length }} 项</p></div></section>
  <el-tabs v-model="active"><el-tab-pane :label="`待缴费 ${pending.length}`" name="pending" /><el-tab-pane :label="`待检查 ${waiting.length}`" name="waiting" /><el-tab-pane :label="`已出报告 ${reports.length}`" name="reports" /></el-tabs>
  <el-empty v-if="!shown.length" description="当前分组暂无检查单" />
  <el-card v-for="row in shown" :key="row.order.id" shadow="never" class="exam-card">
    <div class="exam-head"><div><strong>{{ row.items.map(i => i.itemName).join('、') }}</strong><span>{{ row.order.orderNo }} · {{ row.order.orderedTime }}</span></div><div class="exam-side"><strong>¥{{ Number(row.order.totalAmount).toFixed(2) }}</strong><span class="status">{{ status[row.order.status] }}</span></div></div>
    <div v-if="row.fastingRequired" class="fasting">需空腹检查</div>
    <p v-if="row.order.status === 1">缴费后可到检验科/影像科检查。</p>
    <p v-if="[2,3].includes(row.order.status)">已缴费，请到检验科检查。</p>
    <div v-if="row.order.status === 1"><el-button type="primary" @click="openPay(row)">立即缴费</el-button></div>
    <el-table v-if="row.order.status === 4" :data="row.items"><el-table-column prop="itemName" label="项目"/><el-table-column prop="resultValue" label="结果"/><el-table-column prop="unit" label="单位"/><el-table-column prop="referenceRange" label="参考范围"/><el-table-column label="异常"><template #default="{row:item}">{{ abnormal[item.abnormalFlag] }}</template></el-table-column><el-table-column prop="conclusion" label="结论"/></el-table>
  </el-card>
  <el-dialog v-model="payVisible" title="缴纳检查费" width="420px"><p>检查项目：{{ current?.items.map(i => i.itemName).join('、') }}</p><p>应收金额：<strong>¥{{ Number(current?.order.totalAmount || 0).toFixed(2) }}</strong></p><el-radio-group v-model="payType"><el-radio :value="2">微信</el-radio><el-radio :value="3">支付宝</el-radio><el-radio :value="1">现金</el-radio><el-radio :value="4">医保</el-radio></el-radio-group><template #footer><el-button @click="payVisible=false">取消</el-button><el-button type="primary" :loading="paying" @click="submitPay">确认缴费</el-button></template></el-dialog>
</div></template>
<style scoped>
.exam-banner{position:relative;height:260px;margin-bottom:16px;overflow:hidden;border-radius:var(--radius-card);background:var(--bg-surface);border:1px solid var(--line)}.exam-banner>img{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;object-position:center 18%}.exam-banner-copy{position:absolute;inset:auto auto 0 0;padding:24px 28px;color:#fff;background:linear-gradient(90deg,rgba(8,42,38,.88),rgba(8,42,38,.5),transparent);width:68%}.exam-banner-copy h1{margin:0;font-size:30px}.exam-banner-copy p{margin:6px 0 0;font-size:14px}.exam-card{margin-bottom:12px}.exam-head{display:flex;justify-content:space-between;gap:16px}.exam-head>div:first-child{display:flex;flex-direction:column;gap:4px}.exam-head span{color:var(--ink-secondary);font-size:13px}.exam-side{display:flex;align-items:flex-end;flex-direction:column;gap:5px}.exam-side strong{font-size:18px;font-variant-numeric:tabular-nums}.status{padding:3px 8px;color:var(--accent);background:var(--accent-soft);border-radius:999px}.fasting{display:inline-flex;margin-top:10px;padding:4px 8px;color:#8e4a25;background:var(--warning-soft);border-radius:999px;font-size:13px}@media(max-width:680px){.exam-banner{height:180px}.exam-banner-copy{width:82%;padding:16px}.exam-banner-copy h1{font-size:23px}.exam-head{flex-direction:column}}
</style>
