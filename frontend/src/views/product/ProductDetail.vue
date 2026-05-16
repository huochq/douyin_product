<template>
  <div v-loading="loading">
    <el-page-header @back="$router.back()" style="margin-bottom: 20px">
      <template #content>商品详情</template>
    </el-page-header>

    <template v-if="detail">
      <!-- 基本信息 + 评分 -->
      <el-row :gutter="20" style="margin-bottom: 20px">
        <el-col :span="16">
          <el-card>
            <template #header>基本信息</template>
            <el-descriptions :column="2" border>
              <el-descriptions-item label="商品名称">{{ detail.product.title }}</el-descriptions-item>
              <el-descriptions-item label="价格">¥{{ detail.product.price }}</el-descriptions-item>
              <el-descriptions-item label="佣金比例">{{ detail.product.commissionRate }}%</el-descriptions-item>
              <el-descriptions-item label="来源">{{ detail.product.source }}</el-descriptions-item>
              <el-descriptions-item label="来源ID">{{ detail.product.sourceId }}</el-descriptions-item>
            </el-descriptions>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card>
            <template #header>评分信息</template>
            <div v-if="detail.score" style="text-align: center">
              <el-progress type="dashboard" :percentage="Number(detail.score.totalScore)" :width="120"
                :color="scoreColor">
                <template #default="{ percentage }">
                  <span style="font-size: 24px; font-weight: bold">{{ percentage }}</span>
                </template>
              </el-progress>
              <div style="margin-top: 12px">
                <el-tag :type="typeTagMap[detail.score.productType] || 'info'" size="large">
                  {{ typeLabelMap[detail.score.productType] || detail.score.productType }}
                </el-tag>
              </div>
              <el-descriptions :column="1" style="margin-top: 12px" size="small" border>
                <el-descriptions-item label="销量增速">{{ detail.score.scoreDetail?.salesScore ?? '-' }}</el-descriptions-item>
                <el-descriptions-item label="转化率">{{ detail.score.scoreDetail?.conversionScore ?? '-' }}</el-descriptions-item>
                <el-descriptions-item label="佣金">{{ detail.score.scoreDetail?.commissionScore ?? '-' }}</el-descriptions-item>
                <el-descriptions-item label="竞争热度">{{ detail.score.scoreDetail?.competitionScore ?? '-' }}</el-descriptions-item>
              </el-descriptions>
            </div>
            <el-empty v-else description="暂无评分数据" />
          </el-card>
        </el-col>
      </el-row>

      <!-- 指标趋势图 -->
      <el-card style="margin-bottom: 20px">
        <template #header>指标趋势</template>
        <div v-if="metrics.length" ref="chartRef" style="height: 350px"></div>
        <el-empty v-else description="暂无指标数据" />
      </el-card>

      <!-- 关联视频 -->
      <el-card>
        <template #header>关联视频</template>
        <el-table v-if="videos.length" :data="videos" stripe>
          <el-table-column prop="authorName" label="作者" width="120" />
          <el-table-column prop="videoId" label="视频ID" width="200" />
          <el-table-column label="链接">
            <template #default="{ row }">
              <a :href="row.videoUrl" target="_blank">{{ row.videoUrl }}</a>
            </template>
          </el-table-column>
          <el-table-column prop="likes" label="点赞" width="80" />
          <el-table-column prop="comments" label="评论" width="80" />
          <el-table-column prop="shares" label="分享" width="80" />
          <el-table-column prop="publishedAt" label="发布时间" width="170" />
        </el-table>
        <el-empty v-else description="暂无关联视频" />
      </el-card>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, watch, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import { getProductDetail, getProductVideos, getProductMetrics } from '../../api'
import * as echarts from 'echarts'

const route = useRoute()
const loading = ref(false)
const detail = ref(null)
const metrics = ref([])
const videos = ref([])
const chartRef = ref(null)
let chart = null

const typeLabelMap = { hot: '爆品', rising: '预爆品', blueocean: '蓝海', low: '低分' }
const typeTagMap = { hot: 'danger', rising: 'warning', blueocean: '', low: 'info' }

const scoreColor = computed(() => {
  const s = detail.value?.score?.totalScore ?? 0
  if (s >= 80) return '#f56c6c'
  if (s >= 60) return '#e6a23c'
  return '#409eff'
})

async function loadData(id) {
  loading.value = true
  try {
    const [detailRes, videosRes, metricsRes] = await Promise.all([
      getProductDetail(id),
      getProductVideos(id),
      getProductMetrics(id),
    ])
    detail.value = detailRes.data
    videos.value = videosRes.data
    metrics.value = metricsRes.data
    await nextTick()
    renderChart()
  } finally {
    loading.value = false
  }
}

function renderChart() {
  if (!metrics.value.length || !chartRef.value) return
  if (!chart) {
    chart = echarts.init(chartRef.value)
  }
  const times = metrics.value.map(m => m.snapshotTime?.slice(0, 16)?.replace('T', ' '))
  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['销量', '转化率(%)', '竞争分'] },
    xAxis: { type: 'category', data: times },
    yAxis: { type: 'value' },
    series: [
      { name: '销量', type: 'line', data: metrics.value.map(m => m.salesCount), smooth: true },
      { name: '转化率(%)', type: 'line', data: metrics.value.map(m => m.conversionRate), smooth: true },
      { name: '竞争分', type: 'line', data: metrics.value.map(m => m.competitionScore), smooth: true },
    ],
    grid: { left: 60, right: 30, bottom: 30, top: 40 },
  })
}

onMounted(() => loadData(route.params.id))
onUnmounted(() => chart?.dispose())

watch(() => route.params.id, (newId) => {
  if (newId) loadData(newId)
})
</script>
