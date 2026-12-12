<script setup>
import { useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <el-card shadow="never">
    <el-empty :description="`「${route.meta.title || route.path}」模块将在后续里程碑实现`" />
    <p class="path">路由：{{ route.path }}</p>
  </el-card>
</template>

<style scoped>
.path {
  text-align: center;
  color: #c0c4cc;
  font-size: 12px;
  margin: 0 0 24px;
}
</style>
