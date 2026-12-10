<template>
  <DarkShell :menus="menus" group-label="管理后台" role-label="平台管理员">
    <router-view />
  </DarkShell>
</template>

<script setup>
import { computed } from 'vue'
import DarkShell from './DarkShell.vue'
import { ROLE } from '@/utils/constants'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

/**
 * 菜单按角色收敛：/api/sys/** 后端只放行 SYS_ADMIN，
 * 平台管理员看到「上链任务/用户管理/操作日志」点进去只会 403。
 * 这里不给禁用态，而是直接不渲染——不存在的入口比点不动的入口更少困惑。
 */
const menus = computed(() => {
  const base = [
    { label: '平台概览', to: '/admin/dashboard', icon: 'DataBoard' },
    { label: '项目审核', to: '/admin/review', icon: 'DocumentChecked' },
    { label: '支出审核', to: '/admin/expenses', icon: 'Tickets' },
    { label: '捐赠明细', to: '/admin/donations', icon: 'Money' }
  ]
  if (auth.roleCode === ROLE.SYS_ADMIN) {
    base.push(
      { label: '上链任务', to: '/admin/chain-tasks', icon: 'Connection' },
      { label: '用户管理', to: '/admin/users', icon: 'User' },
      { label: '操作日志', to: '/admin/logs', icon: 'Document' }
    )
  }
  return base
})
</script>
