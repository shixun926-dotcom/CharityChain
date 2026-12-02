<template>
  <DarkShell :menus="menus" group-label="管理后台" role-label="平台管理员">
    <router-view />
  </DarkShell>
</template>

<script setup>
import DarkShell from './DarkShell.vue'

const menus = [
  { label: '平台概览', to: '/admin/dashboard', icon: 'DataBoard' },
  { label: '项目审核', to: '/admin/review', icon: 'DocumentChecked' },
  { label: '支出审核', to: '/admin/expenses', icon: 'Tickets' },
  { label: '上链任务', to: '/admin/chain-tasks', icon: 'Connection' },
  { label: '用户管理', to: '/admin/users', icon: 'User' }
]
</script>
