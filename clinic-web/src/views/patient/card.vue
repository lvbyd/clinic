<script setup>
import { onMounted, ref, watch } from 'vue'
import QRCode from 'qrcode'
import { experienceApi } from '../../api/experience'
import { usePatientStore } from '../../store/patient'
import AppEmptyState from '../../components/AppEmptyState.vue'

const patientStore = usePatientStore()
const card = ref(null)
const qrImage = ref('')
const loading = ref(false)
const loadError = ref('')

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    card.value = await experienceApi.card()
    qrImage.value = await QRCode.toDataURL(card.value.qrContent, {
      width: 360, margin: 1, color: { dark: '#0b3d91', light: '#ffffff' },
      errorCorrectionLevel: 'M'
    })
  } catch {
    card.value = null
    qrImage.value = ''
    loadError.value = '电子就诊卡暂时无法加载，请稍后重试'
  } finally {
    loading.value = false
  }
}

function printPage() { window.print() }

watch(() => patientStore.selectedPatientId, load)
onMounted(load)
</script>

<template>
  <section class="patient-feature card-page" v-loading="loading">
    <header><h1>电子就诊卡</h1><p>到院时出示二维码即可核对身份。二维码仅含卡号与校验位，不含身份证号或联系方式。</p></header>
    <div v-if="card" class="card-layout">
      <article class="health-card">
        <div class="card-head"><span class="emblem">＋</span><div><strong>社区卫生服务中心</strong><small>电子就诊卡</small></div><span>COMMUNITY CARE</span></div>
        <div class="card-person"><div><small>姓名</small><h2>{{ card.name }}</h2><p>{{ card.gender === 1 ? '男' : '女' }} · {{ card.age }} 岁</p></div><div><small>卡号</small><b>{{ card.cardNo }}</b></div></div>
        <div class="wave" />
      </article>
      <article class="qr-panel">
        <img :src="qrImage" alt="电子就诊卡二维码" />
        <h2>{{ card.name }} 的就诊卡</h2>
        <p>绑卡时间：{{ String(card.bindTime).replace('T', ' ').slice(0, 16) }}</p>
        <button type="button" @click="printPage">打印卡片</button>
      </article>
    </div>
    <AppEmptyState v-if="!loading && !card" title="暂未获取到就诊卡" :description="loadError || '请稍后重试或前往个人中心查看档案。'">
      <el-button type="primary" @click="load">重新加载</el-button>
    </AppEmptyState>
  </section>
</template>

<style scoped>
.card-page { max-width: 1080px; margin: 0 auto; padding: 34px 0 64px; }
.card-page>header { margin-bottom: 24px; }
.eyebrow { margin: 0; color: var(--patient-teal); font-size: 12px; font-weight: 800; letter-spacing: .16em; }
h1 { margin: 4px 0 8px; font: 700 36px/1.15 var(--patient-title-font); }
.card-page>header p:last-child { margin: 0; color: var(--patient-muted); }
.card-layout { display: grid; grid-template-columns: 1.2fr .8fr; gap: 22px; align-items: stretch; }
.health-card { position: relative; min-height: 330px; padding: 28px; overflow: hidden; color: #fff; background: linear-gradient(135deg,#0b5cad,#0b3d91 70%); border-radius: 22px; box-shadow: 0 20px 40px rgba(11,61,145,.16); }
.card-head,.card-person { position: relative; z-index: 1; display: flex; justify-content: space-between; }
.card-head { align-items: center; }
.card-head div { display: flex; flex: 1; flex-direction: column; margin-left: 11px; }
.card-head small,.card-head>span,.card-person small { opacity: .68; font-size: 11px; letter-spacing: .08em; }
.emblem { display: grid; width: 38px; height: 38px; place-items: center; background: rgba(255,255,255,.17); border-radius: 10px; font-size: 24px; }
.card-person { align-items: flex-end; margin-top: 86px; }
.card-person h2 { margin: 5px 0; font-size: 30px; }
.card-person p { margin: 0; opacity: .8; }
.card-person>div:last-child { text-align: right; }
.card-person b { display: block; margin-top: 8px; font-size: 20px; letter-spacing: .08em; }
.wave { position: absolute; right: -90px; bottom: -160px; width: 430px; height: 330px; border: 62px solid rgba(255,255,255,.07); border-radius: 50%; }
.qr-panel { display: flex; align-items: center; flex-direction: column; justify-content: center; padding: 24px; text-align: center; background: var(--patient-paper); border: 1px solid var(--patient-line); border-radius: 22px; }
.qr-panel img { width: 190px; height: 190px; padding: 8px; background: #fff; border-radius: 10px; }
.qr-panel h2 { margin: 16px 0 4px; font-size: 18px; }
.qr-panel p { margin: 0 0 16px; color: var(--patient-muted); font-size: 13px; }
.qr-panel button { min-height: 42px; padding: 0 22px; color: #fff; cursor: pointer; background: var(--patient-teal); border: 0; border-radius: 9px; }
@media (max-width: 760px) { .card-layout { grid-template-columns: 1fr; } .health-card { min-height: 270px; } .card-person { margin-top: 52px; } }
@media print { .card-page>header,.qr-panel button { display:none; } .card-layout { grid-template-columns: 1fr; } }
</style>
