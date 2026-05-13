<template>
  <div>
    <el-card v-for="cat in categoryStore.categories" :key="cat.id" style="margin-bottom: 16px">
      <template #header>{{ cat.name }}（{{ cat.code }}）</template>
      <el-row :gutter="20">
        <el-col :span="6">
          <label>销量增速</label>
          <el-slider v-model="cat.weightSales" :max="100" show-input @change="calcTotal(cat)" />
        </el-col>
        <el-col :span="6">
          <label>转化率</label>
          <el-slider v-model="cat.weightConversion" :max="100" show-input @change="calcTotal(cat)" />
        </el-col>
        <el-col :span="6">
          <label>佣金比例</label>
          <el-slider v-model="cat.weightCommission" :max="100" show-input @change="calcTotal(cat)" />
        </el-col>
        <el-col :span="6">
          <label>竞争热度</label>
          <el-slider v-model="cat.weightCompetition" :max="100" show-input @change="calcTotal(cat)" />
        </el-col>
      </el-row>
      <div style="text-align: right; margin-top: 8px">
        <span>权重总和：{{ getWeightTotal(cat) }}%</span>
        <el-button type="primary" size="small" style="margin-left: 12px"
          @click="saveCategory(cat)">保存</el-button>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted } from 'vue'
import { useCategoryStore } from '../../stores'
import { ElMessage } from 'element-plus'

const categoryStore = useCategoryStore()

function getWeightTotal(cat) {
  return cat.weightSales + cat.weightConversion + cat.weightCommission + cat.weightCompetition
}

function calcTotal(cat) {
  // 触发响应式更新
}

async function saveCategory(cat) {
  try {
    await categoryStore.updateWeights(cat.id, {
      weight_sales: cat.weightSales,
      weight_conversion: cat.weightConversion,
      weight_commission: cat.weightCommission,
      weight_competition: cat.weightCompetition,
    })
    ElMessage.success('保存成功')
  } catch {
    ElMessage.error('保存失败')
  }
}

onMounted(() => categoryStore.fetchCategories())
</script>
