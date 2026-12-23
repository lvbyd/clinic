<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { doctorExperienceApi } from '../../api/experience'

const active = ref('queue')
const queue = ref([])
const evaluations = ref({ distribution: [], list: [] })
const consultations = ref([])
const chatOpen = ref(false)
const current = ref(null)
const messages = ref([])
const replyText = ref('')
const prescribeText = ref('')
const loading = ref(true)

async function load() {
  loading.value = true
  try {
  ;[queue.value, evaluations.value, consultations.value] = await Promise.all([
    doctorExperienceApi.queue(), doctorExperienceApi.evaluations(), doctorExperienceApi.consultations()
  ])
  } finally {
    loading.value = false
  }
}

async function nextPatient() {
  await doctorExperienceApi.callNext()
  ElMessage.success('已叫号，患者端将在下一次轮询看到状态变化')
  await load()
}

async function openChat(row) {
  current.value = row
  messages.value = (await doctorExperienceApi.messages(row.id)).messages
  replyText.value = ''
  prescribeText.value = ''
  chatOpen.value = true
}

async function send() {
  if (!replyText.value.trim()) return
  await doctorExperienceApi.reply(current.value.id, replyText.value.trim())
  replyText.value = ''
  await openChat(current.value)
  await load()
}

async function prescribe() {
  if (!prescribeText.value.trim()) return ElMessage.warning('请填写续方药品')
  await doctorExperienceApi.prescribe(current.value.id, {
    medicine: prescribeText.value.trim(),
    medicineIds: [1]
  })
  ElMessage.success('已开具续方意见')
  await openChat(current.value)
  await load()
}

onMounted(load)
</script>

<template>
  <div class="care-page">
    <header><h1>随诊与评价</h1><span>排队叫号、匿名满意度和复诊沟通集中处理。</span></header>
    <el-skeleton v-if="loading" :rows="6" animated />
    <el-tabs v-else v-model="active">
      <el-tab-pane :label="`今日候诊 ${queue.length}`" name="queue">
        <div class="toolbar"><el-button type="primary" @click="nextPatient">叫下一位</el-button></div>
        <div class="queue-list"><article v-for="row in queue" :key="row.registrationId"><b>{{ row.queueNo ? `${row.queueNo} 号` : '未签到' }}</b><div><strong>{{ row.patientName }}</strong><p>{{ row.checkedIn ? `签到 ${row.checkinTime}` : '未到院 · 单独分组' }}</p></div><el-tag :type="row.callStatus === 1 ? 'warning' : 'info'">{{ row.callStatus === 1 ? '候诊中' : row.callStatus === 2 ? '已过号' : '等待' }}</el-tag></article><el-empty v-if="!queue.length" description="今日暂无候诊患者" /></div>
      </el-tab-pane>
      <el-tab-pane label="患者满意度" name="evaluations">
        <div class="score-card"><small>匿名平均分</small><b>{{ Number(evaluations.averageScore || 0).toFixed(1) }}</b><span>{{ evaluations.total || 0 }} 条真实评价 · 不显示患者身份</span></div>
        <div class="eval-list"><article v-for="row in evaluations.list" :key="row.id"><el-rate :model-value="row.score" disabled /><p>{{ row.content || '未填写文字评价' }}</p><small>{{ row.tags }} · {{ row.createTime }}</small></article><el-empty v-if="!evaluations.list?.length" description="完成就诊的患者可在 7 天内匿名评价" /></div>
      </el-tab-pane>
      <el-tab-pane :label="`在线复诊 ${consultations.filter(c => c.status === '待回复').length}`" name="consultation">
        <div class="consult-list"><button v-for="row in consultations" :key="row.id" @click="openChat(row)"><div><b>{{ row.patientName }} · {{ row.patientGender === 1 ? '男' : '女' }} {{ row.age }} 岁</b><p>{{ row.messages }} 条患者消息 · {{ row.status }}</p></div><span>查看对话 →</span></button><el-empty v-if="!consultations.length" description="暂无在线复诊" /></div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="chatOpen" :title="`复诊对话 · ${current?.patientName || ''}`" width="min(720px,95vw)">
      <div class="chat"><div v-for="m in messages" :key="m.id" :class="['bubble', m.senderType === '医生' ? 'mine' : '']"><span>{{ m.senderType }}</span><p>{{ m.content }}</p></div></div>
      <el-input v-model="replyText" type="textarea" :rows="3" placeholder="回复患者，注明不适用于急症" />
      <div class="reply-actions"><el-button type="primary" @click="send">发送回复</el-button><el-input v-model="prescribeText" placeholder="原处方续方药品名称" /><el-button @click="prescribe">开具续方</el-button></div>
    </el-dialog>
  </div>
</template>

<style scoped>
.care-page{padding:6px 0 50px}header p{margin:0;color:var(--accent);font-size:12px;font-weight:800;letter-spacing:.14em}h1{margin:5px 0;font-size:28px}header>span{color:var(--ink-secondary)}.toolbar{display:flex;justify-content:flex-end;margin-bottom:12px}.queue-list article,.eval-list article,.consult-list button{display:flex;align-items:center;gap:16px;padding:17px 20px;margin-bottom:9px;background:#fff;border:1px solid var(--line);border-radius:12px}.queue-list article>b{min-width:65px;color:var(--accent);font-size:20px}.queue-list article>div{flex:1}.queue-list p,.consult-list p{margin:4px 0 0;color:var(--ink-secondary)}.score-card{display:flex;align-items:center;flex-direction:column;padding:28px;margin-bottom:18px;background:linear-gradient(135deg,#e8f8f4,#fff);border-radius:16px}.score-card b{color:var(--accent);font-size:52px}.score-card span{color:var(--ink-secondary)}.eval-list article{display:block}.eval-list p{margin:8px 0}.eval-list small,.consult-list span{color:var(--ink-secondary)}.consult-list button{width:100%;justify-content:space-between;color:inherit;text-align:left;cursor:pointer}.chat{max-height:400px;overflow:auto;padding:10px;background:#f2f6f5;border-radius:10px}.bubble{max-width:75%;margin:8px;padding:10px;background:#fff;border-radius:10px}.bubble.mine{margin-left:auto;color:#fff;background:var(--accent)}.bubble span{font-size:10px;opacity:.7}.bubble p{margin:4px 0 0;white-space:pre-wrap}.reply-actions{display:flex;gap:8px;margin-top:12px}
</style>
