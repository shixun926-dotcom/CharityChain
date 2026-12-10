import { del, get, post, put } from './request'

/** API-25 我的项目列表（全状态，可按 status/keyword 筛选） */
export const fetchOrgProjects = (params) => get('/api/org/projects', params)

/** API-26 创建项目（草稿） */
export const createProject = (data) => post('/api/org/projects', data)

/** API-27 编辑项目（仅 DRAFT / REJECTED） */
export const updateProject = (projectNo, data) => put(`/api/org/projects/${projectNo}`, data)

/** API-28 提交审核 */
export const submitProject = (projectNo) => post(`/api/org/projects/${projectNo}/submit`)

/** API-29 删除草稿（仅 DRAFT，软删除） */
export const deleteProject = (projectNo) => del(`/api/org/projects/${projectNo}`)

/** API-30 发布执行进度 */
export const publishProgress = (projectNo, data) => post(`/api/org/projects/${projectNo}/progress`, data)
