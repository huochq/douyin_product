<template>
  <div>
    <el-select v-model="categoryId" clearable placeholder="品类筛选" style="margin-bottom: 16px" @change="loadData">
      <el-option v-for="c in categoryStore.categories" :key="c.id" :label="c.name" :value="c.id" />
    </el-select>
    <el-table :data="productStore.products" stripe @expand-change="onExpand">
      <el-table-column type="expand">
        <template #default="{ row }">
          <div v-if="row._videos" style="padding: 10px 50px">
            <p v-for="v in row._videos" :key="v.id">
              <a :href="v.videoUrl" target="_blank">{{ v.authorName }} - {{ v.videoId }}</a>
              (点赞 {{ v.likes }} / 评论 {{ v.comments }})
            </p>
          </div>
        </template>
      </el-table-column>
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="product.title" label="商品名称" min-width="200" show-overflow-tooltip />
      <el-table-column prop="product.price" label="价格" width="90" />
      <el-table-column prop="product.commissionRate" label="佣金%" width="80" />
      <el-table-column prop="score.totalScore" label="综合分" width="90" sortable />
      <el-table-column label="趋势" width="90" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.score?.trendSignal === 'accelerating'" type="danger" size="small">↑↑ 起量</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'sustained'" type="success" size="small">↑ 持续</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'peaking'" type="warning" size="small">→ 见顶</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'declining'" type="info" size="small">↓ 衰退</el-tag>
          <el-tag v-else type="info" size="small">-</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="角色" width="80" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.score?.portfolioRole" size="small" :type="{ '利润款': 'warning', '引流款': 'success', '测试款': '', '品牌款': 'danger' }[row.score.portfolioRole] || 'info'">
            {{ row.score.portfolioRole }}
          </el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="等级" width="70" align="center">
        <template #default="{ row }">
          <span :style="{ fontWeight: 'bold', fontSize: '16px', color: { A: '#67C23A', B: '#409EFF', C: '#E6A23C', D: '#909399' }[row.score?.recommendLevel] || '#909399' }">
            {{ row.score?.recommendLevel || '-' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="行动建议" width="110" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.score?.actionLabel === '立即跟进'" type="danger" effect="dark" size="small">立即跟进</el-tag>
          <el-tag v-else-if="row.score?.actionLabel === '提前布局'" type="warning" size="small">提前布局</el-tag>
          <el-tag v-else-if="row.score?.actionLabel === '可以测试'" size="small">可以测试</el-tag>
          <el-tag v-else-if="row.score?.actionLabel === '别碰'" effect="dark" size="small" style="background: #303133; color: white; border-color: #303133">别碰</el-tag>
          <el-tag v-else type="info" size="small">{{ row.score?.actionLabel || '观望' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="风险" width="80" align="center">
        <template #default="{ row }">
          <span v-if="row.score?.riskLevel === 'red'" style="color: #F56C6C; font-weight: bold">● 高</span>
          <span v-else-if="row.score?.riskLevel === 'yellow'" style="color: #E6A23C">● 中</span>
          <span v-else style="color: #67C23A">● 低</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100">
        <template #default="{ row }">
          <router-link :to="`/product/${row.product.id}`">查看详情</router-link>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination style="margin-top: 16px" :current-page="page" :page-size="20" :total="productStore.total"
      layout="prev, pager, next" @current-change="(p) => { page = p; loadData() }" />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useProductStore, useCategoryStore } from '../../stores'
import { getProductVideos } from '../../api'

const productStore = useProductStore()
const categoryStore = useCategoryStore()
const page = ref(1)
const categoryId = ref(null)

async function loadData() {
  await productStore.fetchProducts('hot', { page: page.value, size: 20, categoryId: categoryId.value })
}

async function onExpand(row, expandedRows) {
  if (row._videos || !expandedRows.length) return
  const res = await getProductVideos(row.product.id)
  row._videos = res.data
}

onMounted(() => {
  categoryStore.fetchCategories()
  loadData()
})
</script>
