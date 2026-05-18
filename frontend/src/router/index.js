import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  { path: '/', name: 'dashboard', component: () => import('../views/Dashboard.vue') },
  { path: '/hot', name: 'hot', component: () => import('../views/product/HotRank.vue') },
  { path: '/rising', name: 'rising', component: () => import('../views/product/RisingList.vue') },
  { path: '/blueocean', name: 'blueocean', component: () => import('../views/product/BlueOcean.vue') },
  { path: '/watch', name: 'watch', component: () => import('../views/product/WatchList.vue') },
  { path: '/avoid', name: 'avoid', component: () => import('../views/product/AvoidList.vue') },
  { path: '/recommend', name: 'recommend', component: () => import('../views/product/RecommendList.vue') },
  { path: '/competitors', name: 'competitors', component: () => import('../views/product/CompetitorBoard.vue') },
  { path: '/product/:id', name: 'productDetail', component: () => import('../views/product/ProductDetail.vue') },
  { path: '/settings', name: 'settings', component: () => import('../views/product/CategoryConfig.vue') },
  { path: '/tasks', name: 'tasks', component: () => import('../views/CollectTasks.vue') },
]

export default createRouter({
  history: createWebHistory(),
  routes,
})
