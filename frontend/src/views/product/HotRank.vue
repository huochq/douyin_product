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
      <el-table-column prop="product.title" label="商品名称" />
      <el-table-column prop="product.price" label="价格" width="100" />
      <el-table-column prop="product.commissionRate" label="佣金%" width="80" />
      <el-table-column prop="score.totalScore" label="综合评分" width="100" sortable />
      <el-table-column prop="score.scoreDetail" label="评分明细" width="200">
        <template #default="{ row }">{{ row.score?.scoreDetail }}</template>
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
