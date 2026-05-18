import axios from 'axios'

const http = axios.create({ baseURL: '/api' })

http.interceptors.response.use(
  (res) => res.data,
  (err) => Promise.reject(err.response?.data || err)
)

// 商品
export const getHotProducts = (params) => http.get('/products/hot', { params })
export const getRisingProducts = (params) => http.get('/products/rising', { params })
export const getBlueoceanProducts = (params) => http.get('/products/blueocean', { params })
export const getWatchProducts = (params) => http.get('/products/watch', { params })
export const getAvoidProducts = (params) => http.get('/products/avoid', { params })
export const getRecommendProducts = (params) => http.get('/products/recommend', { params })
export const getProductDetail = (id) => http.get(`/products/${id}`)
export const getProductVideos = (id) => http.get(`/products/${id}/videos`)
export const getProductMetrics = (id) => http.get(`/products/${id}/metrics`)

// 品类
export const getCategories = () => http.get('/categories')
export const updateCategoryWeights = (id, data) => http.put(`/categories/${id}/weights`, data)

// 看板
export const getDashboardSummary = () => http.get('/dashboard/summary')
export const getDashboardTrend = () => http.get('/dashboard/trend')

// 采集
export const getCollectTasks = (params) => http.get('/collect/tasks', { params })
export const triggerCollect = () => http.post('/collect/trigger')
