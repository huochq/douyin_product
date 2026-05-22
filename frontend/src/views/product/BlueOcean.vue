<template>
  <div>
    <el-select v-model="categoryId" clearable placeholder="品类筛选" style="margin-bottom: 16px" @change="loadData">
      <el-option v-for="c in categoryStore.categories" :key="c.id" :label="c.name" :value="c.id" />
    </el-select>

    <div v-for="cat in groupedByCategory" :key="cat.name" style="margin-bottom: 24px">
      <h3>{{ cat.name }}</h3>
      <el-table :data="cat.items" stripe>
        <el-table-column prop="product.title" label="商品名称" min-width="200" show-overflow-tooltip />
        <el-table-column prop="product.price" label="价格" width="90" />
        <el-table-column prop="score.totalScore" label="综合分" width="90" sortable />
        <el-table-column label="等级" width="70" align="center">
          <template #default="{ row }">
            <span :style="{ fontWeight: 'bold', fontSize: '16px', color: { A: '#67C23A', B: '#409EFF', C: '#E6A23C', D: '#909399' }[row.score?.recommendLevel] || '#909399' }">
              {{ row.score?.recommendLevel || '-' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="行动建议" width="110" align="center">
          <template #default="{ row }">
            <el-tag size="small">可以测试</el-tag>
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
    </div>

    <el-pagination style="margin-top: 16px" :current-page="page" :page-size="20" :total="productStore.total"
      layout="prev, pager, next" @current-change="(p) => { page = p; loadData() }" />
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useProductStore, useCategoryStore } from '../../stores'

const productStore = useProductStore()
const categoryStore = useCategoryStore()
const page = ref(1)
const categoryId = ref(null)

async function loadData() {
  await productStore.fetchProducts('blueocean', { page: page.value, size: 20, categoryId: categoryId.value })
}

const groupedByCategory = computed(() => {
  const map = {}
  productStore.products.forEach(item => {
    const catId = item.product?.categoryId
    const cat = categoryStore.categories.find(c => c.id === catId)
    const name = cat?.name || '其他'
    if (!map[name]) map[name] = { name, items: [] }
    map[name].items.push(item)
  })
  return Object.values(map)
})

onMounted(() => {
  categoryStore.fetchCategories()
  loadData()
})
</script>
