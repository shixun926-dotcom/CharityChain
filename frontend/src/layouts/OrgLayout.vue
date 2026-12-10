<template>
  <DarkShell :menus="menus" group-label="组织后台" role-label="公益组织">
    <router-view />
  </DarkShell>
</template>

<script setup>
import DarkShell from './DarkShell.vue'

const menus = [
  { label: '组织概览', to: '/org/dashboard', icon: 'DataBoard' },
  { label: '我的项目', to: '/org/projects', icon: 'Folder' },
  { label: '支出管理', to: '/org/expenses', icon: 'Tickets' },
  { label: '组织信息', to: '/org/profile', icon: 'OfficeBuilding' }
]
</script>
