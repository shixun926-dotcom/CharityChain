import { get, patch, post } from './request'

/**
 * 系统管理接口（API-07~11 用户治理 / API-65~67 上链任务 / API-76 操作日志）。
 *
 * 这三个前缀在后端都限定 `SYS_ADMIN`（SecurityConfig 里 `/api/sys/**` 是
 * `hasRole("SYS_ADMIN")`），PLATFORM_ADMIN 访问会 403 —— 菜单与路由必须按角色收敛，
 * 否则管理员点进去只会看到一片报错。
 */

/* ---------------- 用户治理 ---------------- */

/** API-07 用户列表（keyword / roleCode / status 筛选） */
export const fetchUsers = (params) => get('/api/sys/users', params)

/** API-08 创建组织账号（角色固定 ORG，不能借此开管理员） */
export const createOrgAccount = (data) => post('/api/sys/users', data)

/** API-09 启用 / 禁用（status: '1' 启用，'0' 禁用） */
export const changeUserStatus = (id, status) =>
  patch(`/api/sys/users/${id}/status`, { status })

/** API-10 调整角色 */
export const changeUserRole = (id, roleCode) =>
  patch(`/api/sys/users/${id}/role`, { roleCode })

/** API-11 重置密码（同时清失败次数与锁定状态） */
export const resetUserPassword = (id, newPassword) =>
  post(`/api/sys/users/${id}/reset-password`, { newPassword })

/* ---------------- 上链任务 ---------------- */

/** API-65 任务列表（status 筛选） */
export const fetchChainTasks = (params) => get('/api/sys/chain-tasks', params)

/** API-66 重推（仅 DEAD 可重推） */
export const retryChainTask = (taskNo) => post(`/api/sys/chain-tasks/${taskNo}/retry`)

/** API-67 链上健康度（任务分布 + 成功率 + 网关模式） */
export const fetchChainHealth = () => get('/api/sys/chain/health')

/* ---------------- 操作日志 ---------------- */

/** API-76 审计日志（action / username / success / 时间区间） */
export const fetchOperationLogs = (params) => get('/api/sys/logs', params)
