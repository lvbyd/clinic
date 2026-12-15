<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { reportApi } from '../../api/report'

echarts.use([BarChart, LineChart, PieChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer])

const overview = ref({ todayVisits: 0, todayCharges: 0, todayRevenue: 0, pendingCharge: 0, pendingDispense: 0 })
const visitRef = ref()
const revenueRef = ref()
const deptRef = ref()
const medicineRef = ref()
const slotRef = ref()

const charts = []

const AXIS_COLOR = '#909399'
const SPLIT_COLOR = '#ebeef5'

function init(el, option) {
  if (!el) {
    return null
  }
  const chart = echarts.init(el)
  chart.setOption(option)
  charts.push(chart)
  return chart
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
        itemStyle: { color: '#409eff' },
        areaStyle: { color: 'rgba(64,158,255,0.12)' }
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
        itemStyle: { color: '#67c23a', borderRadius: [4, 4, 0, 0] }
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
        itemStyle: { color: '#e6a23c', borderRadius: [0, 4, 4, 0] }
      }
    ]
  }
}

async function loadAll() {
  const [ov, visits, revenue, dept, medicine, slot] = await Promise.all([
    reportApi.overview(),
    reportApi.visitTrend(7),
    reportApi.revenue(7),
    reportApi.dept(30),
    reportApi.medicineTop(30, 10),
    reportApi.slotHeat(7)
  ])
  overview.value = ov || overview.value

  init(visitRef.value, lineOption(visits.map((i) => i.label), visits.map((i) => i.value), '挂号量'))
  init(
    revenueRef.value,
    barOption(revenue.map((i) => i.label), revenue.map((i) => Number(i.value)), '收入', true)
  )
  init(
    deptRef.value,
    pieOption(dept.map((i) => ({ name: i.label, value: i.value })))
  )
  init(medicineRef.value, hBarOption(medicine))
  init(slotRef.value, barOption(slot.map((i) => i.label), slot.map((i) => i.value), '挂号量'))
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
  charts.forEach((chart) => chart.dispose())
})
</script>

<template>
  <div>
    <div class="overview">
      <el-card shadow="never" class="stat">
        <div class="label">今日挂号</div>
        <div class="value">{{ overview.todayVisits }}</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="label">今日收费笔数</div>
        <div class="value">{{ overview.todayCharges }}</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="label">今日收入</div>
        <div class="value money">¥{{ Number(overview.todayRevenue || 0).toFixed(2) }}</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="label">待收费处方</div>
        <div class="value">{{ overview.pendingCharge }}</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="label">待发药处方</div>
        <div class="value">{{ overview.pendingDispense }}</div>
      </el-card>
    </div>

    <div class="grid">
      <el-card shadow="never">
        <template #header>门诊量趋势（近 7 天）</template>
        <div ref="visitRef" class="chart"></div>
      </el-card>
      <el-card shadow="never">
        <template #header>收入趋势（近 7 天）</template>
        <div ref="revenueRef" class="chart"></div>
      </el-card>
      <el-card shadow="never">
        <template #header>科室分布（近 30 天）</template>
        <div ref="deptRef" class="chart"></div>
      </el-card>
      <el-card shadow="never">
        <template #header>药品净消耗 Top 10（近 30 天，发药减退药）</template>
        <div ref="medicineRef" class="chart"></div>
      </el-card>
    </div>

    <el-card shadow="never" style="margin-top: 12px">
      <template #header>时段热度（近 7 天挂号量）</template>
      <div ref="slotRef" class="chart short"></div>
    </el-card>
  </div>
</template>

<style scoped>
.overview {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 12px;
}

.stat .label {
  font-size: 13px;
  color: #909399;
}

.stat .value {
  margin-top: 6px;
  font-size: 22px;
  font-weight: 600;
}

.money {
  color: #f56c6c;
  font-weight: 600;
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
  .overview {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
