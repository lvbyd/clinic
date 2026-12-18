<script setup>
import { computed } from 'vue'

const props = defineProps({
  record: { type: Object, required: true },
  mode: { type: String, default: 'patient' }
})
const emit = defineEmits(['open'])

const status = computed(() => {
  if (props.record.followUpScheduled) return { text: '待复诊', tone: 'follow-up' }
  if (props.record.recordStatus === 2 && props.record.visitStatus === 4) return { text: '已完成', tone: 'done' }
  if ([2, 3, 8].includes(props.record.visitStatus)) return { text: '就诊中', tone: 'active' }
  return { text: '已归档', tone: 'neutral' }
})

function formatDate(value) {
  if (!value) return '日期待确认'
  const [year, month, day] = String(value).slice(0, 10).split('-')
  return `${year}年${Number(month)}月${Number(day)}日`
}
</script>

<template>
  <article
    class="record-card"
    role="link"
    tabindex="0"
    :aria-label="`查看${formatDate(record.visitDate)} ${record.diagnosis || '门诊病历'}详情`"
    @click="emit('open', record)"
    @keydown.enter="emit('open', record)"
    @keydown.space.prevent="emit('open', record)"
  >
    <header>
      <time :datetime="record.visitDate">{{ formatDate(record.visitDate) }}</time>
      <span class="status-pill" :class="`tone-${status.tone}`">{{ status.text }}</span>
    </header>

    <h2>{{ record.diagnosis || '门诊病历' }}</h2>

    <div class="card-body">
      <p v-if="mode === 'doctor' && record.patientName" class="patient-line">{{ record.patientName }}</p>
      <p v-if="record.departmentName || record.doctorName" class="meta-line">
        <template v-if="record.departmentName">{{ record.departmentName }}</template>
        <span v-if="record.departmentName && record.doctorName" aria-hidden="true">·</span>
        <template v-if="record.doctorName">{{ record.doctorName }}</template>
      </p>
      <p v-if="record.chiefComplaint" class="complaint">{{ record.chiefComplaint }}</p>
    </div>

    <footer>
      <span v-if="record.hasExamReport" class="document-badge">
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <path d="M7 3h8l4 4v14H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2Z" />
          <path d="M14 3v5h5M9 13h6M9 17h6" />
        </svg>
        检查报告
      </span>
      <span v-if="record.hasPrescription" class="document-badge">
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <path d="m8.2 16.8 8.6-8.6a3 3 0 0 0-4.2-4.2l-8.6 8.6a3 3 0 0 0 4.2 4.2Z" />
          <path d="m7.5 7.5 6 6" />
        </svg>
        处方
      </span>
      <span class="enter-label">查看详情 <span aria-hidden="true">→</span></span>
    </footer>
  </article>
</template>

<style scoped>
.record-card {
  display: grid;
  min-height: 224px;
  height: 100%;
  grid-template-rows: auto auto minmax(0, 1fr) auto;
  gap: 11px;
  padding: 18px;
  color: #182230;
  text-align: left;
  background: #fff;
  border: 1px solid #dce5f0;
  border-radius: 14px;
  box-shadow: 0 5px 18px rgba(35, 73, 126, 0.06);
  cursor: pointer;
  transition: transform 0.16s ease, border-color 0.16s ease, box-shadow 0.16s ease;
  font-family: var(--font-sans, "Microsoft YaHei", sans-serif);
}

button,
article {
  -webkit-tap-highlight-color: transparent;
}

.record-card:hover {
  border-color: #5c91e5;
  box-shadow: 0 10px 26px rgba(27, 91, 186, 0.14);
  transform: translateY(-2px);
}

.record-card:focus-visible {
  border-color: #1f69d7;
  box-shadow: 0 0 0 3px rgba(31, 105, 215, 0.2);
  outline: none;
}

header,
footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

time {
  color: #607086;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.status-pill {
  display: inline-flex;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
}

.tone-done {
  color: #1d5c9c;
  background: #e8f2ff;
}

.tone-follow-up {
  color: #76510c;
  background: #fff0c9;
}

.tone-active {
  color: #165f73;
  background: #dff4f8;
}

.tone-neutral {
  color: #586679;
  background: #eef2f7;
}

h2 {
  display: -webkit-box;
  margin: 0;
  overflow: hidden;
  color: #111c2b;
  font-family: var(--font-sans, "Microsoft YaHei", sans-serif);
  font-size: 19px;
  font-weight: 720;
  letter-spacing: -0.01em;
  line-height: 1.35;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 1;
}

.card-body {
  min-height: 0;
}

.card-body p {
  margin: 0;
}

.patient-line {
  margin-bottom: 4px !important;
  color: #1e5fae;
  font-size: 13px;
  font-weight: 700;
}

.meta-line {
  display: flex;
  align-items: center;
  gap: 6px;
  color: #53647a;
  font-size: 13px;
}

.complaint {
  display: -webkit-box;
  margin-top: 9px !important;
  overflow: hidden;
  color: #66758a;
  font-size: 13px;
  line-height: 1.6;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

footer {
  min-height: 30px;
  padding-top: 10px;
  border-top: 1px solid #edf1f6;
}

.document-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: #35628f;
  font-size: 12px;
  font-weight: 650;
}

.document-badge svg {
  width: 16px;
  height: 16px;
  fill: none;
  stroke: currentColor;
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-width: 1.8;
}

.enter-label {
  margin-left: auto;
  color: #1f66d0;
  font-size: 12px;
  font-weight: 700;
}

@media (max-width: 520px) {
  .record-card {
    min-height: 206px;
  }
}
</style>
