<template>
  <div>
    <el-select v-model="categoryId" clearable placeholder="品类筛选" style="margin-bottom: 16px" @change="loadData">
      <el-option v-for="c in categoryStore.categories" :key="c.id" :label="c.name" :value="c.id" />
    </el-select>
    <el-table :data="productStore.products" stripe>
      <el-table-column prop="product.title" label="商品名称" />
      <el-table-column prop="product.price" label="价格" width="100" />
      <el-table-column prop="product.commissionRate" label="佣金%" width="80" />
      <el-table-column prop="score.totalScore" label="综合评分" width="100" sortable />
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

const productStore = useProductStore()
const categoryStore = useCategoryStore()
const page = ref(1)
const categoryId = ref(null)

async function loadData() {
  await productStore.fetchProducts('watch', { page: page.value, size: 20, categoryId: categoryId.value })
}

onMounted(() => {
  categoryStore.fetchCategories()
  loadData()
})
</script>
