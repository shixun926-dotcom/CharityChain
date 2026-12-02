import { get, post } from './request'

/**
 * API-40 创建捐赠
 *
 * ⚠️ Idempotency-Key 必须由调用方在「用户点击提交那一刻」生成一次并原样传入。
 * 绝不能在请求拦截器里自动生成 —— 那样每次重试都是新 key，四层幂等的第一层直接失效。
 */
export const createDonation = (payload, idempotencyKey) =>
  post('/api/donations', payload, { idempotencyKey })

/** API-41 查询单笔捐赠（轮询用，必须轻量） */
export const fetchDonation = (donationNo) =>
  get(`/api/donations/${donationNo}`, undefined, { silent: true })
