<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { scheduleApi } from '../../api/schedule'
import { departmentApi } from '../../api/basic'
import { ALL_DAY_SLOTS, formatTimeSlot, formatVisitTime, groupSlots } from '../../utils/schedule'

const route = useRoute()
const tightMode = route.query.tight === '1'
const tableRef = ref()
const formRef = ref()
const batchFormRef = ref()
const depts = ref([])
const doctors = ref([])
const dialogVisible = ref(false)
const batchVisible = ref(false)
const editingId = ref(null)
const futureSevenDaysMissing = ref(false)

const TIME_SLOTS = ALL_DAY_SLOTS
const SLOT_GROUPS = groupSlots(ALL_DAY_SLOTS.map(slot => ({ timeSlot: slot })))

const STATUS = {
  1: { text: '可挂号', type: 'success' },
  2: { text: '已满', type: 'warning' },
  3: { text: '已停诊', type: 'info' }
}

const form = reactive({ doctorId: null, workDate: '', timeSlot: '09:00-10:00', totalNum: 10 })
const batchForm = reactive({
  doctorId: null,
  range: [],
  timeSlots: [...TIME_SLOTS],
  totalNum: 10
})

const rules = {
  doctorId: [{ required: true, message: '请选择医生', trigger: 'change' }],
  workDate: [{ required: true, message: '请选择出诊日期', trigger: 'change' }],
  timeSlot: [{ required: true, message: '请选择时段', trigger: 'change' }],
  totalNum: [{ required: true, message: '请输入号源数量', trigger: 'blur' }]
}

const batchRules = {
  doctorId: [{ required: true, message: '请选择医生', trigger: 'change' }],
  range: [{ required: true, message: '请选择日期范围', trigger: 'change' }]
}

function today() {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

function feeText(doctorId) {
  const doctor = doctors.value.find(item => item.id === doctorId)
  return doctor ? `¥${Number(doctor.regFee || 0).toFixed(2)}` : '选择医生后自动确定'
}

function fetchData(params) {
  return scheduleApi.page(params)
}

onMounted(async () => {
  const [deptList, doctorList] = await Promise.all([
    departmentApi.options().catch(() => []),
    scheduleApi.doctors().catch(() => [])
  ])
  depts.value = deptList || []
  doctors.value = doctorList || []
  await checkFutureSevenDays()
})

async function checkFutureSevenDays() {
  const results = await Promise.allSettled(Array.from({ length: 7 }, (_, offset) => {
    const target = new Date()
    target.setDate(target.getDate() + offset)
    const pad = (value) => String(value).padStart(2, '0')
    const workDate = `${target.getFullYear()}-${pad(target.getMonth() + 1)}-${pad(target.getDate())}`
    return scheduleApi.page({ page: 1, size: 1, workDate })
  }))
  if (results.some(result => result.status === 'rejected')) {
    futureSevenDaysMissing.value = false
    return
  }
  futureSevenDaysMissing.value = results.every(result =>
    Number(result.value?.total || result.value?.records?.length || 0) === 0
  )
}

function openCreate() {
  editingId.value = null
  Object.assign(form, { doctorId: null, workDate: today(), timeSlot: '09:00-10:00', totalNum: 10 })
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    doctorId: row.doctorId,
    workDate: row.workDate,
    timeSlot: row.timeSlot,
    totalNum: row.totalNum
  })
  dialogVisible.value = true
}

async function submit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  const payload = { ...form }
  if (editingId.value) {
    await scheduleApi.update(editingId.value, payload)
    ElMessage.success('修改成功')
  } else {
    await scheduleApi.create(payload)
    ElMessage.success('新增成功')
  }
  dialogVisible.value = false
  tableRef.value.load()
  checkFutureSevenDays()
}

function openBatch() {
  Object.assign(batchForm, {
    doctorId: null,
    range: [today(), today()],
    timeSlots: [...TIME_SLOTS],
    totalNum: 10
  })
  batchVisible.value = true
}

async function submitBatch() {
  const valid = await batchFormRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  if (!batchForm.timeSlots.length) {
    ElMessage.warning('请至少选择一个时段')
    return
  }
  const result = await scheduleApi.batch({
    doctorId: batchForm.doctorId,
    startDate: batchForm.range[0],
    endDate: batchForm.range[1],
    timeSlots: batchForm.timeSlots,
    totalNum: batchForm.totalNum
  })
  ElMessage.success(`生成完成：新增 ${result.created} 条，跳过已存在 ${result.skipped} 条`)
  batchVisible.value = false
  tableRef.value.load()
  checkFutureSevenDays()
}

async function changeStatus(row) {
  const target = row.status === 3 ? 1 : 3
  const action = target === 3 ? '停诊' : '恢复'
  await ElMessageBox.confirm(`确认${action}「${row.doctorName} ${formatVisitTime(row.workDate, row.timeSlot)}」的号源？`, '提示', {
    type: 'warning'
  })
  await scheduleApi.changeStatus(row.id, target)
  ElMessage.success(`${action}成功`)
  tableRef.value.load()
}

async function remove(row) {
  await ElMessageBox.confirm(
    `确认删除「${row.doctorName} ${formatVisitTime(row.workDate, row.timeSlot)}」的排班？`,
    '提示',
    { type: 'warning' }
  )
  await scheduleApi.remove(row.id)
  ElMessage.success('删除成功')
  tableRef.value.load()
  checkFutureSevenDays()
}
</script>

<template>
  <el-alert
    v-if="futureSevenDaysMissing"
    title="未来 7 天没有任何排班，患者端将显示无号提示。系统启动时通常会自动续期，请检查排班配置或手动批量生成。"
    type="warning"
    :closable="false"
    show-icon
    class="schedule-warning"
  />
  <el-alert
    v-if="tightMode"
    title="号源紧张视图：未来 3 天内、余量不超过 20% 的未停诊时段。可直接修改号数、恢复或停诊。"
    type="warning"
    :closable="false"
    show-icon
    style="margin-bottom: 12px"
  />
  <TablePage
    ref="tableRef"
    title="排班号源"
    :fetch="fetchData"
    :show-keyword="false"
    :show-status="false"
    :initial-query="{ tight: tightMode ? true : undefined }"
  >
    <template #toolbar>
      <el-button v-permission="'schedule:add'" type="primary" @click="openCreate">新增排班</el-button>
      <el-button v-permission="'schedule:add'" plain @click="openBatch">批量生成</el-button>
    </template>

    <template #search="{ query }">
      <el-form-item>
        <el-date-picker
          v-model="query.workDate"
          type="date"
          placeholder="出诊日期"
          value-format="YYYY-MM-DD"
          clearable
          style="width: 160px"
        />
      </el-form-item>
      <el-form-item>
        <el-select v-model="query.deptId" placeholder="全部科室" clearable style="width: 140px">
          <el-option v-for="d in depts" :key="d.id" :label="d.name" :value="d.id" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px">
          <el-option label="可挂号" :value="1" />
          <el-option label="已满" :value="2" />
          <el-option label="已停诊" :value="3" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows" :row-class-name="({ row }) => row.workDate === today() ? 'today-row' : ''">
        <el-table-column label="出诊日期" width="150">
          <template #default="{ row }">
            <strong>{{ row.workDate }}</strong>
            <span v-if="row.workDate === today()" class="today-badge">今日</span>
          </template>
        </el-table-column>
        <el-table-column prop="deptName" label="科室" width="110" />
        <el-table-column label="医生" min-width="160">
          <template #default="{ row }">
            {{ row.doctorName }}
            <el-tag v-if="row.doctorTitle" size="small" type="info" style="margin-left: 6px">
              {{ row.doctorTitle }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="时段" width="175">
          <template #default="{ row }">{{ formatVisitTime(row.workDate, row.timeSlot) }}</template>
        </el-table-column>
        <el-table-column label="号源（余/总）" width="130">
          <template #default="{ row }">
            <span :class="row.remainNum === 0 ? 'danger' : 'ok'">{{ row.remainNum }}</span>
            / {{ row.totalNum }}
          </template>
        </el-table-column>
        <el-table-column label="挂号费" width="100" align="right">
          <template #default="{ row }">¥{{ Number(row.regFee).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="STATUS[row.status]?.type" size="small">{{ STATUS[row.status]?.text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button v-permission="'schedule:edit'" text type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-permission="'schedule:edit'" plain :disabled="row.status === 0" :type="row.status === 3 ? 'success' : 'warning'" @click="changeStatus(row)">
              {{ row.status === 3 ? '恢复' : '停诊' }}
            </el-button>
            <el-button v-permission="'schedule:delete'" type="danger" plain @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </TablePage>

  <el-dialog v-model="dialogVisible" :title="editingId ? '编辑排班' : '新增排班'" width="520px">
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="医生" prop="doctorId">
        <el-select v-model="form.doctorId" placeholder="请选择医生" filterable :disabled="!!editingId" style="width: 100%">
          <el-option
            v-for="d in doctors"
            :key="d.id"
            :label="`${d.name}（${d.deptName || '无科室'} · ${d.title || '医师'}）`"
            :value="d.id"
          />
        </el-select>
        <span class="tip">挂号费按医生职称自动确定：{{ feeText(form.doctorId) }}</span>
      </el-form-item>
      <el-form-item label="出诊日期" prop="workDate">
        <el-date-picker
          v-model="form.workDate"
          type="date"
          value-format="YYYY-MM-DD"
          :disabled="!!editingId"
          style="width: 100%"
        />
      </el-form-item>
      <el-form-item label="时段" prop="timeSlot">
        <el-select v-model="form.timeSlot" :disabled="!!editingId" style="width: 100%">
          <el-option v-for="slot in TIME_SLOTS" :key="slot" :label="formatTimeSlot(slot)" :value="slot" />
        </el-select>
      </el-form-item>
      <el-form-item label="号源数量" prop="totalNum">
        <el-input-number v-model="form.totalNum" :min="1" :max="200" />
        <span class="tip">已挂号的不算在内，改大改小会同步调整余号</span>
      </el-form-item>
      <el-form-item label="挂号费">
        <strong>{{ feeText(form.doctorId) }}</strong>
        <span class="tip">统一按职称：主任 20 / 副主任 15 / 主治 10 / 住院 8</span>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="dialogVisible = false">取消</el-button>
      <el-button type="primary" @click="submit">保存</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="batchVisible" title="批量生成排班" width="560px">
    <el-form ref="batchFormRef" :model="batchForm" :rules="batchRules" label-width="90px">
      <el-form-item label="医生" prop="doctorId">
        <el-select v-model="batchForm.doctorId" placeholder="请选择医生" filterable style="width: 100%">
          <el-option
            v-for="d in doctors"
            :key="d.id"
            :label="`${d.name}（${d.deptName || '无科室'} · ${d.title || '医师'}）`"
            :value="d.id"
          />
        </el-select>
        <span class="tip">挂号费按医生职称自动确定：{{ feeText(batchForm.doctorId) }}</span>
      </el-form-item>
      <el-form-item label="日期范围" prop="range">
        <el-date-picker
          v-model="batchForm.range"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 100%"
        />
      </el-form-item>
      <el-form-item label="时段">
        <el-checkbox-group v-model="batchForm.timeSlots">
          <div v-for="group in SLOT_GROUPS" :key="group.key" class="slot-batch-group">
            <div class="slot-batch-label">{{ group.label }}</div>
            <el-checkbox v-for="slot in group.slots" :key="slot.timeSlot" :value="slot.timeSlot">
              {{ formatTimeSlot(slot.timeSlot) }}
            </el-checkbox>
          </div>
        </el-checkbox-group>
      </el-form-item>
      <el-form-item label="每时段号数">
        <el-input-number v-model="batchForm.totalNum" :min="1" :max="200" />
      </el-form-item>
      <el-form-item label="挂号费">
        <el-input-number v-model="batchForm.regFee" :min="0" :max="999" :precision="2" :step="5" />
      </el-form-item>
      <el-alert
        type="info"
        :closable="false"
        title="已存在的医生 + 日期 + 时段会自动跳过，单次跨度不超过 31 天。"
      />
    </el-form>
    <template #footer>
      <el-button @click="batchVisible = false">取消</el-button>
      <el-button type="primary" @click="submitBatch">生成</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.schedule-warning {
  margin-bottom: 12px;
}
</style>

<style scoped>
.today-badge {
  display: inline-flex;
  margin-left: 6px;
  padding: 2px 7px;
  color: var(--accent);
  background: var(--bg-accent-soft);
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}

:deep(.today-row > td.el-table__cell) {
  background: #f6faf9;
}

.ok {
  color: #67c23a;
  font-weight: 600;
}

.danger {
  color: #f56c6c;
  font-weight: 600;
}

.tip {
  margin-left: 10px;
  font-size: 12px;
  color: #909399;
}

.slot-batch-group {
  width: 100%;
  margin-bottom: 8px;
}

.slot-batch-label {
  margin-bottom: 4px;
  font-size: 12px;
  color: #909399;
}
</style>
