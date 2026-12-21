<script setup>
import { computed, ref } from 'vue'
import FollowUpDialog from '../FollowUpDialog.vue'
import { formatVisitTime } from '../../utils/schedule'

const props = defineProps({
  record: { type: Object, required: true },
  mode: { type: String, default: 'patient' }
})

const followUpVisible = ref(false)
const narrative = computed(() => [
  { label: '主诉', value: props.record.chiefComplaint },
  { label: '现病史', value: props.record.presentIllness },
  { label: '既往史', value: props.record.pastHistory },
  { label: '查体', value: props.record.physicalExam }
].filter(item => hasText(item.value)))
const diagnosisContent = computed(() => [
  { label: '诊断代码', value: props.record.diagnosisCode },
  { label: '医嘱', value: props.record.advice }
].filter(item => hasText(item.value)))
const vitalSigns = computed(() => {
  const result = []
  if (props.record.temperature != null) result.push({ label: '体温', value: `${props.record.temperature} ℃` })
  if (props.record.systolicBp != null || props.record.diastolicBp != null) {
    result.push({
      label: '血压',
      value: `${props.record.systolicBp ?? '—'}/${props.record.diastolicBp ?? '—'} mmHg`
    })
  }
  if (props.record.pulse != null) result.push({ label: '脉搏', value: `${props.record.pulse} 次/分` })
  if (props.record.respiratoryRate != null) result.push({ label: '呼吸', value: `${props.record.respiratoryRate} 次/分` })
  if (props.record.height != null) result.push({ label: '身高', value: `${props.record.height} cm` })
  if (props.record.weight != null) result.push({ label: '体重', value: `${props.record.weight} kg` })
  return result
})
const statusText = computed(() => {
  if (props.record.visitStatus === 4) return '已完成'
  if ([2, 3, 8].includes(props.record.visitStatus)) return '就诊中'
  return '已归档'
})
const allergyText = computed(() => props.record.allergyHistory || props.record.allergySnapshot || '')
const hasAllergy = computed(() => Boolean(allergyText.value))
const visitSlotLabel = computed(() => {
  const label = formatVisitTime('', props.record.timeSlot)
  return label === '待确认' ? '' : label
})

const EXAM_STATUS = {
  1: { text: '待缴费', type: 'warning' },
  2: { text: '待检查', type: 'primary' },
  3: { text: '检查中', type: 'primary' },
  4: { text: '已出报告', type: 'success' },
  5: { text: '已取消', type: 'info' },
  6: { text: '已退费', type: 'info' }
}
const PRESCRIPTION_STATUS = {
  1: { text: '待缴费 · 未发药', type: 'warning' },
  2: { text: '已缴费 · 待发药', type: 'primary' },
  3: { text: '已缴费 · 已发药', type: 'success' },
  4: { text: '已退药', type: 'info' }
}
const FREQUENCY = {
  qd: '每日一次',
  bid: '每日两次',
  tid: '每日三次',
  qid: '每日四次',
  prn: '必要时'
}

function hasText(value) {
  return value != null && String(value).trim() !== ''
}

function displayDate(value) {
  if (!value) return ''
  const [year, month, day] = String(value).slice(0, 10).split('-')
  return `${year}年${Number(month)}月${Number(day)}日`
}

function frequencyText(value) {
  return FREQUENCY[value] || value
}
</script>

<template>
  <article class="medical-record-detail">
    <header class="record-hero">
      <div class="hero-main">
        <div class="hero-kicker">
          <time v-if="record.visitDate" :datetime="record.visitDate">{{ displayDate(record.visitDate) }}</time>
          <span class="status-pill" :class="{ reviewing: record.visitStatus !== 4 }">{{ statusText }}</span>
        </div>
        <h1>{{ record.diagnosis || '门诊病历' }}</h1>
        <p class="hero-meta">
          <span v-if="record.regNo">挂号号 {{ record.regNo }}</span>
          <span v-if="record.departmentName">{{ record.departmentName }}</span>
          <span v-if="record.doctorName">{{ record.doctorName }}</span>
          <span v-if="visitSlotLabel">{{ visitSlotLabel }}</span>
        </p>
        <p v-if="mode === 'doctor' || record.patientAge != null" class="patient-meta">
          {{ record.patientName || '患者' }}
          <template v-if="record.patientGender != null"> · {{ record.patientGender === 2 ? '女' : '男' }}</template>
          <template v-if="record.patientAge != null"> · {{ record.patientAge }} 岁</template>
          <template v-if="mode === 'doctor' && record.patientPhone"> · {{ record.patientPhone }}</template>
        </p>
      </div>
      <el-button
        v-if="mode === 'doctor' && record.canArrangeFollowUp"
        type="primary"
        @click="followUpVisible = true"
      >
        安排复诊
      </el-button>
    </header>

    <div v-if="mode === 'doctor'" class="allergy-banner" :class="{ risk: hasAllergy }" role="note">
      <strong>{{ hasAllergy ? '过敏史' : '过敏史未记录' }}</strong>
      <span>{{ hasAllergy ? allergyText : '接诊前请主动向患者核实用药与食物过敏情况' }}</span>
      <small v-if="hasAllergy && record.allergySnapshot && record.allergySnapshot !== allergyText">
        本次就诊记录：{{ record.allergySnapshot }}
      </small>
    </div>

    <section v-if="narrative.length" class="detail-card">
      <h2>病情记录</h2>
      <dl class="narrative-list">
        <div v-for="item in narrative" :key="item.label">
          <dt>{{ item.label }}</dt>
          <dd>{{ item.value }}</dd>
        </div>
      </dl>
    </section>

    <section v-if="vitalSigns.length" class="detail-card">
      <h2>生命体征</h2>
      <dl class="vital-grid">
        <div v-for="item in vitalSigns" :key="item.label">
          <dt>{{ item.label }}</dt>
          <dd>{{ item.value }}</dd>
        </div>
      </dl>
    </section>

    <section v-if="record.diagnosis || diagnosisContent.length" class="detail-card">
      <h2>诊断与医嘱</h2>
      <dl v-if="diagnosisContent.length" class="narrative-list">
        <div v-for="item in diagnosisContent" :key="item.label">
          <dt>{{ item.label }}</dt>
          <dd>{{ item.value }}</dd>
        </div>
      </dl>
      <p v-else class="diagnosis-copy">{{ record.diagnosis }}</p>
    </section>

    <section v-if="record.exams?.length" class="detail-card">
      <div class="section-title-row">
        <h2>检查单与报告</h2>
        <span>{{ record.exams.length }} 张检查单</span>
      </div>
      <div class="document-list">
        <article v-for="exam in record.exams" :key="exam.order.id" class="document-card">
          <header>
            <div>
              <strong>{{ exam.order.orderNo }}</strong>
              <small>开单 {{ exam.order.orderedTime }}</small>
              <small v-if="exam.order.paidTime">缴费 {{ exam.order.paidTime }}</small>
              <small v-if="exam.order.reportedTime">报告 {{ exam.order.reportedTime }}</small>
            </div>
            <div class="document-status">
              <span>检查费 ¥{{ Number(exam.order.totalAmount || 0).toFixed(2) }}</span>
              <el-tag :type="EXAM_STATUS[exam.order.status]?.type || 'info'" effect="light">
                {{ EXAM_STATUS[exam.order.status]?.text || '状态待确认' }}
              </el-tag>
            </div>
          </header>
          <div class="exam-items">
            <div v-for="item in exam.items" :key="item.id">
              <strong>{{ item.itemName }}</strong>
              <small v-if="item.referenceRange" class="reference-range">参考范围：{{ item.referenceRange }}</small>
              <template v-if="item.resultValue">
                <span class="result-value">{{ item.resultValue }} {{ item.resultUnit || item.unit }}</span>
                <em :class="{ abnormal: item.abnormalFlag }">{{ item.abnormalFlag ? '异常结果' : '结果已出' }}</em>
              </template>
              <span v-else class="pending-result">尚未出具结果</span>
              <p v-if="item.conclusion">{{ item.conclusion }}</p>
            </div>
          </div>
        </article>
      </div>
    </section>

    <section v-if="record.prescriptions?.length" class="detail-card">
      <div class="section-title-row">
        <h2>处方明细</h2>
        <span>{{ record.prescriptions.length }} 张处方</span>
      </div>
      <div class="document-list">
        <article v-for="pres in record.prescriptions" :key="pres.id" class="document-card">
          <header>
            <div>
              <strong>{{ pres.presNo }}</strong>
              <small>开具 {{ pres.createTime }}</small>
              <small v-if="pres.paidTime">缴费 {{ pres.paidTime }}</small>
              <small v-if="pres.dispensedTime">发药 {{ pres.dispensedTime }}</small>
            </div>
            <div class="document-status">
              <span>药费 ¥{{ Number(pres.totalAmount || 0).toFixed(2) }}</span>
              <el-tag :type="PRESCRIPTION_STATUS[pres.status]?.type || 'info'" effect="light">
                {{ PRESCRIPTION_STATUS[pres.status]?.text || '状态待确认' }}
              </el-tag>
            </div>
          </header>
          <div class="medicine-table-wrap">
            <table class="medicine-table">
              <thead>
                <tr>
                  <th>药品</th>
                  <th>规格</th>
                  <th>数量</th>
                  <th>用法</th>
                  <th>频次</th>
                  <th>天数</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in pres.items" :key="`${item.medicineId}-${item.medicineName}`">
                  <td><strong>{{ item.medicineName }}</strong></td>
                  <td>{{ item.spec || '—' }}</td>
                  <td>{{ item.quantity }}</td>
                  <td>{{ item.dosage || '—' }}</td>
                  <td>{{ frequencyText(item.frequency) || '—' }}</td>
                  <td>{{ item.days != null ? `${item.days} 天` : '—' }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </article>
      </div>
    </section>

    <FollowUpDialog
      v-if="mode === 'doctor' && record.canArrangeFollowUp"
      v-model="followUpVisible"
      :reg-id="record.regId"
      :patient-name="record.patientName || ''"
    />
  </article>
</template>

<style scoped>
.medical-record-detail {
  width: min(1000px, 100%);
  margin: 0 auto;
  padding: 2px 0 56px;
  color: #182230;
  font-family: var(--font-sans, "Microsoft YaHei", sans-serif);
}

.record-hero,
.detail-card {
  background: #fff;
  border: 1px solid #dce5f0;
  border-radius: 15px;
  box-shadow: 0 5px 18px rgba(35, 73, 126, 0.055);
}

.record-hero {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  padding: 22px;
}

.hero-main {
  min-width: 0;
}

.hero-kicker,
.hero-meta,
.document-status {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.hero-kicker time,
.hero-meta,
.patient-meta {
  color: #5d6e83;
  font-size: 13px;
}

.status-pill {
  padding: 3px 9px;
  color: #1d5c9c;
  background: #e8f2ff;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}

.status-pill.reviewing {
  color: #165f73;
  background: #dff4f8;
}

h1 {
  margin: 9px 0 6px;
  color: #111c2b;
  font-family: var(--font-sans, "Microsoft YaHei", sans-serif);
  font-size: clamp(25px, 3.2vw, 34px);
  font-weight: 760;
  letter-spacing: -0.035em;
  line-height: 1.22;
}

.hero-meta,
.patient-meta {
  display: flex;
  gap: 6px 14px;
  flex-wrap: wrap;
  margin: 0;
  line-height: 1.6;
}

.patient-meta {
  margin-top: 7px;
  color: #245eaa;
  font-weight: 650;
}

.allergy-banner {
  display: flex;
  align-items: baseline;
  gap: 8px 12px;
  flex-wrap: wrap;
  margin-top: 12px;
  padding: 13px 16px;
  color: #295f97;
  background: #edf5ff;
  border: 1px solid #c8dcf7;
  border-radius: 12px;
  font-size: 14px;
}

.allergy-banner.risk {
  color: #9c2820;
  background: #fff1ef;
  border-color: #efc0ba;
}

.allergy-banner small {
  flex-basis: 100%;
  color: #875750;
}

.detail-card {
  margin-top: 14px;
  padding: 20px 22px;
}

.detail-card h2 {
  margin: 0 0 14px;
  color: #182230;
  font-family: var(--font-sans, "Microsoft YaHei", sans-serif);
  font-size: 18px;
  font-weight: 740;
}

.section-title-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.section-title-row > span {
  color: #6a7b90;
  font-size: 12px;
}

.narrative-list {
  display: grid;
  gap: 14px;
  margin: 0;
}

.narrative-list > div {
  display: grid;
  grid-template-columns: 90px minmax(0, 1fr);
  gap: 14px;
}

.narrative-list dt,
.vital-grid dt {
  color: #6a798d;
  font-size: 13px;
}

.narrative-list dd,
.vital-grid dd {
  margin: 0;
  color: #243247;
  line-height: 1.7;
  white-space: pre-wrap;
}

.vital-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
  gap: 10px;
  margin: 0;
}

.vital-grid > div {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 11px 12px;
  background: #f6f9fd;
  border-radius: 10px;
}

.vital-grid dd {
  color: #172435;
  font-size: 17px;
  font-weight: 720;
}

.diagnosis-copy {
  margin: 0;
  color: #243247;
  line-height: 1.7;
}

.document-list {
  display: grid;
  gap: 12px;
}

.document-card {
  overflow: hidden;
  background: #f8fafd;
  border: 1px solid #e0e8f1;
  border-radius: 12px;
}

.document-card > header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  padding: 13px 15px;
  background: #eef4fb;
}

.document-card header > div:first-child {
  display: flex;
  align-items: baseline;
  gap: 10px;
  flex-wrap: wrap;
}

.document-card strong {
  color: #172538;
}

.document-card small,
.document-status > span {
  color: #63748a;
  font-size: 12px;
}

.exam-items {
  display: grid;
  gap: 1px;
  background: #e5ecf4;
}

.exam-items > div {
  display: flex;
  align-items: baseline;
  gap: 6px 12px;
  flex-wrap: wrap;
  padding: 12px 15px;
  background: #fff;
}

.result-value {
  color: #1b5ea9;
  font-weight: 700;
}

.exam-items em {
  padding: 2px 7px;
  color: #236b4e;
  background: #e7f5ee;
  border-radius: 999px;
  font-size: 11px;
  font-style: normal;
  font-weight: 700;
}

.exam-items em.abnormal {
  color: #a53a30;
  background: #fdebe8;
}

.pending-result {
  color: #758397;
  font-size: 13px;
}

.reference-range {
  flex-basis: 100%;
  color: #718096 !important;
}

.exam-items p {
  flex-basis: 100%;
  margin: 2px 0 0;
  color: #5c6d82;
  font-size: 13px;
  line-height: 1.6;
}

.medicine-table-wrap {
  overflow-x: auto;
}

.medicine-table {
  width: 100%;
  min-width: 620px;
  border-collapse: collapse;
  background: #fff;
  font-size: 13px;
}

.medicine-table th,
.medicine-table td {
  padding: 11px 13px;
  text-align: left;
  border-bottom: 1px solid #edf1f6;
}

.medicine-table th {
  color: #66768b;
  background: #fbfcfe;
  font-size: 12px;
  font-weight: 650;
}

.medicine-table tr:last-child td {
  border-bottom: 0;
}

@media (max-width: 640px) {
  .record-hero {
    flex-direction: column;
    padding: 18px;
  }

  .record-hero :deep(.el-button) {
    width: 100%;
  }

  .detail-card {
    padding: 17px;
  }

  .narrative-list > div {
    grid-template-columns: 1fr;
    gap: 4px;
  }
}
</style>
