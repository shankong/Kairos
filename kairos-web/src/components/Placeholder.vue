<script setup lang="ts">
  // 尚未接入的管理页面共用此占位组件
  import { useRoute } from 'vue-router'

  const route = useRoute()
</script>

<template>
  <el-card shadow="never">
    <el-empty :description="`「${route.meta.title || '该功能'}」正在开发中，敬请期待`" />
  </el-card>
</template>
