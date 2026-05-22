<template>
  <div>
    <el-alert title="以下商品存在品质或竞争风险，建议谨慎对待" type="warning" :closable="false" style="margin-bottom: 16px" />
    <el-table :data="productStore.products" stripe>
      <el-table-column prop="product.title" label="商品名称" />
      <el-table-column prop="product.price" label="价格" width="100" />
      <el-table-column prop="score.totalScore" label="综合评分" width="100" sortable />
      <el-table-column label="等级" width="70" align="center">
        <template #default="{ row }">
          <span :style="{ fontWeight: 'bold', fontSize: '16px', color: { A: '#67C23A', B: '#409EFF', C: '#E6A23C', D: '#909399' }[row.score?.recommendLevel] || '#909399' }">
            {{ row.score?.recommendLevel || '-' }}
          </span>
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
      <el-table-column label="风险" width="100" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.score?.riskLevel === 'red'" type="danger" size="small">高风险</el-tag>
          <el-tag v-else-if="row.score?.riskLevel === 'yellow'" type="warning" size="small">注意</el-tag>
          <el-tag v-else type="success" size="small">安全</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="风险详情" width="200">
        <template #default="{ row }">
          <span v-if="parseRiskDetail(row.score?.riskDetail)?.quality === 'red'" style="color: #F56C6C">品质差 </span>
          <span v-if="parseRiskDetail(row.score?.riskDetail)?.quality === 'yellow'" style="color: #E6A23C">品质一般 </span>
          <span v-if="parseRiskDetail(row.score?.riskDetail)?.competition === 'yellow'" style="color: #E6A23C">竞争激烈</span>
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
import { useProductStore } from '../../stores'

const productStore = useProductStore()
const page = ref(1)

function parseRiskDetail(detail) {
  if (!detail || typeof detail === 'string') {
    try { return JSON.parse(detail) } catch { return null }
  }
  return detail
}

async function loadData() {
  await productStore.fetchProducts('avoid', { page: page.value, size: 20 })
}

onMounted(() => loadData())
</script>
