import { get } from './request'

/** API-70 平台概览 */
export const fetchOverview = () => get('/api/stats/overview')

/** API-71 捐赠趋势 */
export const fetchTrend = (days = 14) => get('/api/stats/trend', { days })

/** API-72 项目排行 */
export const fetchProjectRank = (limit = 5) => get('/api/stats/projects/rank', { limit })
