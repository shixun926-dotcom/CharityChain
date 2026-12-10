import axios from 'axios'
import { ElMessage } from 'element-plus'
import { mockAdapter, isMockEnabled } from './mock'

export const TOKEN_KEY = 'cc.accessToken'
export const USER_KEY = 'cc.user'

/** 业务异常：code 为后端错误码（如 ERR-40002），非 HTTP 状态码 */
export class BizError extends Error {
  constructor(code, message, requestId) {
    super(message || '请求失败')
    this.name = 'BizError'
    this.code = code
    this.requestId = requestId
  }
}

/** UUID v4，用于 X-Request-Id 与幂等键 */
export function uuid() {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) return crypto.randomUUID()
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0
    const v = c === 'x' ? r : (r & 0x3) | 0x8
    return v.toString(16)
  })
}

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' }
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) config.headers.Authorization = `Bearer ${token}`
  config.headers['X-Request-Id'] = uuid()
  return config
})

http.interceptors.response.use(
  (res) => res.data,
  (error) => {
    // HTTP 非 2xx：后端仍会返回统一响应体，优先取 body 里的 message
    if (error.response) {
      const body = error.response.data
      const biz = new BizError(
        body?.code || `HTTP_${error.response.status}`,
        body?.message || defaultHttpMessage(error.response.status),
        body?.requestId
      )
      biz.httpStatus = error.response.status
      return Promise.reject(biz)
    }
    if (error.code === 'ECONNABORTED') {
      return Promise.reject(new BizError('TIMEOUT', '请求超时，请检查网络后重试'))
    }
    return Promise.reject(new BizError('NETWORK', '无法连接服务器，请确认后端已启动'))
  }
)

function defaultHttpMessage(status) {
  const map = {
    400: '请求参数有误',
    401: '登录已过期，请重新登录',
    403: '没有权限执行此操作',
    404: '请求的资源不存在',
    409: '当前状态不允许此操作',
    429: '操作过于频繁，请稍后再试',
    500: '服务器内部错误',
    503: '服务暂时不可用'
  }
  return map[status] || `请求失败（${status}）`
}

/* 401 全局只提示一次，避免并发请求刷屏 */
let unauthorizedNotified = false
function notifyUnauthorized() {
  if (unauthorizedNotified) return
  unauthorizedNotified = true
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
  window.dispatchEvent(new CustomEvent('cc:unauthorized'))
  setTimeout(() => {
    unauthorizedNotified = false
  }, 3000)
}

/**
 * 分页参数归一化
 *
 * 页面层习惯用 pageSize（Element Plus 的叫法），而后端契约是 size（文档 7.2 PageResult）。
 * 若不在这一层转，切到真后端后分页参数会被静默忽略（后端按默认 size 返回），
 * Mock 模式下却看起来正常——这是最难查的一类联调 bug。
 */
function normalizeParams(params) {
  if (!params || typeof params !== 'object') return params
  const { pageSize, ...rest } = params
  return pageSize == null ? rest : { ...rest, size: pageSize }
}

/**
 * 统一请求入口
 *
 * 这层是全项目唯一允许出现「HTTP 细节」的地方：
 * 业务代码只拿 data，错误只处理 BizError。
 *
 * @param {object} cfg
 * @param {string} cfg.url
 * @param {string} [cfg.method='GET']
 * @param {object} [cfg.params]
 * @param {object} [cfg.data]
 * @param {string} [cfg.idempotencyKey] 幂等键，由业务层在「点击那一刻」生成并复用
 * @param {boolean} [cfg.silent] 静默：不自动弹错误提示（由调用方自行处理）
 * @returns {Promise<any>} 已解包的 data
 */
export async function request(cfg) {
  const { url, method = 'GET', params, data, formData, idempotencyKey, silent = false } = cfg
  const query = normalizeParams(params)

  let body
  try {
    if (isMockEnabled()) {
      body = await mockAdapter({ url, method, params: query, data, formData, idempotencyKey })
    } else if (formData) {
      // 必须显式改成 multipart：axios 默认 transformRequest 见到 FormData + JSON 头
      // 会把内容 JSON.stringify（boundary 没了，后端收到空 body）。
      // 这里也不手动拼 boundary，XHR 会给 FormData 补上。
      body = await http({ url, method, params: query, data: formData,
        headers: { 'Content-Type': 'multipart/form-data' } })
    } else {
      body = await http({
        url,
        method,
        params: query,
        data,
        headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined
      })
    }
  } catch (err) {
    const biz = err instanceof BizError ? err : new BizError('UNKNOWN', err.message)

    if (biz.httpStatus === 401) notifyUnauthorized()
    if (!silent) ElMessage.error(biz.message)
    throw biz
  }

  // 后端约定 code 为字符串 "0" 表示成功（文档 7.2 说明）
  if (body && typeof body.code === 'string' && body.code !== '0') {
    const biz = new BizError(body.code, body.message, body.requestId)
    if (!silent) ElMessage.error(biz.message)
    throw biz
  }

  return body?.data
}

export const get = (url, params, cfg = {}) => request({ url, method: 'GET', params, ...cfg })
export const post = (url, data, cfg = {}) => request({ url, method: 'POST', data, ...cfg })
export const put = (url, data, cfg = {}) => request({ url, method: 'PUT', data, ...cfg })
export const patch = (url, data, cfg = {}) => request({ url, method: 'PATCH', data, ...cfg })
export const del = (url, cfg = {}) => request({ url, method: 'DELETE', ...cfg })

/** multipart 上传（文件上传专用，API-74） */
export const upload = (url, formData, cfg = {}) =>
  request({ url, method: 'POST', formData, ...cfg })

/**
 * 下载二进制文件（API-75）。
 *
 * 不能直接用 <a href="/api/files/1">：下载接口要求 Authorization，
 * 浏览器直接跳转不会带 header，只会拿到 401。这里用 axios 带 token 取 blob 再落地。
 */
export async function downloadBlob(url, filename = 'download') {
  const res = await http.get(url, { responseType: 'blob' })
  const blob = res instanceof Blob ? res : new Blob([res])
  const objectUrl = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = objectUrl
  a.download = filename
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  // 立刻 revoke 在部分浏览器会让下载失败，延迟释放
  setTimeout(() => URL.revokeObjectURL(objectUrl), 4000)
}

export default request
