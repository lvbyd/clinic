<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { reportApi } from '../../api/report'
import { formatTimeSlot } from '../../utils/schedule'
import AppEmptyState from '../../components/AppEmptyState.vue'

const overview = ref({ todayVisits: 0, todayCharges: 0, todayRevenue: 0, pendingCharge: 0, pendingDispense: 0 })
const loading = ref(true)
const loadFailed = ref(false)
const visitRef = ref()
const revenueRef = ref()
const deptRef = ref()
const medicineRef = ref()
const slotRef = ref()
const satisfaction = ref([])
const visitRows = ref([])
const revenueRows = ref([])
const deptRows = ref([])
const medicineRows = ref([])
const slotRows = ref([])

const charts = []
const visitHasData = computed(() => visitRows.value.some(item => Number(item.value || 0) > 0))
const revenueHasData = computed(() => revenueRows.value.some(item => Number(item.value || 0) > 0))
const deptHasData = computed(() => deptRows.value.some(item => Number(item.value || 0) > 0))
const medicineHasData = computed(() => medicineRows.value.some(item => Number(item.value || 0) > 0))
const slotHasData = computed(() => slotRows.value.some(item => Number(item.value || 0) > 0))

const AXIS_COLOR = '#4c5d60'
const SPLIT_COLOR = '#e2e7e5'

const coreConclusion = computed(() => {
  const pendingCharge = Number(overview.value.pendingCharge || 0)
  const pendingDispense = Number(overview.value.pendingDispense || 0)
  if (pendingCharge >= pendingDispense && pendingCharge > 0) {
    return `当前优先处理待收费处方：${pendingCharge} 张`
  }
  if (pendingDispense > 0) return `当前优先处理待发药处方：${pendingDispense} 张`
  return '当前没有待收费或待发药积压'
})

const coreDetail = computed(() => {
  return `今日号源挂号（含退号/退费）${overview.value.todayVisits} 笔 · 已收费 ${overview.value.todayCharges} 笔 · 收入 ¥${Number(overview.value.todayRevenue || 0).toFixed(2)}`
})

function init(el, option) {
  if (!el) {
    return null
  }
  const chart = echarts.init(el)
  chart.setOption(option, true)
  charts.push(chart)
  return chart
}

function disposeCharts() {
  charts.splice(0).forEach(chart => chart.dispose())
}

function lineOption(labels, values, name) {
  return {
    tooltip: { trigger: 'axis' },
    grid: { left: 40, right: 20, top: 30, bottom: 30 },
    xAxis: {
      type: 'category',
      data: labels,
      axisLine: { lineStyle: { color: SPLIT_COLOR } },
      axisLabel: { color: AXIS_COLOR }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: SPLIT_COLOR } },
      axisLabel: { color: AXIS_COLOR }
    },
    series: [
      {
        name,
        type: 'line',
        smooth: true,
        symbolSize: 6,
        data: values,
        itemStyle: { color: '#1677ff' },
        areaStyle: { color: 'rgba(15,118,110,0.1)' }
      }
    ]
  }
}

function barOption(labels, values, name, money = false) {
  return {
    tooltip: {
      trigger: 'axis',
      valueFormatter: (v) => (money ? `¥${Number(v).toFixed(2)}` : v)
    },
    grid: { left: 50, right: 20, top: 30, bottom: 30 },
    xAxis: {
      type: 'category',
      data: labels,
      axisLine: { lineStyle: { color: SPLIT_COLOR } },
      axisLabel: { color: AXIS_COLOR }
    },
    yAxis: {
      type: 'value',
      minInterval: money ? 0 : 1,
      splitLine: { lineStyle: { color: SPLIT_COLOR } },
      axisLabel: { color: AXIS_COLOR, formatter: money ? (v) => `¥${v}` : '{value}' }
    },
    series: [
      {
        name,
        type: 'bar',
        barMaxWidth: 36,
        data: values,
        itemStyle: { color: '#1677ff', borderRadius: [4, 4, 0, 0] }
      }
    ]
  }
}

function pieOption(data) {
  return {
    tooltip: { trigger: 'item', formatter: '{b}：{c}（{d}%）' },
    legend: { bottom: 0, textStyle: { color: AXIS_COLOR } },
    series: [
      {
        type: 'pie',
        radius: ['42%', '66%'],
        center: ['50%', '45%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: '#fff', borderWidth: 2 },
        label: { formatter: '{b}\n{c}' },
        data
      }
    ]
  }
}

function hBarOption(data) {
  return {
    tooltip: { trigger: 'axis' },
    grid: { left: 110, right: 30, top: 20, bottom: 24 },
    xAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: SPLIT_COLOR } },
      axisLabel: { color: AXIS_COLOR }
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: data.map((d) => d.label),
      axisLine: { lineStyle: { color: SPLIT_COLOR } },
      axisLabel: { color: AXIS_COLOR }
    },
    series: [
      {
        type: 'bar',
        barMaxWidth: 18,
        data: data.map((d) => d.value),
        itemStyle: { color: '#1677ff', borderRadius: [0, 4, 4, 0] }
      }
    ]
  }
}

async function loadAll() {
  loading.value = true
  loadFailed.value = false
  try {
    const [ov, visits, revenue, dept, medicine, slot, satisfactionRows] = await Promise.all([
      reportApi.overview(),
      reportApi.visitTrend(7),
      reportApi.revenue(7),
      reportApi.dept(30),
      reportApi.medicineTop(30, 10),
      reportApi.slotHeat(7),
      reportApi.satisfaction()
    ])
    overview.value = ov || overview.value
    satisfaction.value = satisfactionRows || []
    visitRows.value = Array.isArray(visits) ? visits : []
    revenueRows.value = Array.isArray(revenue) ? revenue : []
    deptRows.value = Array.isArray(dept) ? dept : []
    medicineRows.value = Array.isArray(medicine) ? medicine : []
    slotRows.value = Array.isArray(slot) ? slot : []
  } catch {
    loadFailed.value = true
  } finally {
    loading.value = false
  }
  await nextTick()
  renderCharts()
}

function renderCharts() {
  disposeCharts()
  if (visitHasData.value) {
    init(visitRef.value, lineOption(
      visitRows.value.map(item => item.label),
      visitRows.value.map(item => Number(item.value || 0)),
      '挂号量'
    ))
  }
  if (revenueHasData.value) {
    init(revenueRef.value, barOption(
      revenueRows.value.map(item => item.label),
      revenueRows.value.map(item => Number(item.value || 0)),
      '收入', true
    ))
  }
  if (deptHasData.value) {
    init(deptRef.value, pieOption(deptRows.value.map(item => ({
      name: item.label,
      value: Number(item.value || 0)
    }))))
  }
  if (medicineHasData.value) init(medicineRef.value, hBarOption(medicineRows.value))
  if (slotHasData.value) {
    init(slotRef.value, barOption(
      slotRows.value.map(item => formatTimeSlot(item.label) || '时段待确认'),
      slotRows.value.map(item => Number(item.value || 0)),
      '挂号量'
    ))
  }
}

function resize() {
  charts.forEach((chart) => chart.resize())
}

onMounted(async () => {
  await loadAll()
  window.addEventListener('resize', resize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  disposeCharts()
})
</script>

<template>
  <el-skeleton v-if="loading" :rows="8" animated />
  <AppEmptyState v-else-if="loadFailed" title="统计数据加载失败">
    <el-button @click="loadAll">重试</el-button>
  </AppEmptyState>
  <div v-else>
    <section class="conclusion">
      <span>当前结论</span>
      <strong>{{ coreConclusion }}</strong>
      <p>{{ coreDetail }}</p>
    </section>

    <div class="grid">
      <el-card shadow="never">
        <template #header>门诊量趋势（近 7 天）</template>
        <div v-if="visitHasData" ref="visitRef" class="chart"></div>
        <AppEmptyState v-else compact title="近 7 天暂无就诊量" description="产生挂号或就诊记录后，这里会显示每日趋势。" />
      </el-card>
      <el-card shadow="never">
        <template #header>收入趋势（近 7 天）</template>
        <div v-if="revenueHasData" ref="revenueRef" class="chart"></div>
        <AppEmptyState v-else compact title="近 7 天暂无收入" description="完成缴费后，这里会显示每日收入趋势。" />
      </el-card>
      <el-card shadow="never">
        <template #header>科室分布（近 30 天）</template>
        <div v-if="deptHasData" ref="deptRef" class="chart"></div>
        <AppEmptyState v-else compact title="近 30 天暂无科室挂号量" description="产生挂号记录后，这里会显示科室分布。" />
      </el-card>
      <el-card shadow="never">
        <template #header>药品净消耗 Top 10（近 30 天，发药减退药）</template>
        <div v-if="medicineHasData" ref="medicineRef" class="chart"></div>
        <AppEmptyState v-else compact title="近 30 天暂无药品净消耗" description="发药或退药后会在这里形成排行。" />
      </el-card>
    </div>

    <el-card shadow="never" style="margin-top: 12px">
      <template #header>时段热度（近 7 天挂号量）</template>
      <div v-if="slotHasData" ref="slotRef" class="chart short"></div>
      <AppEmptyState v-else compact title="近 7 天暂无挂号时段数据" description="产生挂号后可按小时查看时段热度。" />
    </el-card>
    <el-card shadow="never" style="margin-top: 12px">
      <template #header>科室满意度排行</template>
      <el-table :data="satisfaction" empty-text="暂无匿名评价">
        <el-table-column type="index" label="排名" width="80" />
        <el-table-column prop="deptName" label="科室" />
        <el-table-column prop="evaluations" label="评价数" width="120" />
        <el-table-column label="平均满意度" width="160">
          <template #default="{ row }">{{ Number(row.satisfaction || 0).toFixed(2) }} / 5</template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.conclusion {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 12px;
  padding: 18px 20px;
  background: var(--bg-surface);
  border: 1px solid var(--line-hairline);
  border-radius: 14px;
}

.conclusion > span {
  flex: 0 0 auto;
  padding: 4px 8px;
  color: var(--accent);
  background: var(--bg-accent-soft);
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
}

.conclusion strong {
  color: var(--ink-primary);
  font-size: 20px;
}

.conclusion p {
  margin: 0 0 0 auto;
  color: var(--ink-secondary);
  font-size: 13px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.chart {
  height: 280px;
}

.chart.short {
  height: 220px;
}

@media (max-width: 1200px) {
  .grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 760px) {
  .conclusion {
    align-items: flex-start;
    flex-direction: column;
  }

  .conclusion p {
    margin-left: 0;
  }
}
</style>
