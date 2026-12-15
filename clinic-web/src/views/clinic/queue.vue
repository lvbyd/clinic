<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import TablePage from '../../components/TablePage.vue'
import { clinicApi } from '../../api/clinic'
import { departmentApi } from '../../api/basic'
import { useUserStore } from '../../store/user'

const router = useRouter()
const store = useUserStore()
const depts = ref([])
const now = ref(new Date())
let clockTimer

const STATUS = {
  1: { text: '待接诊', tone: 'pending' },
  2: { text: '接诊中', tone: 'active' },
  3: { text: '已开方', tone: 'done' }
}

function fetchData(params) {
  return clinicApi.queue(params)
}

function waitingMinutes(value) {
  const time = new Date(value).getTime()
  if (!Number.isFinite(time)) return null
  return Math.max(0, Math.floor((now.value.getTime() - time) / 60000))
}

function waitingText(value) {
  const minutes = waitingMinutes(value)
  if (minutes == null) return '等待时长待刷新'
  if (minutes < 1) return '不到 1 分钟'
  if (minutes < 60) return `${minutes} 分钟`
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  return rest ? `${hours} 小时 ${rest} 分钟` : `${hours} 小时`
}

function nextPatient(rows) {
  return rows.find((row) => row.visitStatus === 1) || null
}

function rowClass({ row }, rows) {
  return nextPatient(rows)?.regId === row.regId ? 'next-patient-row' : ''
}

function openVisit(row) {
  router.push(`/clinic/visit/${row.regId}`)
}

onMounted(async () => {
  clockTimer = window.setInterval(() => {
    now.value = new Date()
  }, 60000)
  if (store.hasPerm('basic:view')) {
    depts.value = (await departmentApi.options().catch(() => [])) || []
  }
})

onBeforeUnmount(() => {
  window.clearInterval(clockTimer)
})
</script>

<template>
  <TablePage
    :fetch="fetchData"
    :show-status="false"
    keyword-placeholder="患者姓名 / 挂号号"
    empty-title="暂无待接诊患者"
    empty-description="新挂号会按等待顺序出现在这里；可展开更多筛选查看其他日期或科室。"
  >
    <template #search="{ query }">
      <el-form-item>
        <el-date-picker
          v-model="query.date"
          type="date"
          placeholder="就诊日期"
          value-format="YYYY-MM-DD"
          clearable
          style="width: 150px"
        />
      </el-form-item>
      <el-form-item>
        <el-select v-model="query.visitStatus" placeholder="全部状态" clearable style="width: 130px">
          <el-option label="待接诊" :value="1" />
          <el-option label="接诊中" :value="2" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="depts.length">
        <el-select v-model="query.deptId" placeholder="全部科室" clearable style="width: 140px">
          <el-option v-for="d in depts" :key="d.id" :label="d.name" :value="d.id" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <div v-if="nextPatient(rows)" class="next-patient">
        <div class="next-copy">
          <span class="next-label">下一位</span>
          <strong>{{ nextPatient(rows).patientName }}</strong>
          <span v-if="nextPatient(rows).allergyHistory" class="risk-mark">
            过敏：{{ nextPatient(rows).allergyHistory }}
          </span>
          <span>
            {{ nextPatient(rows).workDate }} {{ nextPatient(rows).timeSlot }}
            · 已等待 {{ waitingText(nextPatient(rows).regTime) }}
          </span>
        </div>
        <el-button
          v-permission="'clinic:prescribe'"
          type="primary"
          class="core-action"
          @click="openVisit(nextPatient(rows))"
        >
          开始接诊
        </el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="rows"
        :row-class-name="({ row }) => rowClass({ row }, rows)"
      >
        <el-table-column label="患者" min-width="230">
          <template #default="{ row }">
            <div class="patient-cell">
              <div class="patient-line">
                <strong>{{ row.patientName || '姓名待确认' }}</strong>
                <span>
                  {{ row.patientGender === 1 ? '男' : row.patientGender === 2 ? '女' : '性别待确认' }}
                  <template v-if="row.patientAge != null"> · {{ row.patientAge }} 岁</template>
                </span>
                <span v-if="row.allergyHistory" class="risk-mark">过敏：{{ row.allergyHistory }}</span>
              </div>
              <small>{{ row.regNo }}</small>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="时段与等待" min-width="190">
          <template #default="{ row }">
            <div class="time-cell">
              <strong>{{ row.workDate }} {{ row.timeSlot }}</strong>
              <span>已等待 {{ waitingText(row.regTime) }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="科室 / 医生" min-width="150">
          <template #default="{ row }">
            <strong class="secondary-strong">{{ row.deptName || '科室待确认' }}</strong>
            <small>{{ row.doctorName || '医生待确认' }}</small>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="status-pill" :class="`tone-${STATUS[row.visitStatus]?.tone || 'pending'}`">
              {{ STATUS[row.visitStatus]?.text || '状态待确认' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="128" fixed="right" align="right">
          <template #default="{ row }">
            <el-button
              v-if="row.visitStatus === 1"
              v-permission="'clinic:prescribe'"
              type="primary"
              class="core-action"
              @click="openVisit(row)"
            >
              接诊
            </el-button>
            <el-button
              v-else-if="row.visitStatus === 2"
              v-permission="'clinic:prescribe'"
              type="primary"
              class="core-action"
              @click="openVisit(row)"
            >
              继续接诊
            </el-button>
            <span v-else class="muted">已处理</span>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </TablePage>
</template>

<style scoped>
.next-patient {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 20px;
  background: #eef6f4;
  border-bottom: 1px solid #cfe0dc;
}

.next-copy {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 12px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.next-copy strong {
  color: var(--ink-primary);
  font-size: 16px;
}

.next-label {
  padding: 3px 8px;
  color: #fff;
  background: var(--accent);
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}

.patient-cell,
.time-cell {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.patient-line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 8px;
}

.patient-line strong {
  color: var(--ink-primary);
  font-size: 15px;
}

.patient-line > span:not(.risk-mark),
.patient-cell small,
.time-cell span,
.secondary-strong + small {
  color: var(--ink-secondary);
  font-size: 13px;
}

.patient-cell small,
.secondary-strong + small {
  display: block;
  font-variant-numeric: tabular-nums;
}

.risk-mark {
  padding: 3px 7px;
  color: #a52e25;
  background: #fbece9;
  border: 1px solid #e9bdb6;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 650;
}

.time-cell strong,
.secondary-strong {
  color: var(--ink-primary);
  font-weight: 650;
}

.status-pill {
  display: inline-flex;
  padding: 4px 9px;
  border-radius: 999px;
  font-size: 13px;
  font-weight: 650;
}

.tone-pending {
  color: #8e4a25;
  background: #faece4;
}

.tone-active {
  color: var(--accent);
  background: var(--bg-accent-soft);
}

.tone-done {
  color: #12633f;
  background: #e6f2eb;
}

.muted {
  color: var(--ink-secondary);
  font-size: 13px;
}

:deep(.next-patient-row > td.el-table__cell) {
  background: #fbfcf9;
}

@media (max-width: 680px) {
  .next-patient {
    align-items: stretch;
    flex-direction: column;
    padding: 14px 16px;
  }

  .next-patient :deep(.el-button) {
    width: 100%;
  }
}
</style>
