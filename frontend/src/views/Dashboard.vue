<template>
  <div>
    <!-- Row 1: Type counts -->
    <el-row :gutter="16" style="margin-bottom: 16px">
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="爆品" :value="dashboard.summary.hotCount || 0">
            <template #suffix>
              <router-link to="/hot" style="font-size: 12px">查看</router-link>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="预爆品" :value="dashboard.summary.risingCount || 0">
            <template #suffix>
              <router-link to="/rising" style="font-size: 12px">查看</router-link>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="蓝海" :value="dashboard.summary.blueoceanCount || 0">
            <template #suffix>
              <router-link to="/blueocean" style="font-size: 12px">查看</router-link>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="观望" :value="dashboard.summary.watchCount || 0">
            <template #suffix>
              <router-link to="/watch" style="font-size: 12px">查看</router-link>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="避坑" :value="dashboard.summary.avoidCount || 0">
            <template #suffix>
              <router-link to="/avoid" style="font-size: 12px">查看</router-link>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="智能推荐" :value="dashboard.summary.recommendCount || 0">
            <template #suffix>
              <router-link to="/recommend" style="font-size: 12px">查看</router-link>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
    </el-row>

    <!-- Row 2: Recommend level distribution -->
    <el-row :gutter="16" style="margin-bottom: 16px">
      <el-col :span="6">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="A级 强烈推荐" :value="dashboard.summary.levelACount || 0">
            <template #prefix><span style="color: #67C23A; font-weight: bold">A</span></template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="B级 推荐" :value="dashboard.summary.levelBCount || 0">
            <template #prefix><span style="color: #409EFF; font-weight: bold">B</span></template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="C级 观察" :value="dashboard.summary.levelCCount || 0">
            <template #prefix><span style="color: #E6A23C; font-weight: bold">C</span></template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="D级 不推荐" :value="dashboard.summary.levelDCount || 0">
            <template #prefix><span style="color: #909399; font-weight: bold">D</span></template>
          </el-statistic>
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

  const typeData = {}
  dashboard.trend.forEach(s => {
    const time = s.calculatedAt?.slice(11, 16)
    if (!typeData[time]) typeData[time] = {}
    if (!typeData[time][s.productType]) typeData[time][s.productType] = []
    typeData[time][s.productType].push(s.totalScore)
  })

  const times = Object.keys(typeData).sort()
  const types = ['hot', 'rising', 'blueocean']
  const typeNames = { hot: '爆品', rising: '预爆品', blueocean: '蓝海' }
  const typeColors = { hot: '#F56C6C', rising: '#E6A23C', blueocean: '#409EFF' }

  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: Object.values(typeNames) },
    xAxis: { type: 'category', data: times },
    yAxis: { type: 'value' },
    series: types.map(t => ({
      name: typeNames[t],
      type: 'line',
      data: times.map(time => {
        const vals = typeData[time]?.[t]
        return vals ? Math.round(vals.reduce((a, b) => a + b, 0) / vals.length * 100) / 100 : null
      }),
      smooth: true,
      itemStyle: { color: typeColors[t] },
      connectNulls: true,
    }))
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
