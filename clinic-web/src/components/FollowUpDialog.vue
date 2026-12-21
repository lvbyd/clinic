<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { clinicApi } from '../api/clinic'
import { formatVisitTime } from '../utils/schedule'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  regId: { type: Number, default: null },
  patientName: { type: String, default: '' }
})
const emit = defineEmits(['update:modelValue', 'arranged'])

const loading = ref(false)
const submitting = ref(false)
const options = ref(null)
const selectedDate = ref('')
const selectedScheduleId = ref(null)
const reason = ref('')

const slotsForDate = computed(() => (options.value?.slots || [])
  .filter(slot => slot.workDate === selectedDate.value))
const existing = computed(() => Boolean(options.value?.existingFollowUpRegId))

function dateLabel(date) {
  const slots = (options.value?.slots || []).filter(slot => slot.workDate === date)
  const availableCount = slots.filter(slot => slot.available).length
  const remain = slots.reduce((sum, slot) => sum + Number(slot.remainNum || 0), 0)
  return `${date}（${availableCount ? `${availableCount} 个可预约时段，余 ${remain}` : (slots[0]?.unavailableReason || '暂无可用号源')}）`
}

function selectDate() {
  if (!slotsForDate.value.some(slot => slot.scheduleId === selectedScheduleId.value && slot.available)) {
    selectedScheduleId.value = null
  }
}

async function load() {
  if (!props.regId) return
  loading.value = true
  try {
    options.value = await clinicApi.followUpOptions(props.regId)
    const dates = options.value?.dates || []
    selectedDate.value = dates.find(date => (options.value?.slots || [])
      .some(slot => slot.workDate === date && slot.available)) || dates[0] || ''
    selectedScheduleId.value = null
    reason.value = ''
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!selectedScheduleId.value) {
    ElMessage.warning('请选择可预约的复诊时段')
    return
  }
  submitting.value = true
  try {
    const result = await clinicApi.arrangeFollowUp(props.regId, {
      scheduleId: selectedScheduleId.value,
      reason: reason.value.trim() || null
    })
    ElMessage.success(result.alreadyExisted
      ? `该就诊已安排过复诊，挂号单号 ${result.regNo}`
      : `复诊已安排，已生成待就诊挂号 ${result.regNo}`)
    emit('arranged', result)
    emit('update:modelValue', false)
  } catch {
    await load()
  } finally {
    submitting.value = false
  }
}

watch(() => props.modelValue, (visible) => {
  if (visible) load()
})
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    title="安排复诊"
    width="min(680px, 94vw)"
    destroy-on-close
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div v-loading="loading" class="follow-up-dialog">
      <div v-if="options" class="context">
        <strong>{{ options.doctorName }} · {{ options.deptName }}</strong>
        <span>患者 {{ patientName }}，原挂号 {{ options.originalRegNo }}</span>
      </div>

      <el-alert
        v-if="existing"
        type="info"
        :closable="false"
        show-icon
        title="本次就诊已经安排过复诊"
        :description="`已有安排：${formatVisitTime(options.existingWorkDate, options.existingTimeSlot)}，挂号 ${options.existingFollowUpRegNo || ''}${options.existingReason ? `；原因：${options.existingReason}` : ''}。系统不会再占用号源或生成第二条复诊挂号。`"
      />

      <template v-else>
        <el-form label-position="top">
          <el-form-item label="复诊日期" required>
            <el-select v-model="selectedDate" style="width: 100%" placeholder="从该医生排班中选择日期" @change="selectDate">
              <el-option
                v-for="date in options?.dates || []"
                :key="date"
                :label="dateLabel(date)"
                :value="date"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="复诊时段" required>
            <div v-if="slotsForDate.length" class="slot-grid">
              <button
                v-for="slot in slotsForDate"
                :key="slot.scheduleId"
                type="button"
                class="slot-card"
                :class="{ selected: selectedScheduleId === slot.scheduleId, unavailable: !slot.available }"
                :disabled="!slot.available"
                @click="selectedScheduleId = slot.scheduleId"
              >
                <strong>{{ formatVisitTime('', slot.timeSlot) }}</strong>
                <span v-if="slot.available">余 {{ slot.remainNum }} 个号源 · ¥{{ Number(slot.regFee).toFixed(2) }}</span>
                <span v-else class="reason">{{ slot.unavailableReason }}</span>
              </button>
            </div>
            <el-empty v-else :image-size="55" description="所选日期没有医生排班" />
          </el-form-item>
          <el-form-item label="复诊原因（选填）">
            <el-input
              v-model="reason"
              type="textarea"
              :rows="3"
              maxlength="255"
              show-word-limit
              placeholder="如：查看检查报告、调整用药方案"
            />
          </el-form-item>
        </el-form>
        <p class="hint">提交后将生成一条新的待就诊挂号，患者可在“我的挂号”和消息中心看到复诊时间及原因。</p>
      </template>
    </div>
    <template #footer>
      <el-button @click="emit('update:modelValue', false)">{{ existing ? '关闭' : '取消' }}</el-button>
      <el-button v-if="!existing" type="primary" :loading="submitting" @click="submit">确认安排复诊</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.follow-up-dialog { display: grid; gap: 16px; }
.context { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; flex-wrap: wrap; color: var(--ink-secondary); }
.context strong { color: var(--ink-primary); }
.slot-grid { display: grid; width: 100%; grid-template-columns: repeat(auto-fit, minmax(170px, 1fr)); gap: 10px; }
.slot-card { display: flex; min-height: 72px; flex-direction: column; align-items: flex-start; justify-content: center; gap: 5px; padding: 11px 13px; color: var(--ink-primary); text-align: left; background: #fff; border: 1px solid var(--line-strong); border-radius: 10px; cursor: pointer; font: inherit; }
.slot-card span { color: var(--ink-secondary); font-size: 12px; }
.slot-card.selected { color: var(--accent); background: var(--bg-accent-soft); border-color: var(--accent); box-shadow: 0 0 0 1px var(--accent) inset; }
.slot-card.unavailable { color: var(--ink-muted); background: var(--bg-subtle); cursor: not-allowed; opacity: .75; }
.slot-card .reason { color: #a52e25; font-weight: 650; }
.hint { margin: 0; color: var(--ink-secondary); font-size: 13px; line-height: 1.6; }
</style>
