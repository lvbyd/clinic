<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import PatientPageIntro from '../../components/PatientPageIntro.vue'
import { patientApi } from '../../api/patient'
import { experienceApi } from '../../api/experience'

const router = useRouter()
const tableRef = ref()
const queueOpen = ref(false)
const queueRegistration = ref(null)
const queueInfo = ref(null)
const evaluationOpen = ref(false)
const evaluation = reactive({ registrationId: null, score: 5, tags: [], content: '' })
const followUps = ref([])
let queueTimer

const STATUS = {
  1: { text: '待接诊', type: 'warning' },
  2: { text: '接诊中', type: 'primary' },
  3: { text: '接诊中', type: 'primary' },
  4: { text: '已完成', type: 'info' },
  5: { text: '已退号', type: 'danger' },
  6: { text: '已退费', type: 'danger' }
  ,8: { text: '接诊中', type: 'primary' }
}

function fetchData(params) {
  return patientApi.registrations({
    page: params.page,
    size: params.size,
    visitStatus: params.visitStatus
  })
}

async function cancel(row) {
  const result = await ElMessageBox.prompt('请填写退号原因', `退号：${row.regNo}`, {
    inputValue: '行程有变，暂不就诊',
    confirmButtonText: '确认退号',
    cancelButtonText: '取消'
  }).catch(() => null)
  if (!result) {
    return
  }
  await patientApi.cancel(row.regId, result.value)
  ElMessage.success('退号成功，号源已释放')
  tableRef.value.load()
}

function goPrescriptions() {
  router.push('/patient/prescriptions')
}

function rebook(row) {
  router.push({
    path: '/patient/booking',
    query: {
      deptName: row.deptName || undefined,
      doctorName: row.doctorName || undefined
    }
  })
}

async function openQueue(row) {
  queueRegistration.value = row
  queueInfo.value = await experienceApi.queue(row.regId)
  queueOpen.value = true
  window.clearInterval(queueTimer)
  queueTimer = window.setInterval(async () => {
    if (!queueOpen.value) return
    try {
      queueInfo.value = await experienceApi.queue(row.regId)
    } catch {
      // 30 秒静默重试，不打断候诊页面
    }
  }, 30000)
}

async function checkin() {
  try {
    queueInfo.value = await experienceApi.checkin(queueRegistration.value.regId)
    ElMessage.success('到院签到成功，请留意叫号')
  } catch (error) {
    if (String(error?.message || '').includes('缴纳挂号费')) {
      const goPay = await ElMessageBox.confirm(
        '需要先缴清挂号费才能签到，是否前往待缴费页面？',
        '挂号费尚未缴纳',
        { confirmButtonText: '去缴费', cancelButtonText: '稍后处理', type: 'warning' }
      ).then(() => true).catch(() => false)
      if (goPay) {
        queueOpen.value = false
        router.push('/patient/prescriptions')
      }
    }
  }
}

function openEvaluation(row) {
  Object.assign(evaluation, { registrationId: row.regId, score: 5, tags: [], content: '' })
  evaluationOpen.value = true
}

async function submitEvaluation() {
  await experienceApi.evaluate(evaluation)
  evaluationOpen.value = false
  ElMessage.success('感谢您的评价，提交后将不再修改')
  tableRef.value.load()
}

async function loadFollowUps() {
  try {
    const result = await patientApi.registrations({ page: 1, size: 50 })
    followUps.value = (result.records || []).filter(row => row.source === 7 && row.visitStatus === 1)
  } catch {
    followUps.value = []
  }
}

onMounted(loadFollowUps)
onBeforeUnmount(() => window.clearInterval(queueTimer))
</script>

<template>
  <div class="patient-appointments">
    <PatientPageIntro
      title="我的挂号"
      description="查看候诊状态、就诊时间与历史记录。待接诊的挂号可以在这里申请退号。"
    >
      <el-button @click="router.push('/patient/prescriptions')">查看缴费取药</el-button>
    </PatientPageIntro>

    <section v-if="followUps.length" class="follow-up-notices" aria-label="医生复诊安排">
      <div class="follow-up-heading">
        <strong>医生复诊安排</strong>
        <span>{{ followUps.length }} 条待就诊</span>
      </div>
      <article v-for="row in followUps" :key="row.regId">
        <div>
          <el-tag type="success" effect="light">医生复诊安排</el-tag>
          <strong>{{ row.workDate }} {{ row.timeSlot }}</strong>
        </div>
        <p>{{ row.deptName }} · {{ row.doctorName }} · 挂号 {{ row.regNo }}</p>
        <p v-if="row.followUpReason" class="follow-up-reason"><b>复诊原因：</b>{{ row.followUpReason }}</p>
      </article>
    </section>

    <TablePage
      ref="tableRef"
      title="挂号记录"
      :fetch="fetchData"
      :show-keyword="false"
      :show-status="false"
      empty-title="还没有挂号记录"
      empty-description="选择方便的时段完成预约后，挂号记录会显示在这里。"
    >
    <template #toolbar>
      <el-button type="primary" @click="router.push('/patient/booking')">在线挂号</el-button>
    </template>

    <template #search="{ query }">
      <el-form-item>
        <el-select v-model="query.visitStatus" placeholder="全部状态" clearable style="width: 140px">
          <el-option label="待接诊" :value="1" />
          <el-option label="接诊中" :value="2" />
          <el-option label="已完成" :value="4" />
          <el-option label="已退号" :value="5" />
          <el-option label="已退费" :value="6" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="regNo" label="挂号单号" width="180" />
        <el-table-column label="来源" width="155">
          <template #default="{ row }">
            <el-tag v-if="row.source === 7" type="success" effect="light">医生复诊安排</el-tag>
            <span v-else>{{ row.source === 2 ? '线上挂号' : '现场挂号' }}</span>
            <small v-if="row.followUpReason" class="follow-reason">原因：{{ row.followUpReason }}</small>
          </template>
        </el-table-column>
        <el-table-column prop="deptName" label="科室" width="100" />
        <el-table-column prop="doctorName" label="医生" width="100" />
        <el-table-column label="就诊时间" width="190">
          <template #default="{ row }">{{ row.workDate }} {{ row.timeSlot }}</template>
        </el-table-column>
        <el-table-column label="挂号费" width="100">
          <template #default="{ row }">¥{{ Number(row.regFee).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="STATUS[row.visitStatus]?.type" size="small">
              {{ STATUS[row.visitStatus]?.text }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="regTime" label="挂号时间" width="170" />
        <el-table-column label="操作" width="285" fixed="right">
          <template #default="{ row }">
            <el-button v-if="[1, 2].includes(row.visitStatus)" type="primary" @click="openQueue(row)">
              候诊
            </el-button>
            <el-button v-if="row.visitStatus === 1" type="danger" plain @click="cancel(row)">
              退号
            </el-button>
            <el-button
              v-if="[2, 4, 6].includes(row.visitStatus)"
              type="primary"
              plain
              @click="goPrescriptions"
            >
              查看处方
            </el-button>
            <el-button
              v-if="[4, 6].includes(row.visitStatus)"
              type="primary"
              plain
              @click="rebook(row)"
            >
              再次挂号
            </el-button>
            <el-button v-if="row.visitStatus === 4" type="primary" plain @click="openEvaluation(row)">
              评价
            </el-button>
            <span v-if="[2, 5].includes(row.visitStatus)" class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
    </template>
    </TablePage>

    <el-dialog v-model="queueOpen" title="我的候诊" width="min(620px, 94vw)">
      <div v-if="queueInfo" class="queue-card" :class="{ near: queueInfo.near }">
        <small>当前叫号</small><strong>{{ queueInfo.currentNo || '—' }}</strong>
        <h2 v-if="queueInfo.checkedIn">{{ queueInfo.queueNo }} 号</h2>
        <p>{{ queueInfo.message }}</p>
        <template v-if="queueInfo.checkedIn">
          <div class="queue-stats"><span><b>{{ queueInfo.ahead }}</b> 前面还有</span><span><b>约 {{ queueInfo.estimatedMinutes }}</b> 分钟（预计）</span></div>
          <el-progress :percentage="queueInfo.ahead === 0 ? 100 : Math.max(8, 100 - queueInfo.ahead * 20)" :stroke-width="10" />
        </template>
        <el-button v-if="!queueInfo.checkedIn" type="primary" size="large" @click="checkin">到院签到</el-button>
        <el-button v-else-if="queueInfo.callStatus === 2" type="primary" @click="checkin">重新签到</el-button>
      </div>
      <p class="poll-tip">候诊信息每 30 秒自动更新；网络异常时会静默重试。</p>
    </el-dialog>

    <el-dialog v-model="evaluationOpen" title="评价本次就诊" width="min(560px,94vw)">
      <el-form label-position="top">
        <el-form-item label="总体满意度"><el-rate v-model="evaluation.score" /></el-form-item>
        <el-form-item label="您的感受">
          <el-checkbox-group v-model="evaluation.tags">
            <el-checkbox-button v-for="tag in ['态度好','讲解清楚','等待久','排队快','环境舒适']" :key="tag" :value="tag">{{ tag }}</el-checkbox-button>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item label="补充评价"><el-input v-model="evaluation.content" type="textarea" :rows="4" maxlength="500" show-word-limit /></el-form-item>
      </el-form>
      <template #footer><el-button @click="evaluationOpen=false">取消</el-button><el-button type="primary" @click="submitEvaluation">匿名提交</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.muted {
  color: #909399;
}
.follow-reason { display: block; margin-top: 4px; color: #8e4a25; line-height: 1.35; white-space: normal; }
.follow-up-notices { display: grid; gap: 10px; margin-bottom: 14px; padding: 15px; background: #eef8f5; border: 1px solid #b9ddd4; border-radius: 14px; }
.follow-up-heading, .follow-up-notices article > div { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.follow-up-heading span { color: #55736d; font-size: 13px; }
.follow-up-notices article { padding: 12px; background: #fff; border: 1px solid #d4e8e3; border-radius: 10px; }
.follow-up-notices article p { margin: 7px 0 0; color: #56706b; font-size: 13px; }
.follow-up-notices article b { color: #275b51; }
.queue-card { position:relative; padding:26px; text-align:center; background:#f2f9f7; border-radius:16px; overflow:hidden; }
.queue-card.near { background:#fff4df; }
.queue-card>small { display:block; color:#64807b; }
.queue-card>strong { display:block; color:var(--patient-teal); font-size:64px; line-height:1.1; }
.queue-card h2 { margin:5px 0; }
.queue-card p { color:#526b67; }
.queue-stats { display:flex; justify-content:center; gap:32px; margin:20px 0; }
.queue-stats span { display:flex; flex-direction:column; color:#64807b; }
.queue-stats b { color:#173d38; font-size:22px; }
.poll-tip { color:#82928f; text-align:center; font-size:12px; }
@media(max-width:640px){.queue-card>strong{font-size:52px}.queue-stats{gap:18px}}
</style>
