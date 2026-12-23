<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import TablePage from '../../components/TablePage.vue'
import { pharmacyApi } from '../../api/pharmacy'
import pharmacyPhoto from '../../assets/illustrations/pharmacy.webp'
import { useStaffBadgesStore } from '../../store/staffBadges'

const route = useRoute()
const tableRef = ref()
const drawerVisible = ref(false)
const detail = ref(null)
const loadingDetail = ref(false)
const dispensing = ref(false)
const now = ref(new Date())
const staffBadges = useStaffBadgesStore()
let clockTimer

const STATUS = {
  1: { text: '待缴费', tone: 'pending' },
  2: { text: '待发药', tone: 'active' },
  3: { text: '已发药', tone: 'done' },
  4: { text: '已退药', tone: 'neutral' }
}

const hasShortage = computed(() => (detail.value?.items || []).some((item) => item.shortage))
const conclusion = computed(() => {
  const value = detail.value
  if (!value) return null
  if (hasShortage.value) {
    return { tone: 'risk', title: '存在缺货', text: '可用批次库存不足，需先补充库存后才能发药。' }
  }
  if (value.status === 3) {
    return { tone: 'done', title: '已发药', text: '该处方已完成发药，不能再次操作。' }
  }
  if (value.status === 4) {
    return { tone: 'neutral', title: '已退药', text: '药品已退回原发药批次，不能再次发药。' }
  }
  if (value.status === 2) {
    return { tone: 'ok', title: '可发药', text: '所有药品的可用批次库存均满足本次应发量。' }
  }
  return { tone: 'pending', title: '尚不可发药', text: '处方尚未完成缴费，请等待收费完成。' }
})

function fetchData(params) {
  return pharmacyApi.dispensePage(params)
}

function waitingText(value) {
  const time = new Date(value).getTime()
  if (!Number.isFinite(time)) return '等待时长待刷新'
  const minutes = Math.max(0, Math.floor((now.value.getTime() - time) / 60000))
  if (minutes < 1) return '不到 1 分钟'
  if (minutes < 60) return `${minutes} 分钟`
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  return rest ? `${hours} 小时 ${rest} 分钟` : `${hours} 小时`
}

async function openDetail(row) {
  drawerVisible.value = true
  loadingDetail.value = true
  detail.value = null
  try {
    detail.value = await pharmacyApi.dispenseDetail(row.presId)
  } finally {
    loadingDetail.value = false
  }
}

async function doDispense() {
  if (!detail.value || hasShortage.value) return
  const confirm = await ElMessageBox.confirm(
    `确认发药：${detail.value.patientName} / ${detail.value.presNo}？退药时药品将按本次发药批次回补。`,
    '发药确认',
    { type: 'warning' }
  ).catch(() => false)
  if (!confirm) return
  dispensing.value = true
  try {
    const result = await pharmacyApi.dispense(detail.value.presId)
    ElMessage.success(`发药成功：${result.presNo}，共 ${result.itemCount} 种药品`)
    drawerVisible.value = false
    detail.value = null
    await Promise.all([
      tableRef.value?.load(),
      staffBadges.loadBadges({ force: true, withOldest: true })
    ])
  } finally {
    dispensing.value = false
  }
}

onMounted(() => {
  clockTimer = window.setInterval(() => {
    now.value = new Date()
  }, 60000)
})

onBeforeUnmount(() => {
  window.clearInterval(clockTimer)
})
</script>

<template>
  <div class="dispense-page">
  <div class="dispense-banner">
    <img :src="pharmacyPhoto" alt="药房取药服务插画" width="1600" height="900" loading="lazy" decoding="async" />
    <strong>发药队列</strong>
  </div>
  <TablePage
    ref="tableRef"
    :fetch="fetchData"
    :initial-query="{ status: Number(route.query.status) || undefined, date: route.query.date || undefined }"
    :show-status="false"
    keyword-placeholder="处方号 / 患者姓名"
    empty-title="暂无待发药处方"
    empty-description="患者完成缴费后，处方会按顺序进入发药队列。"
  >
    <template #search="{ query }">
      <el-form-item>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 150px">
          <el-option label="待发药" :value="2" />
          <el-option label="已发药" :value="3" />
          <el-option label="已退药" :value="4" />
        </el-select>
      </el-form-item>
    </template>

    <template #default="{ rows, loading }">
      <el-table v-loading="loading" :data="rows">
        <el-table-column label="患者与药品" min-width="220">
          <template #default="{ row }">
            <div class="primary-cell">
              <strong>{{ row.patientName || '姓名待确认' }}</strong>
              <span>{{ row.itemCount }} 种药品</span>
            </div>
            <small>开方医生 {{ row.doctorName || '待确认' }} · {{ row.diagnosis || '诊断待补充' }}</small>
          </template>
        </el-table-column>
        <el-table-column label="等待与开方" min-width="190">
          <template #default="{ row }">
            <strong class="secondary-strong">已等待 {{ waitingText(row.createTime) }}</strong>
            <small>{{ row.presNo }} · {{ row.createTime }}</small>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="110" align="right">
          <template #default="{ row }">
            <strong class="amount">¥{{ Number(row.totalAmount || 0).toFixed(2) }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="状态与风险" min-width="180">
          <template #default="{ row }">
            <div class="risk-line">
              <span class="status-pill" :class="`tone-${STATUS[row.status]?.tone || 'neutral'}`">
                {{ STATUS[row.status]?.text || '状态待确认' }}
              </span>
              <span v-if="row.shortage" class="risk-pill shortage">缺货</span>
              <span v-if="row.nearExpiry" class="risk-pill expiry">近效期</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="142" fixed="right" align="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 2"
              v-permission="'pharmacy:dispense'"
              type="primary"
              class="core-action"
              @click="openDetail(row)"
            >
              核对并发药
            </el-button>
            <el-button v-else-if="row.status === 3 || row.status === 4" text @click="openDetail(row)">
              查看记录
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </TablePage>

  <el-drawer v-model="drawerVisible" title="核对并发药" size="760px" class="dispense-drawer">
    <div v-loading="loadingDetail" class="drawer-content">
      <template v-if="detail">
        <section class="conclusion-bar" :class="`tone-${conclusion.tone}`">
          <div>
            <strong>{{ conclusion.title }}</strong>
            <span>{{ conclusion.text }}</span>
          </div>
          <span>¥{{ Number(detail.totalAmount || 0).toFixed(2) }}</span>
        </section>

        <section class="drawer-patient">
          <div class="patient-title">
            <strong>{{ detail.patientName }}</strong>
            <span>{{ detail.patientGender === 1 ? '男' : detail.patientGender === 2 ? '女' : '性别待确认' }}</span>
          </div>
          <p>{{ detail.deptName }} · {{ detail.doctorName }} · {{ detail.diagnosis || '诊断待补充' }}</p>
          <div v-if="detail.allergyHistory" class="allergy-risk" role="alert">
            <strong>过敏史</strong>
            <span>{{ detail.allergyHistory }}</span>
          </div>
          <p class="secondary-meta">
            {{ detail.presNo }} · 就诊人联系电话 {{ detail.patientPhone || '未填写' }} · {{ detail.advice || '无医嘱' }}
          </p>
        </section>

        <h3 class="items-title">药品明细</h3>
        <el-table :data="detail.items">
          <el-table-column label="药品" min-width="190">
            <template #default="{ row }">
              <strong class="medicine-name">{{ row.medicineName }}</strong>
              <small>{{ row.spec || '规格待确认' }}</small>
            </template>
          </el-table-column>
          <el-table-column label="应发" width="86" align="right">
            <template #default="{ row }"><strong class="stock-number">{{ row.quantity }}</strong></template>
          </el-table-column>
          <el-table-column label="可用库存" width="104" align="right">
            <template #default="{ row }">
              <strong class="stock-number" :class="{ danger: row.shortage }">{{ row.availableQuantity }}</strong>
            </template>
          </el-table-column>
          <el-table-column label="校验" width="90">
            <template #default="{ row }">
              <span class="check-pill" :class="row.shortage ? 'is-danger' : 'is-ok'">
                {{ row.shortage ? '库存不足' : '可发' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="单价 / 小计" min-width="112" align="right">
            <template #default="{ row }">
              <span class="price-stack">¥{{ Number(row.unitPrice).toFixed(2) }}</span>
              <small>小计 ¥{{ Number(row.subtotal).toFixed(2) }}</small>
            </template>
          </el-table-column>
        </el-table>

        <div class="drawer-footer">
          <div>
            <strong>本次共 {{ detail.items.length }} 种药品</strong>
            <span v-if="hasShortage" class="disabled-reason">存在缺货药品，请先补充可用批次库存。</span>
            <span v-else-if="detail.status === 3 || detail.status === 4" class="disabled-reason">
              当前处方已完成流程，不能重复发药。
            </span>
            <span v-else>发药后将按近效期优先扣减批次库存。</span>
          </div>
          <div class="footer-actions">
            <el-button @click="drawerVisible = false">关闭</el-button>
            <el-button
              v-permission="'pharmacy:dispense'"
              type="primary"
              class="core-action"
              :loading="dispensing"
              :disabled="detail.status !== 2 || hasShortage"
              @click="doDispense"
            >
              确认发药
            </el-button>
          </div>
        </div>
      </template>
    </div>
  </el-drawer>
  </div>
</template>

<style scoped>
.dispense-page { display:grid; gap:12px; }
.dispense-banner { position:relative; height:132px; overflow:hidden; border-radius:var(--radius-card); border:1px solid var(--line); }
.dispense-banner img { width:100%; height:100%; object-fit:cover; object-position:center 45%; }
.dispense-banner strong { position:absolute; left:20px; bottom:18px; padding:6px 10px; color:#fff; background:rgba(7,39,91,.8); border-radius:999px; font-size:14px; }
@media(max-width:680px){.dispense-banner{height:100px}}
.primary-cell,
.patient-title {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 5px 8px;
}

.primary-cell strong,
.secondary-strong {
  color: var(--ink-primary);
  font-weight: 680;
}

.primary-cell span,
.primary-cell + small,
.secondary-strong + small,
.patient-title span,
.secondary-meta {
  color: var(--ink-secondary);
  font-size: 13px;
}

.primary-cell + small,
.secondary-strong + small {
  display: block;
  margin-top: 3px;
}

.amount {
  color: var(--ink-primary);
  font-variant-numeric: tabular-nums;
  font-weight: 700;
}

.risk-line {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.status-pill,
.risk-pill,
.check-pill {
  display: inline-flex;
  padding: 3px 8px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 650;
}

.tone-pending {
  color: #8e4a25;
  background: #eef4fb;
}

.tone-active {
  color: var(--accent);
  background: var(--bg-accent-soft);
}

.tone-done,
.is-ok {
  color: #12633f;
  background: #e6f2eb;
}

.tone-neutral {
  color: var(--ink-secondary);
  background: var(--bg-subtle);
}

.risk-pill.shortage,
.is-danger {
  color: #a52e25;
  background: #fbecea;
}

.risk-pill.expiry {
  color: #8e4a25;
  background: #eef4fb;
}

.drawer-content {
  min-height: 420px;
  padding-bottom: 92px;
}

.conclusion-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 16px;
  border: 1px solid var(--line-hairline);
  border-radius: 12px;
  background: var(--bg-subtle);
}

.conclusion-bar div {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.conclusion-bar strong {
  font-size: 17px;
}

.conclusion-bar span {
  color: var(--ink-secondary);
  font-size: 13px;
}

.conclusion-bar > span {
  color: var(--ink-primary);
  font-size: 18px;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
}

.conclusion-bar.tone-risk {
  color: #9d2e25;
  background: #fbecea;
  border-color: #e8b9b3;
}

.conclusion-bar.tone-ok {
  color: #12633f;
  background: #e9f4ee;
  border-color: #b9d9c7;
}

.conclusion-bar.tone-done {
  color: #12633f;
  background: #edf6f1;
}

.drawer-patient {
  margin-top: 16px;
  padding: 16px;
  border: 1px solid var(--line-hairline);
  border-radius: 12px;
}

.patient-title strong {
  color: var(--ink-primary);
  font-size: 20px;
}

.drawer-patient > p {
  margin: 6px 0 0;
  color: var(--ink-secondary);
  font-size: 14px;
}

.allergy-risk {
  display: flex;
  gap: 10px;
  margin-top: 12px;
  padding: 10px 12px;
  color: #9d2e25;
  background: #fbecea;
  border: 1px solid #e8b9b3;
  border-radius: 9px;
  font-size: 14px;
}

.secondary-meta {
  overflow-wrap: anywhere;
}

.items-title {
  margin: 20px 0 8px;
  color: var(--ink-primary);
  font-size: 16px;
}

.medicine-name,
.stock-number {
  color: var(--ink-primary);
  font-size: 15px;
  font-weight: 700;
}

.medicine-name + small,
.price-stack + small {
  display: block;
  margin-top: 3px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.stock-number {
  font-variant-numeric: tabular-nums;
  font-size: 18px;
}

.stock-number.danger {
  color: #b9382c;
}

.price-stack {
  color: var(--ink-secondary);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.drawer-footer {
  position: sticky;
  z-index: 6;
  bottom: -20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin: 20px -20px -20px;
  padding: 14px 20px;
  background: rgba(255, 255, 255, 0.97);
  border-top: 1px solid var(--line-strong);
  box-shadow: 0 -8px 18px rgba(11, 61, 145, 0.06);
  backdrop-filter: blur(10px);
}

.drawer-footer > div:first-child {
  display: flex;
  flex-direction: column;
  gap: 3px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.drawer-footer strong {
  color: var(--ink-primary);
  font-size: 14px;
}

.disabled-reason {
  color: #a52e25;
}

.footer-actions {
  display: flex;
  flex: 0 0 auto;
  gap: 8px;
}

@media (max-width: 760px) {
  .drawer-footer {
    align-items: stretch;
    flex-direction: column;
  }

  .footer-actions {
    display: grid;
    grid-template-columns: 1fr 1.4fr;
  }

  .footer-actions :deep(.el-button) {
    width: 100%;
    min-height: 44px;
    margin-left: 0;
  }
}
</style>
