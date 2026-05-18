<template>
  <div>
    <!-- Add competitor -->
    <el-card style="margin-bottom: 16px">
      <template #header>添加竞品达人</template>
      <el-form :inline="true">
        <el-form-item label="抖音号">
          <el-input v-model="newDouyinId" placeholder="竞品抖音号" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="newNote" placeholder="备注（可选）" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="addCompetitor">添加</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- Competitor list -->
    <el-card style="margin-bottom: 16px">
      <template #header>监控中的竞品 ({{ competitors.length }})</template>
      <el-table :data="competitors" stripe>
        <el-table-column prop="douyinId" label="抖音号" width="150" />
        <el-table-column prop="nickname" label="昵称" width="120" />
        <el-table-column prop="followerCount" label="粉丝" width="100" />
        <el-table-column prop="note" label="备注" />
        <el-table-column label="操作" width="200">
          <template #default="{ row }">
            <el-button size="small" @click="showProducts(row)">橱窗商品</el-button>
            <el-button size="small" @click="showVideos(row)">视频</el-button>
            <el-button size="small" type="danger" @click="removeCompetitor(row)">移除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- Gap analysis -->
    <el-card>
      <template #header>竞品差距分析</template>
      <div v-if="gapData.competitors">
        <div v-for="comp in gapData.competitors" :key="comp.competitor.id" style="margin-bottom: 16px">
          <h4>{{ comp.competitor.nickname || comp.competitor.douyinId }}
            <el-tag size="small">橱窗{{ comp.totalProducts }}个</el-tag>
            <el-tag type="danger" size="small" v-if="comp.missedProducts.length > 0">
              你缺{{ comp.missedProducts.length }}个
            </el-tag>
            <el-tag type="success" size="small" v-else>全部覆盖</el-tag>
          </h4>
          <el-table v-if="comp.missedProducts.length > 0" :data="comp.missedProducts" stripe size="small">
            <el-table-column prop="title" label="商品" min-width="200" />
            <el-table-column prop="price" label="价格" width="90" />
            <el-table-column prop="commissionRate" label="佣金%" width="80" />
          </el-table>
        </div>
        <el-empty v-if="gapData.competitors.length === 0" description="暂无竞品数据，请先添加竞品达人" />
      </div>
    </el-card>

    <!-- Products dialog -->
    <el-dialog v-model="productDialogVisible" :title="`${selectedCompetitor?.nickname || selectedCompetitor?.douyinId} - 橱窗商品`" width="70%">
      <el-table :data="competitorProducts" stripe>
        <el-table-column prop="competitorProduct.title" label="商品名称" min-width="200" />
        <el-table-column prop="competitorProduct.price" label="价格" width="90" />
        <el-table-column prop="competitorProduct.commissionRate" label="佣金%" width="80" />
        <el-table-column label="我是否有" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.inOurCatalog ? 'success' : 'danger'" size="small">
              {{ row.inOurCatalog ? '已有' : '没有' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <!-- Videos dialog -->
    <el-dialog v-model="videoDialogVisible" :title="`${selectedCompetitor?.nickname || selectedCompetitor?.douyinId} - 视频`" width="70%">
      <el-table :data="competitorVideos" stripe>
        <el-table-column prop="title" label="视频标题" min-width="250" />
        <el-table-column prop="likes" label="点赞" width="80" />
        <el-table-column prop="comments" label="评论" width="80" />
        <el-table-column prop="publishedAt" label="发布时间" width="160" />
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import axios from 'axios'

const http = axios.create({ baseURL: '/api' })
http.interceptors.response.use(res => res.data)

const competitors = ref([])
const newDouyinId = ref('')
const newNote = ref('')
const gapData = ref({})

const productDialogVisible = ref(false)
const videoDialogVisible = ref(false)
const selectedCompetitor = ref(null)
const competitorProducts = ref([])
const competitorVideos = ref([])

async function loadCompetitors() {
  const res = await http.get('/competitors')
  competitors.value = res.data
}

async function loadGapAnalysis() {
  const res = await http.get('/competitors/gap-analysis')
  gapData.value = res.data
}

async function addCompetitor() {
  if (!newDouyinId.value) return
  await http.post('/competitors', { douyinId: newDouyinId.value, note: newNote.value })
  newDouyinId.value = ''
  newNote.value = ''
  await loadCompetitors()
  await loadGapAnalysis()
}

async function removeCompetitor(row) {
  await http.delete(`/competitors/${row.id}`)
  await loadCompetitors()
  await loadGapAnalysis()
}

async function showProducts(comp) {
  selectedCompetitor.value = comp
  const res = await http.get(`/competitors/${comp.id}/products`)
  competitorProducts.value = res.data
  productDialogVisible.value = true
}

async function showVideos(comp) {
  selectedCompetitor.value = comp
  const res = await http.get(`/competitors/${comp.id}/videos`)
  competitorVideos.value = res.data
  videoDialogVisible.value = true
}

onMounted(() => {
  loadCompetitors()
  loadGapAnalysis()
})
</script>
