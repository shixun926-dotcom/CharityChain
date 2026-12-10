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
