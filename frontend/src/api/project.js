import { get } from './request'

/** API-20 公开项目列表 */
export const fetchProjects = (params) => get('/api/projects', params)

/** API-21 项目详情 */
export const fetchProject = (projectNo) => get(`/api/projects/${projectNo}`)

/** API-22 资金流向聚合 */
export const fetchTrace = (projectNo) => get(`/api/projects/${projectNo}/trace`)

/** API-23 资金流水（捐赠 + 支出混合时间线） */
export const fetchRecords = (projectNo, params) => get(`/api/projects/${projectNo}/records`, params)

/** API-24 执行进度 */
export const fetchProgress = (projectNo) => get(`/api/projects/${projectNo}/progress`)
