<template>
  <div>
    <el-select v-model="categoryId" clearable placeholder="品类筛选" style="margin-bottom: 16px" @change="loadData">
      <el-option v-for="c in categoryStore.categories" :key="c.id" :label="c.name" :value="c.id" />
    </el-select>

    <div v-for="cat in groupedByCategory" :key="cat.name" style="margin-bottom: 24px">
      <h3>{{ cat.name }}</h3>
      <el-table :data="cat.items" stripe>
        <el-table-column prop="product.title" label="商品名称" />
        <el-table-column prop="product.price" label="价格" width="100" />
        <el-table-column prop="score.totalScore" label="综合评分" width="100" sortable />
        <el-table-column prop="score.scoreDetail" label="竞争热度" width="200">
          <template #default="{ row }">{{ row.score?.scoreDetail }}</template>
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
