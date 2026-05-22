<template>
  <div v-loading="loading">
    <el-page-header @back="$router.back()" style="margin-bottom: 20px">
      <template #content>商品详情</template>
    </el-page-header>

    <template v-if="detail">
      <!-- Action label banner -->
      <el-alert v-if="detail.score?.actionLabel"
        :title="actionBannerTitle"
        :type="actionBannerType"
        :description="actionBannerDesc"
        show-icon
        :closable="false"
        style="margin-bottom: 20px" />

      <!-- 基本信息 + 评分 -->
      <el-row :gutter="20" style="margin-bottom: 20px">
        <el-col :span="16">
          <el-card>
            <template #header>基本信息</template>
            <el-descriptions :column="2" border>
              <el-descriptions-item label="商品名称">{{ detail.product.title }}</el-descriptions-item>
              <el-descriptions-item label="价格">¥{{ detail.product.price }}</el-descriptions-item>
              <el-descriptions-item label="佣金比例">{{ detail.product.commissionRate }}%</el-descriptions-item>
              <el-descriptions-item label="商家评分">{{ detail.product.shopScore ?? '-' }}</el-descriptions-item>
              <el-descriptions-item label="商品评分">{{ detail.product.productRating ?? '-' }}</el-descriptions-item>
              <el-descriptions-item label="退货率">{{ detail.product.returnRate != null ? detail.product.returnRate + '%' : '-' }}</el-descriptions-item>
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
                <el-descriptions-item label="市场热度">{{ parsedDetail.marketHeat ?? '-' }}</el-descriptions-item>
                <el-descriptions-item label="利润空间">{{ parsedDetail.profitPotential ?? '-' }}</el-descriptions-item>
                <el-descriptions-item label="竞争态势">{{ parsedDetail.competitivePosition ?? '-' }}</el-descriptions-item>
                <el-descriptions-item label="内容适配">{{ parsedDetail.contentFit ?? '-' }}</el-descriptions-item>
                <el-descriptions-item label="人群匹配">{{ parsedDetail.audienceMatch ?? '-' }}</el-descriptions-item>
              </el-descriptions>
            </div>
            <el-empty v-else description="暂无评分数据" />
          </el-card>
        </el-col>
      </el-row>

      <!-- Trend + Risk section -->
      <el-row :gutter="20" style="margin-bottom: 20px" v-if="detail.score">
        <el-col :span="12">
          <el-card>
            <template #header>趋势信号</template>
            <div style="text-align: center; padding: 10px 0">
              <el-tag :type="trendTagType" size="large" effect="dark">{{ trendLabel }}</el-tag>
              <p style="margin-top: 10px; color: #909399; font-size: 13px">{{ trendDesc }}</p>
            </div>
          </el-card>
        </el-col>
        <el-col :span="12">
          <el-card>
            <template #header>风险评估</template>
            <div style="padding: 10px 0">
              <el-descriptions :column="2" border size="small">
                <el-descriptions-item label="品质风险">
                  <el-tag :type="riskTagType(parsedRiskDetail.quality)" size="small">{{ riskLabel(parsedRiskDetail.quality) }}</el-tag>
                </el-descriptions-item>
                <el-descriptions-item label="竞争风险">
                  <el-tag :type="riskTagType(parsedRiskDetail.competition)" size="small">{{ riskLabel(parsedRiskDetail.competition) }}</el-tag>
                </el-descriptions-item>
                <el-descriptions-item label="综合风险" :span="2">
                  <el-tag :type="riskTagType(detail.score.riskLevel)" size="small" effect="dark">{{ riskLabel(detail.score.riskLevel) }}</el-tag>
                </el-descriptions-item>
              </el-descriptions>
            </div>
          </el-card>
        </el-col>
      </el-row>

      <!-- Decision Card -->
      <el-row :gutter="20" style="margin-bottom: 20px" v-if="detail.score">
        <el-col :span="8">
          <el-card>
            <template #header>推荐等级</template>
            <div style="text-align: center; padding: 10px 0">
              <div :style="{ fontSize: '48px', fontWeight: 'bold', color: levelColor }">
                {{ detail.score.recommendLevel || 'C' }}
              </div>
              <div style="margin-top: 8px; color: #909399; font-size: 13px">
                {{ levelDesc }}
              </div>
              <el-tag v-if="detail.score.portfolioRole" style="margin-top: 10px" effect="dark" :type="portfolioTagType">
                {{ detail.score.portfolioRole }}
              </el-tag>
            </div>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card>
            <template #header>时机判断</template>
            <div style="text-align: center; padding: 10px 0">
              <el-tag :type="timingTagType" size="large" effect="dark">{{ timingLabel }}</el-tag>
              <p style="margin-top: 10px; color: #606266; font-size: 13px">{{ parsedBrief.timingNote }}</p>
            </div>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card>
            <template #header>内容策略</template>
            <div style="padding: 10px 0">
              <el-descriptions :column="1" size="small" border>
                <el-descriptions-item label="内容类型">{{ parsedBrief.contentStrategy || '-' }}</el-descriptions-item>
                <el-descriptions-item label="推荐角度">{{ parsedBrief.contentAngle || '-' }}</el-descriptions-item>
                <el-descriptions-item label="目标人群">{{ parsedBrief.targetAudience || '-' }}</el-descriptions-item>
              </el-descriptions>
            </div>
          </el-card>
        </el-col>
      </el-row>

      <!-- Action Brief Notes -->
      <el-row :gutter="20" style="margin-bottom: 20px" v-if="detail.score && parsedBrief.riskNote">
        <el-col :span="12">
          <el-card shadow="never">
            <div style="color: #606266; font-size: 13px">
              <strong>风险提示：</strong>{{ parsedBrief.riskNote }}
            </div>
          </el-card>
        </el-col>
        <el-col :span="12">
          <el-card shadow="never">
            <div style="color: #606266; font-size: 13px">
              <strong>竞争分析：</strong>{{ parsedBrief.competitiveNote }}
            </div>
          </el-card>
        </el-col>
      </el-row>

      <el-row style="margin-bottom: 20px" v-if="detail.score && parsedBrief.testSuggestion">
        <el-col :span="24">
          <el-card shadow="never">
            <div style="color: #606266; font-size: 13px">
              <strong>测试建议：</strong>{{ parsedBrief.testSuggestion }}
            </div>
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

const typeLabelMap = { hot: '爆品', rising: '预爆品', blueocean: '蓝海', watch: '观望', avoid: '避坑', low: '低分' }
const typeTagMap = { hot: 'danger', rising: 'warning', blueocean: '', watch: 'info', avoid: 'danger', low: 'info' }

const scoreColor = computed(() => {
  const s = detail.value?.score?.totalScore ?? 0
  if (s >= 80) return '#f56c6c'
  if (s >= 60) return '#e6a23c'
  return '#409eff'
})

const parsedDetail = computed(() => {
  const d = detail.value?.scoreDetail
  if (!d) return {}
  if (typeof d === 'string') {
    try { return JSON.parse(d) } catch { return {} }
  }
  return d
})

const parsedRiskDetail = computed(() => {
  const d = detail.value?.score?.riskDetail
  if (!d) return {}
  if (typeof d === 'string') {
    try { return JSON.parse(d) } catch { return {} }
  }
  return d
})

const parsedBrief = computed(() => {
  const b = detail.value?.score?.actionBrief
  if (!b) return {}
  if (typeof b === 'string') {
    try { return JSON.parse(b) } catch { return {} }
  }
  return b
})

const levelColor = computed(() => {
  const map = { A: '#67C23A', B: '#409EFF', C: '#E6A23C', D: '#909399' }
  return map[detail.value?.score?.recommendLevel] || '#909399'
})

const levelDesc = computed(() => {
  const map = { A: '强烈推荐，马上行动', B: '推荐，值得测试', C: '观察，等信号再加码', D: '不推荐' }
  return map[detail.value?.score?.recommendLevel] || ''
})

const portfolioTagType = computed(() => {
  const map = { '利润款': 'warning', '引流款': 'success', '测试款': '', '品牌款': 'danger' }
  return map[detail.value?.score?.portfolioRole] || 'info'
})

const timingLabel = computed(() => {
  const map = { window_open: '窗口打开', window_closing: '窗口关闭中', stable: '稳定', late: '错过窗口' }
  return map[detail.value?.score?.timingSignal] || '稳定'
})

const timingTagType = computed(() => {
  const map = { window_open: 'success', window_closing: 'warning', stable: '', late: 'info' }
  return map[detail.value?.score?.timingSignal] || 'info'
})

const trendLabel = computed(() => {
  const map = { accelerating: '↑↑ 起量中', sustained: '↑ 持续增长', peaking: '→ 增速见顶', declining: '↓ 衰退中', none: '- 数据不足' }
  return map[detail.value?.score?.trendSignal] || '-'
})

const trendTagType = computed(() => {
  const map = { accelerating: 'danger', sustained: 'success', peaking: 'warning', declining: 'info', none: 'info' }
  return map[detail.value?.score?.trendSignal] || 'info'
})

const trendDesc = computed(() => {
  const map = {
    accelerating: '正在起飞，是跟进窗口期',
    sustained: '稳定增长，可以跟进',
    peaking: '还在涨但放缓，窗口在关闭',
    declining: '进入衰退期，不建议跟进',
    none: '需要更多历史数据来判断趋势'
  }
  return map[detail.value?.score?.trendSignal] || ''
})

const actionBannerTitle = computed(() => detail.value?.score?.actionLabel || '')
const actionBannerType = computed(() => {
  const map = { '立即跟进': 'error', '提前布局': 'warning', '可以测试': 'success', '观望': 'info', '别碰': 'error' }
  return map[detail.value?.score?.actionLabel] || 'info'
})
const actionBannerDesc = computed(() => {
  const map = {
    '立即跟进': '趋势明确，建议尽快拍摄带货视频',
    '提前布局': '有潜力，可以提前准备素材',
    '可以测试': '低竞争机会，可以小范围测试',
    '观望': '数据一般，继续观察',
    '别碰': '存在风险，不建议跟进'
  }
  return map[detail.value?.score?.actionLabel] || ''
})

function riskTagType(level) {
  return { red: 'danger', yellow: 'warning', green: 'success' }[level] || 'info'
}

function riskLabel(level) {
  return { red: '高风险', yellow: '注意', green: '安全' }[level] || '未知'
}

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
