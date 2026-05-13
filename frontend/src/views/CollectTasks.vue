<template>
  <div>
    <el-button type="primary" style="margin-bottom: 16px" @click="handleTrigger">
      立即采集
    </el-button>

    <el-table :data="tasks" stripe>
      <el-table-column prop="spiderName" label="采集器" width="150" />
      <el-table-column prop="status" label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 'success' ? 'success' : row.status === 'failed' ? 'danger' : 'warning'">
            {{ row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="itemCount" label="抓取条数" width="100" />
      <el-table-column prop="errorMsg" label="错误信息" />
      <el-table-column prop="startedAt" label="开始时间" width="180" />
      <el-table-column prop="finishedAt" label="结束时间" width="180" />
    </el-table>

    <el-pagination style="margin-top: 16px" :current-page="page" :page-size="20" :total="total"
      layout="prev, pager, next" @current-change="(p) => { page = p; loadData() }" />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { getCollectTasks, triggerCollect } from '../api'
import { ElMessage } from 'element-plus'

const tasks = ref([])
const page = ref(1)
const total = ref(0)

async function loadData() {
  const res = await getCollectTasks({ page: page.value, size: 20 })
  tasks.value = res.data.records
  total.value = res.data.total
}

async function handleTrigger() {
  try {
    await triggerCollect()
    ElMessage.success('采集任务已触发')
  } catch {
    ElMessage.error('触发失败')
  }
}

onMounted(loadData)
</script>
