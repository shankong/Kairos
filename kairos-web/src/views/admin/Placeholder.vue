<script setup lang="ts">
  // 占位页：后端接口还没实现的菜单先展示这个页面
  import { useRoute } from 'vue-router'

  const route = useRoute()
</script>

<template>
  <el-card shadow="never">
    <el-empty :description="`「${route.meta.title || '该功能'}」正在开发中，敬请期待`" />
  </el-card>
</template>
