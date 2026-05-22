<template>
  <div>
    <el-select v-model="categoryId" clearable placeholder="品类筛选" style="margin-bottom: 16px" @change="loadData">
      <el-option v-for="c in categoryStore.categories" :key="c.id" :label="c.name" :value="c.id" />
    </el-select>
    <el-table :data="productStore.products" stripe>
      <el-table-column prop="product.title" label="商品名称" min-width="200" />
      <el-table-column prop="product.price" label="价格" width="90" />
      <el-table-column prop="product.commissionRate" label="佣金%" width="80" />
      <el-table-column label="推荐指数" width="100" sortable>
        <template #default="{ row }">
          <span :style="{ color: getRecommendColor(row.score?.recommendIndex), fontWeight: 'bold' }">
            {{ row.score?.recommendIndex || 0 }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="等级" width="70" align="center">
        <template #default="{ row }">
          <span :style="{ fontWeight: 'bold', fontSize: '16px', color: { A: '#67C23A', B: '#409EFF', C: '#E6A23C', D: '#909399' }[row.score?.recommendLevel] || '#909399' }">
            {{ row.score?.recommendLevel || '-' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="匹配标签" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="getMatchTagType(row.score?.matchLabel)" size="small">
            {{ row.score?.matchLabel || '-' }}
          </el-tag>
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
      <el-table-column label="行动" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="getActionType(row.score?.actionLabel)" size="small" effect="dark">
            {{ row.score?.actionLabel || '-' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="趋势" width="80" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.score?.trendSignal === 'accelerating'" type="danger" size="small">↑↑</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'sustained'" type="success" size="small">↑</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'peaking'" type="warning" size="small">→</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'declining'" type="info" size="small">↓</el-tag>
          <el-tag v-else type="info" size="small">-</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="风险" width="80" align="center">
        <template #default="{ row }">
          <span :style="{ color: row.score?.riskLevel === 'red' ? '#F56C6C' : row.score?.riskLevel === 'yellow' ? '#E6A23C' : '#67C23A' }">
            {{ row.score?.riskLevel === 'red' ? '高风险' : row.score?.riskLevel === 'yellow' ? '注意' : '安全' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100">
        <template #default="{ row }">
          <router-link :to="`/product/${row.product.id}`">详情</router-link>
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

const productStore = useProductStore()
const categoryStore = useCategoryStore()
const page = ref(1)
const categoryId = ref(null)

async function loadData() {
  await productStore.fetchProducts('recommend', { page: page.value, size: 20, categoryId: categoryId.value })
}

function getRecommendColor(index) {
  if (index >= 80) return '#F56C6C'
  if (index >= 60) return '#E6A23C'
  if (index >= 40) return '#409EFF'
  return '#909399'
}

function getMatchTagType(label) {
  if (label === '强烈推荐') return 'danger'
  if (label === '推荐测试') return 'warning'
  if (label === '可以关注') return 'primary'
  return 'info'
}

function getActionType(label) {
  if (label === '立即跟进') return 'danger'
  if (label === '提前布局') return 'warning'
  if (label === '可以测试') return 'success'
  if (label === '别碰') return 'info'
  return ''
}

onMounted(() => {
  categoryStore.fetchCategories()
  loadData()
})
</script>
