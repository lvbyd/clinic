<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { examApi } from '../../api/exam'
import examinationPhoto from '../../assets/illustrations/examination.webp'
import { useStaffBadgesStore } from '../../store/staffBadges'

const tableRef = ref(), dialog = ref(false), current = ref(null), loading = ref(false)
const forms = reactive({}), now = ref(new Date()), staffBadges = useStaffBadgesStore()
const route = useRoute()
const overdueMode = route.query.overdue === '1'
const initialTab = overdueMode ? 'waiting'
  : ['waiting', 'pending', 'reports'].includes(route.query.tab) ? route.query.tab : 'waiting'
const activeTab = ref(initialTab), allRows = ref([])
const pendingRows = computed(() => allRows.value.filter(row => row.order.status === 1))
const waitingRows = computed(() => allRows.value.filter(row => [2, 3].includes(row.order.status)).sort((a, b) => {
  const left = `${a.order.appointDate || '9999-12-31'} ${a.order.appointSlot || '99:99'}`
  const right = `${b.order.appointDate || '9999-12-31'} ${b.order.appointSlot || '99:99'}`
  return left.localeCompare(right) || String(a.order.orderedTime).localeCompare(String(b.order.orderedTime))
}))
const reportRows = computed(() => allRows.value.filter(row => row.order.status === 4))
const shownRows = computed(() => activeTab.value === 'pending' ? pendingRows.value : activeTab.value === 'waiting' ? waitingRows.value : reportRows.value)
const readOnly = computed(() => activeTab.value !== 'waiting')
const statusText = { 1: '待缴费', 2: '待检查', 3: '检查中', 4: '已出报告', 5: '已取消', 6: '已退费' }
const listLoading = ref(true)
const emptyTitle = computed(() => activeTab.value === 'pending' ? '暂无未缴费检查单'
  : activeTab.value === 'reports' ? '暂无已出报告' : '暂无待检查单')
const emptyDescription = computed(() => activeTab.value === 'pending' ? '待患者缴费的检查单会显示在这里。'
  : activeTab.value === 'reports' ? '检验员完成结果录入后，可在这里查看报告。' : '收费完成后的检查单会进入这里。')
const abnormalText = { 0: '正常', 1: '偏高', 2: '偏低', 3: '异常' }
let timer, refreshTimer

async function fetchData() {
  listLoading.value = true
  try {
    allRows.value = await examApi.workbench(overdueMode ? { overdue: true } : {})
    return { total: shownRows.value.length, records: shownRows.value }
  } finally {
    listLoading.value = false
  }
}
function switchTab(tab) { if (!overdueMode || tab === 'waiting') { activeTab.value = tab; tableRef.value?.load() } }
function waitingText(value) {
  if (!value) return '等待时长待刷新'
  const minutes = Math.max(0, Math.floor((now.value.getTime() - new Date(value).getTime()) / 60000))
  if (minutes < 60) return `${minutes} 分钟`
  return `${Math.floor(minutes / 60)} 小时 ${minutes % 60} 分钟`
}
function inferAbnormal(range, value) {
  if (!range || value === '' || value == null) return 0
  const numbers = String(range).match(/\d+(?:\.\d+)?/g)?.map(Number) || [], actual = Number(value)
  if (!Number.isFinite(actual) || numbers.length < 2) return 3
  return actual < numbers[0] ? 2 : actual > numbers[1] ? 1 : 0
}
function open(row) {
  current.value = row
  Object.keys(forms).forEach(key => delete forms[key])
  row.items.forEach(item => {
    forms[item.id] = { itemId: item.itemId, resultValue: item.resultValue || '', resultUnit: item.resultUnit || '',
      abnormalFlag: item.abnormalFlag || 0, conclusion: item.conclusion || '' }
  })
  dialog.value = true
}
function handleResult(item) {
  forms[item.id].abnormalFlag = inferAbnormal(item.referenceRange, forms[item.id].resultValue)
}
async function submit() {
  loading.value = true
  try {
    await examApi.recordBatch(current.value.order.id, { items: current.value.items.map(item => forms[item.id]) })
    ElMessage.success('检查报告已一次性保存')
    dialog.value = false
    await tableRef.value?.load()
    staffBadges.loadBadges({ force: true, withOldest: true })
  } finally { loading.value = false }
}
onMounted(() => {
  timer = window.setInterval(() => { now.value = new Date() }, 60000)
  refreshTimer = window.setInterval(() => { tableRef.value?.load() }, 30000)
})
onBeforeUnmount(() => {
  window.clearInterval(timer)
  window.clearInterval(refreshTimer)
})
</script>

<template>
  <div class="exam-workbench">
    <div class="exam-strip">
      <img :src="examinationPhoto" alt="检查检验服务插画" width="1600" height="1066" loading="lazy" decoding="async" />
      <strong>待检查队列</strong>
    </div>
    <TablePage ref="tableRef" :fetch="fetchData" :show-status="false"
      keyword-placeholder="患者姓名 / 检查单号 / 项目" :empty-title="emptyTitle"
      :empty-description="emptyDescription">
      <template #toolbar>
        <div class="workbench-tabs">
          <span v-if="overdueMode" class="payment-note">超时未出报告 · 仅显示超过项目报告时限的待检查/检查中单据</span>
          <button type="button" :class="{ active: activeTab === 'waiting' }" @click="switchTab('waiting')">待检查 <b v-if="!listLoading">{{ waitingRows.length }}</b></button>
          <button type="button" :disabled="overdueMode" :class="{ active: activeTab === 'pending' }" @click="switchTab('pending')">未缴费 <b v-if="!listLoading">{{ pendingRows.length }}</b></button>
          <button type="button" :disabled="overdueMode" :class="{ active: activeTab === 'reports' }" @click="switchTab('reports')">已出报告 <b v-if="!listLoading">{{ reportRows.length }}</b></button>
        </div>
      </template>
      <template #default="{ rows, loading }">
        <el-table v-loading="loading" :data="rows">
          <el-table-column label="患者" min-width="190">
            <template #default="{ row }">
              <strong class="patient-name">{{ row.patientName || '姓名待确认' }}</strong>
              <span class="subline">{{ row.patientGender === 2 ? '女' : row.patientGender === 1 ? '男' : '性别待确认' }}
                · {{ row.patientAge ?? '年龄未知' }} 岁</span>
              <span v-if="row.fastingRequired" class="fasting">需空腹</span>
              <span v-if="row.order.appointDate" class="fasting">预约 {{ row.order.appointDate }} {{ row.order.appointSlot }}</span>
            </template>
          </el-table-column>
          <el-table-column label="检查项目" min-width="210">
            <template #default="{ row }"><div class="item-tags"><span v-for="item in row.items" :key="item.id">{{ item.itemName }}</span></div></template>
          </el-table-column>
          <el-table-column :label="activeTab === 'reports' ? '开单信息' : '开单与等待'" min-width="190">
            <template #default="{ row }">
              <strong>{{ row.doctorName || '医生待确认' }}</strong>
              <span v-if="activeTab !== 'reports'" class="subline">已等待 {{ waitingText(row.order.orderedTime) }}</span>
              <span class="order-no">{{ row.order.orderNo }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="110"><template #default="{ row }">{{ statusText[row.order.status] }}</template></el-table-column>
          <el-table-column label="操作" width="142" fixed="right" align="right">
            <template #default="{ row }">
              <el-button v-if="activeTab === 'waiting'" v-permission="'exam:execute'" type="primary" @click="open(row)">录入并出报告</el-button>
              <el-button v-else-if="activeTab === 'reports'" text type="primary" @click="open(row)">查看报告</el-button>
              <span v-else class="payment-note">缴费后自动进入待检查</span>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </TablePage>
    <el-dialog v-model="dialog" :title="readOnly ? '查看检查报告' : '录入检查结果'" width="780px">
      <div v-if="current" class="dialog-context">
        <strong>{{ current.patientName }}</strong>
        <span>{{ current.order.orderNo }} · {{ current.doctorName }} · {{ current.patientGender === 2 ? '女' : '男' }}
          {{ current.patientAge ?? '年龄未知' }} 岁</span>
      </div>
      <section v-for="item in current?.items || []" :key="item.id" class="result-card">
        <div class="result-head"><strong>{{ item.itemName }}</strong><span>参考范围：{{ item.referenceRange || '请人工判读' }}</span></div>
        <div class="result-fields">
          <el-form-item label="结果"><el-input v-model="forms[item.id].resultValue" :disabled="readOnly" placeholder="输入数值；影像/心电可留空" @input="handleResult(item)" /></el-form-item>
          <el-form-item label="单位"><el-input v-model="forms[item.id].resultUnit" :disabled="readOnly || Boolean(item.resultUnit)" :placeholder="item.resultUnit ? '' : '字典未配置时可填写'" /></el-form-item>
          <el-form-item label="判读">
            <el-tag type="info">{{ abnormalText[forms[item.id].abnormalFlag] }}</el-tag>
          </el-form-item>
        </div>
        <el-form-item label="结论 / 描述"><el-input v-model="forms[item.id].conclusion" :disabled="readOnly" type="textarea" :rows="2" placeholder="影像、心电、超声填写结论" /></el-form-item>
      </section>
      <template #footer><el-button @click="dialog = false">关闭</el-button><el-button v-if="!readOnly" type="primary" :loading="loading" @click="submit">一次性保存全部报告</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.exam-workbench{display:grid;gap:12px}.exam-strip{position:relative;height:96px;overflow:hidden;border-radius:var(--radius-card);background:var(--bg-surface);border:1px solid var(--line)}.exam-strip img{width:100%;height:100%;object-fit:cover;object-position:center 18%}.exam-strip strong{position:absolute;left:20px;bottom:18px;padding:6px 10px;color:#fff;background:rgba(7,39,91,.78);border-radius:999px;font-size:14px}.patient-name{display:block;color:var(--ink-primary);font-size:15px}.subline,.order-no{display:block;margin-top:3px;color:var(--ink-secondary);font-size:13px}.fasting{display:inline-flex;margin-top:5px;padding:2px 7px;color:#8e4a25;background:var(--warning-soft);border-radius:999px;font-size:12px;font-weight:700}.item-tags{display:flex;flex-wrap:wrap;gap:5px}.item-tags span{padding:3px 7px;color:var(--accent);background:var(--accent-soft);border-radius:999px;font-size:12px}.dialog-context{display:flex;justify-content:space-between;gap:12px;margin-bottom:12px;color:var(--ink-secondary);font-size:13px}.dialog-context strong{color:var(--ink-primary);font-size:16px}.result-card{margin-top:12px;padding:16px;background:var(--bg-page);border:1px solid var(--line);border-radius:12px}.result-head{display:flex;justify-content:space-between;gap:12px;margin-bottom:12px}.result-head strong{color:var(--ink-primary)}.result-head span{color:var(--ink-secondary);font-size:13px}.result-fields{display:grid;grid-template-columns:1.3fr .7fr .8fr;gap:10px}.result-fields :deep(.el-form-item){margin-bottom:10px}@media(max-width:680px){.exam-strip{height:80px}.result-fields{grid-template-columns:1fr}.dialog-context{flex-direction:column}}
.workbench-tabs{display:flex;gap:4px}.workbench-tabs button{min-height:38px;padding:0 12px;color:var(--ink-secondary);background:transparent;border:0;border-radius:8px;cursor:pointer;font:inherit}.workbench-tabs button.active{color:var(--accent);background:var(--accent-soft);font-weight:700}.workbench-tabs b{display:inline-grid;min-width:20px;height:20px;margin-left:4px;color:#fff;background:var(--accent);border-radius:999px;font-size:11px;place-items:center}.payment-note{color:#8e4a25;font-size:12px}
</style>
