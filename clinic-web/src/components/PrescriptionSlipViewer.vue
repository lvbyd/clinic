<script setup>
import { computed, reactive, ref, watch } from 'vue'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  prescription: { type: Object, default: null }
})

const emit = defineEmits(['update:modelValue'])

const scale = ref(1)
const rotation = ref(0)
const offset = reactive({ x: 0, y: 0 })
const drag = reactive({
  active: false,
  pointerId: null,
  startX: 0,
  startY: 0,
  originX: 0,
  originY: 0
})

const STATUS = {
  1: { text: '待缴费', className: 'pending' },
  2: { text: '待取药', className: 'pending' },
  3: { text: '已取药', className: 'success' },
  4: { text: '已退费', className: 'refunded' }
}

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})

const transformStyle = computed(() => ({
  transform: `translate3d(${offset.x}px, ${offset.y}px, 0) rotate(${rotation.value}deg) scale(${scale.value})`
}))

const scalePercent = computed(() => `${Math.round(scale.value * 100)}%`)

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      resetView()
    }
  }
)

function resetView() {
  scale.value = window.innerWidth < 1000 ? 0.68 : 1
  rotation.value = 0
  offset.x = 0
  offset.y = 0
}

function zoomBy(delta) {
  scale.value = Math.min(3, Math.max(0.55, Number((scale.value + delta).toFixed(2))))
}

function handleWheel(event) {
  zoomBy(event.deltaY < 0 ? 0.12 : -0.12)
}

function toggleZoom() {
  if (scale.value > 1.2) {
    resetView()
  } else {
    scale.value = 1.55
    offset.x = 0
    offset.y = 0
  }
}

function rotate() {
  rotation.value = (rotation.value + 90) % 360
}

function pointerDown(event) {
  if (event.button !== 0) {
    return
  }
  drag.active = true
  drag.pointerId = event.pointerId
  drag.startX = event.clientX
  drag.startY = event.clientY
  drag.originX = offset.x
  drag.originY = offset.y
  event.currentTarget.setPointerCapture(event.pointerId)
}

function pointerMove(event) {
  if (!drag.active || drag.pointerId !== event.pointerId) {
    return
  }
  offset.x = drag.originX + event.clientX - drag.startX
  offset.y = drag.originY + event.clientY - drag.startY
}

function pointerUp(event) {
  if (!drag.active) {
    return
  }
  if (event.currentTarget.hasPointerCapture?.(event.pointerId)) {
    event.currentTarget.releasePointerCapture(event.pointerId)
  }
  drag.active = false
  drag.pointerId = null
}
</script>

<template>
  <el-dialog
    v-model="visible"
    fullscreen
    :show-close="false"
    class="slip-viewer-dialog"
    @closed="resetView"
  >
    <template #header>
      <div class="viewer-toolbar">
        <div class="viewer-title">
          <strong>处方单放大预览</strong>
          <span>{{ prescription?.presNo || '' }}</span>
        </div>
        <div class="viewer-controls">
          <button type="button" title="缩小" @click="zoomBy(-0.12)">−</button>
          <span class="zoom-value">{{ scalePercent }}</span>
          <button type="button" title="放大" @click="zoomBy(0.12)">＋</button>
          <button type="button" @click="resetView">重置</button>
          <button type="button" @click="rotate">旋转 90°</button>
          <button type="button" class="close-button" @click="visible = false">关闭</button>
        </div>
      </div>
    </template>

    <div
      v-if="prescription"
      class="viewer-stage"
      :class="{ dragging: drag.active }"
      @wheel.prevent="handleWheel"
      @dblclick="toggleZoom"
      @pointerdown="pointerDown"
      @pointermove="pointerMove"
      @pointerup="pointerUp"
      @pointercancel="pointerUp"
    >
      <div class="slip-paper" :style="transformStyle">
        <div
          v-if="STATUS[prescription.status]"
          class="status-stamp"
          :class="STATUS[prescription.status].className"
        >
          {{ STATUS[prescription.status].text }}
        </div>

        <header class="paper-header">
          <div class="organization">社区卫生服务中心</div>
          <h1>门诊处方笺</h1>
          <div class="serial">处方编号：{{ prescription.presNo }}</div>
        </header>

        <div class="paper-meta">
          <div><span>患者姓名</span>本人</div>
          <div><span>就诊科室</span>{{ prescription.deptName || '—' }}</div>
          <div><span>开方医生</span>{{ prescription.doctorName || '—' }}</div>
          <div><span>开方时间</span>{{ prescription.createTime }}</div>
        </div>

        <section class="diagnosis-section">
          <span class="field-label">临床诊断</span>
          <div class="ruled-content">{{ prescription.diagnosis || '未填写' }}</div>
        </section>

        <section class="medicine-section">
          <div class="section-title">
            <span>Rp.</span>
            <small>药品明细</small>
          </div>
          <table>
            <thead>
              <tr>
                <th class="index-col">序号</th>
                <th>药品名称</th>
                <th>规格</th>
                <th>数量</th>
                <th>每次用法</th>
                <th>频次 / 天数</th>
                <th class="money-col">小计</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(item, index) in prescription.items" :key="`${item.medicineName}-${index}`">
                <td class="index-col">{{ index + 1 }}</td>
                <td class="medicine-name">{{ item.medicineName }}</td>
                <td>{{ item.spec || '—' }}</td>
                <td>{{ item.quantity }}</td>
                <td>{{ item.dosage || '—' }}</td>
                <td>{{ item.frequency || '—' }} / {{ item.days || '—' }} 天</td>
                <td class="money-col">¥{{ Number(item.subtotal).toFixed(2) }}</td>
              </tr>
            </tbody>
          </table>
        </section>

        <section class="advice-section">
          <span class="field-label">医嘱及注意事项</span>
          <div class="ruled-content advice-content">{{ prescription.advice || '无' }}</div>
        </section>

        <div class="paper-total">
          <span>费用合计</span>
          <strong>¥{{ Number(prescription.presAmount).toFixed(2) }}</strong>
        </div>

        <footer class="paper-footer">
          <div>
            <span>开方医生</span>
            <strong>{{ prescription.doctorName || '—' }}</strong>
          </div>
          <div class="signature">
            <span>医生签章</span>
            <em>{{ prescription.doctorName || '医生' }}</em>
          </div>
        </footer>
        <div class="paper-note">本处方仅用于本次门诊诊疗，请遵医嘱用药。</div>
      </div>
    </div>

    <div class="viewer-hint">
      滚轮缩放 · 按住拖动 · 双击切换放大 · 点击“关闭”退出
    </div>
  </el-dialog>
</template>

<style>
.slip-viewer-dialog {
  background: #111827;
}

.slip-viewer-dialog .el-dialog__header {
  height: 64px;
  padding: 0;
  margin: 0;
  background: #0f172a;
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
}

.slip-viewer-dialog .el-dialog__body {
  height: calc(100vh - 64px);
  padding: 0;
  overflow: hidden;
}

.slip-viewer-dialog .el-dialog__footer {
  display: none;
}

@media (max-width: 760px) {
  .slip-viewer-dialog .el-dialog__header {
    height: 90px;
  }

  .slip-viewer-dialog .el-dialog__body {
    height: calc(100vh - 90px);
  }
}
</style>

<style scoped>
.viewer-toolbar {
  height: 64px;
  padding: 0 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: #fff;
}

.viewer-title {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 180px;
}

.viewer-title strong {
  font-size: 16px;
}

.viewer-title span {
  color: #94a3b8;
  font-size: 12px;
}

.viewer-controls {
  display: flex;
  align-items: center;
  gap: 8px;
}

.viewer-controls button {
  min-width: 40px;
  height: 34px;
  padding: 0 12px;
  border: 1px solid rgba(255, 255, 255, 0.22);
  border-radius: 6px;
  color: #e5e7eb;
  background: rgba(255, 255, 255, 0.08);
  cursor: pointer;
}

.viewer-controls button:hover {
  background: rgba(255, 255, 255, 0.17);
}

.viewer-controls .close-button {
  color: #fecaca;
  border-color: rgba(248, 113, 113, 0.45);
}

.zoom-value {
  width: 48px;
  text-align: center;
  color: #cbd5e1;
  font-variant-numeric: tabular-nums;
}

.viewer-stage {
  height: calc(100vh - 96px);
  overflow: hidden;
  display: flex;
  align-items: flex-start;
  justify-content: center;
  padding: 36px 24px 70px;
  background:
    radial-gradient(circle at 50% 15%, rgba(71, 85, 105, 0.42), transparent 42%),
    #111827;
  cursor: grab;
  touch-action: none;
  user-select: none;
}

.viewer-stage.dragging {
  cursor: grabbing;
}

.slip-paper {
  position: relative;
  flex: 0 0 auto;
  width: 840px;
  min-height: 880px;
  padding: 48px 54px 38px;
  box-sizing: border-box;
  color: #1f2937;
  background:
    linear-gradient(rgba(255, 255, 255, 0.94), rgba(255, 255, 255, 0.94)),
    repeating-linear-gradient(0deg, #e5e7eb 0, #e5e7eb 1px, transparent 1px, transparent 28px);
  border: 1px solid #d1d5db;
  border-radius: 4px;
  box-shadow: 0 28px 80px rgba(0, 0, 0, 0.48);
  transform-origin: center top;
  transition: transform 0.12s ease-out;
  will-change: transform;
}

.viewer-stage.dragging .slip-paper {
  transition: none;
}

.paper-header {
  position: relative;
  text-align: center;
  border-bottom: 3px double #334155;
  padding-bottom: 16px;
}

.organization {
  color: #64748b;
  font-size: 14px;
  letter-spacing: 4px;
}

.paper-header h1 {
  margin: 8px 0 10px;
  font-family: "SimSun", "Songti SC", serif;
  font-size: 34px;
  letter-spacing: 10px;
}

.serial {
  font-size: 13px;
  color: #475569;
}

.status-stamp {
  position: absolute;
  top: 112px;
  right: 46px;
  z-index: 2;
  padding: 8px 13px;
  border: 3px solid currentColor;
  border-radius: 50%;
  font-family: "SimSun", serif;
  font-size: 16px;
  font-weight: 700;
  letter-spacing: 2px;
  transform: rotate(-12deg);
  opacity: 0.72;
}

.status-stamp.pending {
  color: #2563eb;
}

.status-stamp.success {
  color: #15803d;
}

.status-stamp.refunded {
  color: #b91c1c;
}

.paper-meta {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px 32px;
  margin-top: 20px;
  font-size: 14px;
}

.paper-meta span,
.field-label,
.paper-footer span {
  display: inline-block;
  min-width: 66px;
  color: #64748b;
  font-size: 13px;
}

.diagnosis-section,
.advice-section {
  margin-top: 20px;
}

.ruled-content {
  min-height: 34px;
  margin-top: 5px;
  padding: 7px 8px;
  border-bottom: 1px solid #94a3b8;
  font-family: "SimSun", "Songti SC", serif;
  font-size: 17px;
  line-height: 1.65;
}

.medicine-section {
  margin-top: 18px;
}

.section-title {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;
}

.section-title span {
  font-family: Georgia, serif;
  font-size: 28px;
  font-style: italic;
}

.section-title small {
  color: #64748b;
}

.medicine-section table {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
  font-size: 13px;
}

.medicine-section th,
.medicine-section td {
  padding: 8px 6px;
  border: 1px solid #94a3b8;
  text-align: left;
  vertical-align: top;
  word-break: break-word;
}

.medicine-section th {
  background: rgba(241, 245, 249, 0.86);
  color: #334155;
  font-weight: 600;
}

.medicine-section th:nth-child(2) {
  width: 19%;
}

.medicine-section th:nth-child(3) {
  width: 15%;
}

.medicine-section th:nth-child(4) {
  width: 7%;
}

.medicine-section th:nth-child(5) {
  width: 16%;
}

.medicine-section th:nth-child(6) {
  width: 16%;
}

.medicine-section .index-col {
  width: 5%;
  text-align: center;
}

.medicine-section .money-col {
  width: 10%;
  text-align: right;
  white-space: nowrap;
}

.medicine-name {
  font-weight: 600;
}

.paper-total {
  display: flex;
  justify-content: flex-end;
  align-items: baseline;
  gap: 18px;
  margin-top: 22px;
  font-size: 15px;
}

.paper-total strong {
  font-size: 23px;
}

.paper-footer {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  margin-top: 26px;
  padding-top: 18px;
  border-top: 1px dashed #94a3b8;
  font-size: 14px;
}

.signature {
  text-align: right;
}

.signature em {
  display: inline-block;
  min-width: 100px;
  color: #334155;
  border-bottom: 1px solid #64748b;
  font-family: "KaiTi", "STKaiti", serif;
  font-size: 20px;
  font-style: normal;
  text-align: center;
}

.paper-note {
  margin-top: 28px;
  color: #64748b;
  text-align: center;
  font-size: 12px;
  letter-spacing: 1px;
}

.viewer-hint {
  position: fixed;
  left: 50%;
  bottom: 16px;
  z-index: 10;
  padding: 7px 16px;
  color: #cbd5e1;
  background: rgba(15, 23, 42, 0.88);
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 999px;
  font-size: 12px;
  transform: translateX(-50%);
  pointer-events: none;
}

@media (max-width: 760px) {
  .viewer-toolbar {
    height: auto;
    min-height: 88px;
    padding: 10px 12px;
    align-items: flex-start;
    flex-direction: column;
  }

  .viewer-controls {
    width: 100%;
    overflow-x: auto;
  }

  .viewer-title span {
    display: none;
  }

  .viewer-stage {
    height: calc(100vh - 112px);
    padding: 22px 14px 64px;
  }
}
</style>
