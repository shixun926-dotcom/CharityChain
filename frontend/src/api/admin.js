import { get, post } from './request'

/* ---------------- 管理端 · 项目审核（API-31/32） ---------------- */

/** API-31 项目列表（全状态，可按 status/keyword 筛选） */
export const fetchAdminProjects = (params) => get('/api/admin/projects', params)

/**
 * API-32 审核项目。
 *
 * 通过时返回 status=PUBLISHING（不是 PUBLISHED）——项目还在上链，
 * 界面必须提示「上链中」而不是「已上线」（文档 7.5）。
 * 驳回时 remark 必填。
 */
export const reviewProject = (projectNo, data) =>
  post(`/api/admin/projects/${projectNo}/review`, data)

/* ---------------- 管理端 · 支出审核见 api/expense.js ---------------- */

/* ---------------- 管理端 · 捐赠明细（API-42） ---------------- */

/**
 * API-42 全量捐赠检索。
 *
 * 时间参数用带偏移的 ISO-8601（`2026-12-01T00:00:00+08:00`），
 * 服务端统一转 UTC 比较；直接传本地裸时间会整体偏 8 小时。
 */
export const fetchAdminDonations = (params) => get('/api/admin/donations', params)
