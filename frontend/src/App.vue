<template>
  <el-container style="height: 100vh">
    <el-aside width="200px">
      <el-menu :default-active="$route.path" router>
        <div style="padding: 16px; text-align: center; font-weight: bold; font-size: 15px;">
          选品助手
        </div>
        <el-menu-item index="/">
          <el-icon><DataAnalysis /></el-icon>
          <span>数据看板</span>
        </el-menu-item>
        <el-menu-item index="/hot">
          <el-icon><TrendCharts /></el-icon>
          <span>爆品排行</span>
        </el-menu-item>
        <el-menu-item index="/rising">
          <el-icon><TopRight /></el-icon>
          <span>预爆品</span>
        </el-menu-item>
        <el-menu-item index="/blueocean">
          <el-icon><Compass /></el-icon>
          <span>蓝海监控</span>
        </el-menu-item>
        <el-menu-item index="/watch">
          <el-icon><View /></el-icon>
          <span>观望池</span>
        </el-menu-item>
        <el-menu-item index="/avoid">
          <el-icon><WarningFilled /></el-icon>
          <span>避坑清单</span>
        </el-menu-item>
        <el-menu-item index="/recommend">
          <el-icon><Star /></el-icon>
          <span>智能推荐</span>
        </el-menu-item>
        <el-menu-item index="/competitors">
          <el-icon><UserFilled /></el-icon>
          <span>竞品监控</span>
        </el-menu-item>
        <el-menu-item index="/settings">
          <el-icon><Setting /></el-icon>
          <span>品类配置</span>
        </el-menu-item>
        <el-menu-item index="/tasks">
          <el-icon><List /></el-icon>
          <span>采集日志</span>
        </el-menu-item>
      </el-menu>
    </el-aside>
    <el-main>
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup>
import { DataAnalysis, TrendCharts, TopRight, Compass, Setting, List, View, WarningFilled, Star, UserFilled } from '@element-plus/icons-vue'
</script>

<style>
body { margin: 0; }
.el-aside { border-right: 1px solid #e6e6e6; }
.el-menu { border-right: none; }
</style>
