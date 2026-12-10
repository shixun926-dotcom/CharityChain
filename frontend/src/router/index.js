import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { ROLE } from '@/utils/constants'

/**
 * 路由约定
 * - meta.title：用于 document.title 与面包屑
 * - meta.requiresAuth：需登录
 * - meta.roles：允许访问的角色（不写表示登录即可）
 *
 * 注意：前端路由守卫只是体验优化，真正的权限校验在后端。
 * 直接改 localStorage 就能"进"页面，但所有接口都会被后端拦下。
 */
const routes = [
  {
    path: '/',
    component: () => import('@/layouts/PublicLayout.vue'),
    children: [
      { path: '', name: 'home', component: () => import('@/views/public/Home.vue'), meta: { title: '首页' } },
      { path: 'projects', name: 'projects', component: () => import('@/views/public/ProjectList.vue'), meta: { title: '公益项目' } },
      {
        path: 'projects/:projectNo',
        name: 'project-detail',
        component: () => import('@/views/public/ProjectDetail.vue'),
        meta: { title: '项目详情' }
      },
      {
        // 资金流向独立页（文档 9.2）：答辩演示主场，路由单独可分享
        path: 'projects/:projectNo/trace',
        name: 'project-trace',
        component: () => import('@/views/public/ProjectTrace.vue'),
        meta: { title: '资金流向' }
      },
      { path: 'verify', name: 'verify', component: () => import('@/views/public/Verify.vue'), meta: { title: '链上核验' } },
      {
        path: 'me/donations',
        name: 'my-donations',
        component: () => import('@/views/user/MyDonations.vue'),
        meta: { title: '我的捐赠', requiresAuth: true }
      }
    ]
  },
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/auth/Login.vue'),
    meta: { title: '登录' }
  },
  {
    path: '/org',
    component: () => import('@/layouts/OrgLayout.vue'),
    meta: { requiresAuth: true, roles: [ROLE.ORG] },
    children: [
      { path: '', redirect: '/org/dashboard' },
      {
        path: 'dashboard',
        name: 'org-dashboard',
        component: () => import('@/views/org/Dashboard.vue'),
        meta: { title: '组织概览' }
      },
      {
        path: 'projects',
        name: 'org-projects',
        component: () => import('@/views/org/ProjectList.vue'),
        meta: { title: '我的项目' }
      },
      {
        path: 'projects/new',
        name: 'org-project-new',
        component: () => import('@/views/org/ProjectForm.vue'),
        meta: { title: '新建项目' }
      },
      {
        path: 'projects/:projectNo/edit',
        name: 'org-project-edit',
        component: () => import('@/views/org/ProjectForm.vue'),
        meta: { title: '编辑项目' }
      },
      {
        path: 'expenses',
        name: 'org-expenses',
        component: () => import('@/views/org/ExpenseList.vue'),
        meta: { title: '支出管理' }
      },
      {
        path: 'expenses/new',
        name: 'org-expense-new',
        component: () => import('@/views/org/ExpenseForm.vue'),
        meta: { title: '申请支出' }
      }
    ]
  },
  {
    path: '/admin',
    component: () => import('@/layouts/AdminLayout.vue'),
    meta: { requiresAuth: true, roles: [ROLE.PLATFORM_ADMIN, ROLE.SYS_ADMIN] },
    children: [
      { path: '', redirect: '/admin/dashboard' },
      {
        path: 'dashboard',
        name: 'admin-dashboard',
        component: () => import('@/views/admin/Dashboard.vue'),
        meta: { title: '平台概览' }
      },
      {
        path: 'review',
        name: 'admin-review',
        component: () => import('@/views/admin/ProjectReview.vue'),
        meta: { title: '项目审核' }
      },
      {
        path: 'expenses',
        name: 'admin-expenses',
        component: () => import('@/views/admin/ExpenseReview.vue'),
        meta: { title: '支出审核' }
      },
      {
        path: 'chain-tasks',
        name: 'admin-chain-tasks',
        component: () => import('@/views/common/ComingSoon.vue'),
        meta: { title: '上链任务' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: () => import('@/views/common/NotFound.vue'),
    meta: { title: '页面不存在' }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) return savedPosition
    return { top: 0 }
  }
})

router.beforeEach((to) => {
  const auth = useAuthStore()

  if (to.meta.requiresAuth && !auth.isLoggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }

  if (to.meta.roles && !to.meta.roles.includes(auth.roleCode)) {
    // 已登录但角色不符：回首页而不是登录页，避免"登录了还被踢去登录"
    return auth.isLoggedIn ? { name: 'home' } : { name: 'login' }
  }

  if (to.name === 'login' && auth.isLoggedIn) {
    return { name: 'home' }
  }

  return true
})

router.afterEach((to) => {
  const base = import.meta.env.VITE_APP_TITLE || '善链 CharityChain'
  document.title = to.meta.title ? `${to.meta.title} · ${base}` : base
})

export default router
