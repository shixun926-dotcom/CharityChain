import { get } from './request'

/** API-60 链上交易列表 */
export const fetchTransactions = (params) => get('/api/chain/transactions', params)

/** API-61 交易详情 */
export const fetchTransaction = (txHash) => get(`/api/chain/transactions/${txHash}`)

/**
 * API-62 单条记录验证
 *
 * 结果有四种，必须分别渲染（文档 7.2）：
 * MATCHED / MISMATCHED / NOT_ON_CHAIN / OFFCHAIN_MISSING
 * 尤其是 NOT_ON_CHAIN 不能显示成「验证失败」，否则刚捐完点验证会误导用户。
 */
export const verifyRecord = (recordType, bizNo) =>
  get('/api/chain/verify', { recordType, bizNo })

/** API-63 项目批量验证 */
export const verifyProject = (projectNo) => get(`/api/chain/verify/project/${projectNo}`)
