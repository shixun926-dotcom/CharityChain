import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { login as loginApi, fetchMe } from '@/api/auth'
import { TOKEN_KEY, USER_KEY } from '@/api/request'
import { ROLE } from '@/utils/constants'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem(TOKEN_KEY) || '')
  const user = ref(readUser())

  function readUser() {
    try {
      return JSON.parse(localStorage.getItem(USER_KEY) || 'null')
    } catch {
      return null
    }
  }

  const isLoggedIn = computed(() => Boolean(token.value))
  const roleCode = computed(() => user.value?.roleCode || '')
  const nickname = computed(() => user.value?.nickname || user.value?.username || '访客')
  const permissions = computed(() => user.value?.permissions || [])

  const isAdmin = computed(() => [ROLE.PLATFORM_ADMIN, ROLE.SYS_ADMIN].includes(roleCode.value))
  const isOrg = computed(() => roleCode.value === ROLE.ORG)
  const isDonor = computed(() => roleCode.value === ROLE.USER)

  /** 权限点判断：管理员默认放行，避免每个页面都写一遍 role 判断 */
  function can(permission) {
    if (!permission) return true
    if (isAdmin.value) return true
    return permissions.value.includes(permission)
  }

  function persist() {
    if (token.value) localStorage.setItem(TOKEN_KEY, token.value)
    else localStorage.removeItem(TOKEN_KEY)

    if (user.value) localStorage.setItem(USER_KEY, JSON.stringify(user.value))
    else localStorage.removeItem(USER_KEY)
  }

  async function login(payload) {
    const data = await loginApi(payload)
    token.value = data.accessToken
    user.value = data.user || null
    persist()

    // 登录响应不保证带完整用户信息，缺了就补一次 /auth/me
    if (!user.value) await refreshMe()
    return data
  }

  async function refreshMe() {
    const me = await fetchMe()
    user.value = me
    persist()
    return me
  }

  function logout() {
    token.value = ''
    user.value = null
    persist()
  }

  /** 应用启动时恢复会话；失败静默降级为未登录 */
  async function restore() {
    if (!token.value) return
    try {
      await refreshMe()
    } catch {
      logout()
    }
  }

  return {
    token,
    user,
    isLoggedIn,
    roleCode,
    nickname,
    permissions,
    isAdmin,
    isOrg,
    isDonor,
    can,
    login,
    logout,
    restore,
    refreshMe
  }
})
