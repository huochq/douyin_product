import { defineStore } from 'pinia'
import { ref } from 'vue'
import * as api from '../api'

export const useDashboardStore = defineStore('dashboard', () => {
  const summary = ref({})
  const trend = ref([])

  async function fetchSummary() {
    const res = await api.getDashboardSummary()
    summary.value = res.data
  }

  async function fetchTrend() {
    const res = await api.getDashboardTrend()
    trend.value = res.data
  }

  return { summary, trend, fetchSummary, fetchTrend }
})

export const useCategoryStore = defineStore('category', () => {
  const categories = ref([])

  async function fetchCategories() {
    const res = await api.getCategories()
    categories.value = res.data
  }

  async function updateWeights(id, data) {
    await api.updateCategoryWeights(id, data)
    await fetchCategories()
  }

  return { categories, fetchCategories, updateWeights }
})

export const useProductStore = defineStore('product', () => {
  const products = ref([])
  const total = ref(0)

  async function fetchProducts(type, params = {}) {
    const fetcher = {
      hot: api.getHotProducts,
      rising: api.getRisingProducts,
      blueocean: api.getBlueoceanProducts,
      watch: api.getWatchProducts,
      avoid: api.getAvoidProducts,
      recommend: api.getRecommendProducts,
    }[type]
    const res = await fetcher(params)
    products.value = res.data.records
    total.value = res.data.total
  }

  return { products, total, fetchProducts }
})
