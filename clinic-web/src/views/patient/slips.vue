<script setup>
import { ref } from 'vue'
import TablePage from '../../components/TablePage.vue'
import PrescriptionSlipViewer from '../../components/PrescriptionSlipViewer.vue'
import PatientPageIntro from '../../components/PatientPageIntro.vue'
import { patientApi } from '../../api/patient'
import { useRouter } from 'vue-router'

const router = useRouter()
const STATUS = {
  1: { text: '待缴费', type: 'warning' },
  2: { text: '缴费成功 · 待取药', type: 'primary' },
  3: { text: '已取药', type: 'success' },
  4: { text: '已退费', type: 'info' }
}

const viewerVisible = ref(false)
const selectedPrescription = ref(null)

function fetchData(params) {
  return patientApi.prescriptions(params)
}

function openPrescription(row) {
  selectedPrescription.value = row
  viewerVisible.value = true
}
</script>

<template>
  <div class="patient-slips">
    <PatientPageIntro
      eyebrow="Prescriptions"
      title="医生处方单"
      description="处方笺按就诊记录整理，可放大查看诊断、药品和用法；缴费与取药状态集中放在“缴费取药”。"
    >
      <el-button @click="router.push('/patient/prescriptions')">前往缴费取药</el-button>
    </PatientPageIntro>

    <TablePage
      title="处方笺列表"
      :fetch="fetchData"
      :show-keyword="false"
      :show-status="false"
      empty-title="还没有可查看的处方单"
      empty-description="医生完成开方后，处方笺会按就诊记录整理在这里。"
    >
    <template #toolbar>
      <el-alert
        type="info"
        :closable="false"
        title="点击任意处方卡片即可放大查看完整处方笺；缴费与取药状态请进入“缴费取药”办理。"
      />
    </template>

    <template #search="{ query }">
      <el-form-item>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 170px">
          <el-option label="待缴费" :value="1" />
          <el-option label="缴费成功 · 待取药" :value="2" />
          <el-option label="已取药" :value="3" />
          <el-option label="已退费" :value="4" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <div v-loading="loading" class="slip-grid-wrap">
        <el-empty v-if="!rows.length" description="暂无医生处方单" :image-size="80" />
        <div v-else class="slip-grid">
          <button
            v-for="row in rows"
            :key="row.presId"
            type="button"
            class="slip-card"
            @click="openPrescription(row)"
          >
            <span class="paper-tape" />
            <span class="card-head">
              <span>
                <small>门诊处方笺</small>
                <strong>{{ row.presNo }}</strong>
              </span>
              <el-tag :type="STATUS[row.status]?.type" size="small" effect="plain">
                {{ STATUS[row.status]?.text }}
              </el-tag>
            </span>

            <span class="card-meta">
              <span><b>开方医生</b>{{ row.doctorName || '—' }}</span>
              <span><b>科室</b>{{ row.deptName || '—' }}</span>
              <span><b>开方时间</b>{{ row.createTime }}</span>
            </span>

            <span class="diagnosis-line">
              <b>诊断</b>{{ row.diagnosis || '未填写' }}
            </span>

            <span class="drug-preview">
              <span v-for="(item, index) in row.items" :key="`${item.medicineName}-${index}`">
                <strong>{{ item.medicineName }}</strong>
                <small>× {{ item.quantity }} · {{ item.dosage || '遵医嘱' }}</small>
              </span>
            </span>

            <span class="card-foot">
              <span class="amount">¥{{ Number(row.presAmount).toFixed(2) }}</span>
              <span class="zoom-hint">点击放大查看完整处方单</span>
            </span>
          </button>
        </div>
      </div>
    </template>
    </TablePage>
  </div>

  <PrescriptionSlipViewer
    v-model="viewerVisible"
    :prescription="selectedPrescription"
  />
</template>

<style scoped>
.slip-grid-wrap {
  min-height: 180px;
}

.slip-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(310px, 1fr));
  gap: 16px;
  padding: 2px 2px 10px;
}

.slip-card {
  position: relative;
  display: flex;
  flex-direction: column;
  min-height: 270px;
  padding: 25px 20px 18px;
  overflow: hidden;
  text-align: left;
  color: #334155;
  background:
    linear-gradient(rgba(255, 253, 247, 0.96), rgba(255, 253, 247, 0.96)),
    repeating-linear-gradient(0deg, #e7dfce 0, #e7dfce 1px, transparent 1px, transparent 26px);
  border: 1px solid #ddd2ba;
  border-radius: 5px;
  box-shadow: 0 5px 16px rgba(71, 61, 42, 0.09);
  cursor: zoom-in;
  transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease;
}

.slip-card:hover,
.slip-card:focus-visible {
  z-index: 1;
  border-color: #a88e5f;
  box-shadow: 0 12px 28px rgba(71, 61, 42, 0.2);
  outline: none;
  transform: translateY(-3px);
}

.paper-tape {
  position: absolute;
  top: -7px;
  left: 50%;
  width: 68px;
  height: 19px;
  background: rgba(214, 193, 151, 0.55);
  transform: translateX(-50%) rotate(-1deg);
}

.card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 11px;
  border-bottom: 2px double #8b7a5a;
}

.card-head > span {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.card-head small {
  color: #8a795b;
  font-family: "SimSun", serif;
  letter-spacing: 2px;
}

.card-head strong {
  color: #3f3a31;
  font-size: 15px;
}

.card-meta {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px 10px;
  margin-top: 13px;
  font-size: 12px;
}

.card-meta span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-meta b,
.diagnosis-line b {
  margin-right: 6px;
  color: #9a896b;
  font-weight: 400;
}

.diagnosis-line {
  display: block;
  margin-top: 11px;
  font-family: "SimSun", serif;
  font-size: 15px;
}

.drug-preview {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-top: 12px;
  padding: 8px 10px;
  background: rgba(222, 211, 188, 0.24);
  border-left: 2px solid #c2ae86;
}

.drug-preview > span {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  min-width: 0;
}

.drug-preview strong {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
}

.drug-preview small {
  flex: 0 0 auto;
  color: #7c6e56;
}

.card-foot {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-top: auto;
  padding-top: 14px;
}

.amount {
  color: #b45338;
  font-size: 18px;
  font-weight: 700;
}

.zoom-hint {
  color: #967a49;
  font-size: 12px;
}

@media (max-width: 560px) {
  .slip-grid {
    grid-template-columns: 1fr;
  }
}
</style>
