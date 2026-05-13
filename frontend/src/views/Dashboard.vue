<template>
  <div>
    <el-row :gutter="20" style="margin-bottom: 20px">
      <el-col :span="8">
        <el-card shadow="hover">
          <el-statistic title="爆品总数" :value="dashboard.summary.hotCount || 0" />
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover">
          <el-statistic title="预爆品总数" :value="dashboard.summary.risingCount || 0" />
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover">
          <el-statistic title="蓝海商品总数" :value="dashboard.summary.blueoceanCount || 0" />
        </el-card>
      </el-col>
    </el-row>

    <el-card style="margin-bottom: 20px">
      <template #header>近24小时趋势</template>
      <div ref="chartRef" style="height: 350px"></div>
    </el-card>

    <el-card v-if="dashboard.summary.lastCollectStatus">
      <template #header>采集状态</template>
      <p>最近采集时间：{{ dashboard.summary.lastCollectTime }}</p>
      <el-tag :type="dashboard.summary.lastCollectStatus === 'success' ? 'success' : 'danger'">
        {{ dashboard.summary.lastCollectStatus === 'success' ? '采集成功' : '采集失败' }}
      </el-tag>
    </el-card>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { useDashboardStore } from '../stores'
import * as echarts from 'echarts'

const dashboard = useDashboardStore()
const chartRef = ref(null)
let chart = null
let timer = null

async function refresh() {
  await dashboard.fetchSummary()
  await dashboard.fetchTrend()
  renderChart()
}

function renderChart() {
  if (!chart) {
    chart = echarts.init(chartRef.value)
  }
  const hotData = []
  const risingData = []
  const times = [...new Set(dashboard.trend.map(s => s.calculatedAt?.slice(11, 16)))]

  dashboard.trend.forEach(s => {
    if (s.productType === 'hot') hotData.push(s.totalScore)
    if (s.productType === 'rising') risingData.push(s.totalScore)
  })

  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['爆品', '预爆品'] },
    xAxis: { type: 'category', data: times },
    yAxis: { type: 'value' },
    series: [
      { name: '爆品', type: 'line', data: hotData, smooth: true },
      { name: '预爆品', type: 'line', data: risingData, smooth: true },
    ]
  })
}

onMounted(() => {
  refresh()
  timer = setInterval(refresh, 60000)
})

onUnmounted(() => {
  clearInterval(timer)
  chart?.dispose()
})
</script>
