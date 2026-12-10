import { get, post, upload } from './request'

/* ---------------- 组织端（API-50~52） ---------------- */

/** API-50 提交支出申请（含凭证文件时以服务端摘要为准） */
export const createExpense = (data) => post('/api/org/expenses', data)

/** API-51 本组织支出列表 */
export const fetchOrgExpenses = (params) => get('/api/org/expenses', params)

/** API-52 支出详情 */
export const fetchExpenseDetail = (expenseNo) => get(`/api/org/expenses/${expenseNo}`)

/* ---------------- 管理端（API-53~55） ---------------- */

/** API-53 支出列表（可按状态筛选） */
export const fetchAdminExpenses = (params) => get('/api/admin/expenses', params)

/** API-54 审核支出：通过 / 驳回（驳回必须填理由） */
export const reviewExpense = (expenseNo, data) =>
  post(`/api/admin/expenses/${expenseNo}/review`, data)

/** API-55 发起冲销（仅 CONFIRMED） */
export const reverseExpense = (expenseNo, reason) =>
  post(`/api/admin/expenses/${expenseNo}/reverse`, { reason })

/* ---------------- 文件（API-74/75） ---------------- */

/**
 * API-74 上传凭证文件。
 *
 * @param {File} file
 * @param {string} bizType EXPENSE_PROOF | PROJECT_COVER | PROGRESS_IMAGE | AVATAR
 * @returns {Promise<{id:number, originalName:string, sha256:string, sizeBytes:number}>}
 */
export function uploadFile(file, bizType) {
  const form = new FormData()
  form.append('file', file)
  form.append('bizType', bizType)
  return upload('/api/files', form)
}

/** 文件下载地址（需要 Authorization，用 request 取 blob 更可靠时改用下方函数） */
export const fileDownloadUrl = (fileId) => `/api/files/${fileId}`
