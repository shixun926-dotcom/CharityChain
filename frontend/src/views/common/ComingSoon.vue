<template>
  <div class="page">
    <div class="card">
      <EmptyState :title="title" :desc="desc">
        <el-button @click="$router.back()">返回上一页</el-button>
      </EmptyState>
    </div>
  </div>
</template>

<script setup>
import { useRoute } from 'vue-router'
import EmptyState from '@/components/EmptyState.vue'

const route = useRoute()
const title = route.meta.title || '功能开发中'
const desc = '该模块的接口契约已定（见设计文档 7.4），页面将在下一批交付。当前可先体验首页、项目详情、捐赠与链上核验。'
</script>
