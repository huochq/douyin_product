<template>
  <div>
    <el-card v-for="cat in categoryStore.categories" :key="cat.id" style="margin-bottom: 16px">
      <template #header>{{ cat.name }}（{{ cat.code }}）</template>
      <el-row :gutter="16">
        <el-col :span="5">
          <label>市场热度</label>
          <el-slider v-model="cat.weightSales" :max="100" show-input @change="calcTotal(cat)" />
        </el-col>
        <el-col :span="5">
          <label>利润空间</label>
          <el-slider v-model="cat.weightConversion" :max="100" show-input @change="calcTotal(cat)" />
        </el-col>
        <el-col :span="5">
          <label>竞争态势</label>
          <el-slider v-model="cat.weightCommission" :max="100" show-input @change="calcTotal(cat)" />
        </el-col>
        <el-col :span="5">
          <label>内容适配</label>
          <el-slider v-model="cat.weightCompetition" :max="100" show-input @change="calcTotal(cat)" />
        </el-col>
        <el-col :span="4">
          <label>人群匹配</label>
          <el-slider v-model="cat.weightQuality" :max="100" show-input @change="calcTotal(cat)" />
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
  return cat.weightSales + cat.weightConversion + cat.weightCommission + cat.weightCompetition + (cat.weightQuality || 0)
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
      weight_quality: cat.weightQuality || 15,
    })
    ElMessage.success('保存成功')
  } catch {
    ElMessage.error('保存失败')
  }
}

onMounted(() => categoryStore.fetchCategories())
</script>
