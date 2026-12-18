<script setup>
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { experienceApi } from '../../api/experience'
import AppEmptyState from '../../components/AppEmptyState.vue'

const route = useRoute()
const invoice = ref(null)
const loadFailed = ref(false)
const load = async () => {
  loadFailed.value = false
  try {
    invoice.value = await experienceApi.invoice(route.params.chargeId)
  } catch {
    invoice.value = null
    loadFailed.value = true
  }
}
function printPage() { window.print() }
onMounted(load)
</script>

<template>
  <section class="invoice-page">
    <div class="page-actions no-print">
      <el-button type="primary" @click="printPage">打印 / 保存 PDF</el-button>
    </div>
    <article v-if="invoice" class="paper">
      <header><div class="hospital-mark">＋</div><div><h1>社区卫生服务中心</h1><h2>医疗门诊电子票据</h2></div><div class="invoice-no"><small>票据号码</small><b>{{ invoice.invoiceNo }}</b></div></header>
      <dl class="meta">
        <div><dt>交款人</dt><dd>{{ invoice.patientName }}</dd></div>
        <div><dt>开票时间</dt><dd>{{ String(invoice.invoiceTime).replace('T', ' ').slice(0, 19) }}</dd></div>
        <div><dt>支付方式</dt><dd>{{ invoice.payMethod }}</dd></div>
      </dl>
      <table>
        <thead><tr><th>项目名称</th><th>数量</th><th>单价</th><th>金额（元）</th></tr></thead>
        <tbody><tr v-for="(item,index) in invoice.details" :key="index"><td>{{ item.name }} {{ item.spec ? `（${item.spec}）` : '' }}</td><td>{{ item.quantity || 1 }}</td><td>{{ Number(item.unitPrice || item.amount).toFixed(2) }}</td><td>{{ Number(item.amount).toFixed(2) }}</td></tr></tbody>
      </table>
      <div class="total"><span>合计（大写）：{{ invoice.amountInChinese }}</span><b>¥ {{ Number(invoice.amount).toFixed(2) }}</b></div>
      <footer><div class="qr-placeholder"><span>电子票据<br>验真码</span></div><p>本票据由系统生成，可通过票据号码核验。电子票据与纸质票据具有同等效力。</p></footer>
    </article>
    <AppEmptyState v-else :title="loadFailed ? '电子票据暂时无法加载' : '正在加载电子票据'" description="请稍后重试，或返回缴费记录查看其他收费单。">
      <el-button type="primary" @click="load">重新加载</el-button>
    </AppEmptyState>
  </section>
</template>

<style scoped>
.invoice-page { max-width: 900px; margin: 0 auto; padding: 28px 0 60px; }
.page-actions { display: flex; justify-content: flex-end; gap: 10px; margin-bottom: 18px; }
.paper { min-height: 860px; padding: 46px 52px; background: #fff; border: 1px solid #d6e2f0; box-shadow: 0 12px 34px rgba(11,61,145,.08); }
.paper>header { display: flex; align-items: center; gap: 14px; padding-bottom: 24px; border-bottom: 3px double #264b46; }
.hospital-mark { display: grid; width: 48px; height: 48px; place-items: center; color: #fff; background: #116d64; border-radius: 10px; font-size: 28px; }
h1,h2 { margin: 0; }
h1 { font-size: 22px; } h2 { margin-top: 5px; font-size: 15px; font-weight: 500; letter-spacing: .12em; }
.invoice-no { margin-left: auto; text-align: right; } .invoice-no small,.invoice-no b { display: block; } .invoice-no small { color: #667; }
.meta { display: grid; grid-template-columns: repeat(3,1fr); gap: 18px; margin: 24px 0; } .meta div { display: flex; flex-direction: column; } .meta dt { color: #667; font-size: 12px; } .meta dd { margin: 5px 0 0; }
table { width: 100%; border-collapse: collapse; } th,td { padding: 12px 10px; text-align: left; border: 1px solid #c9d8eb; } th { background: #eef5f3; } td:not(:first-child),th:not(:first-child) { text-align: right; }
.total { display: flex; justify-content: space-between; padding: 20px 8px; border-bottom: 1px solid #c9d8eb; } .total b { color: #a13d2d; font-size: 21px; }
footer { display: flex; align-items: center; gap: 18px; margin-top: 38px; color: #667; font-size: 12px; line-height: 1.7; }
.qr-placeholder { display: grid; width: 80px; height: 80px; place-items: center; flex: 0 0 auto; text-align: center; border: 2px dashed #7e918e; }
@media(max-width:640px) { .paper { padding: 24px 16px; } .meta { grid-template-columns: 1fr; } .paper>header { align-items: flex-start; } .invoice-no { display:none; } }
@page { size: A4; margin: 12mm; }
@media print { .no-print { display:none; } .invoice-page { max-width:none; padding:0; } .paper { min-height:auto; border:0; box-shadow:none; } }
</style>
