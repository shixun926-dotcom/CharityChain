/**
 * 金额工具
 * 约定（文档 9.3）：前端展示用「元」，接口传输一律「分」。
 * 后端字段为 bigint/分，前端禁止直接对浮点数做运算。
 */

/** 分 → 元（数值） */
export function fenToYuan(fen) {
  if (fen === null || fen === undefined || fen === '') return 0
  const n = Number(fen)
  if (!Number.isFinite(n)) return 0
  return n / 100
}

/** 元 → 分（四舍五入，避免 0.1+0.2 类误差） */
export function yuanToFen(yuan) {
  const n = Number(yuan)
  if (!Number.isFinite(n)) return 0
  return Math.round(n * 100)
}

/**
 * 格式化金额
 * @param {number|string} fen 金额（分）
 * @param {{symbol?: boolean, decimals?: number}} opts
 * @returns {string} 例如 ¥1,234.56
 */
export function formatMoney(fen, opts = {}) {
  const { symbol = true, decimals = 2 } = opts
  const yuan = fenToYuan(fen)
  const text = yuan.toLocaleString('zh-CN', {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals
  })
  return symbol ? `¥${text}` : text
}

/** 紧凑金额：用于指标卡大字，1.2 万 / 356.4 万 */
export function formatMoneyCompact(fen) {
  const yuan = fenToYuan(fen)
  if (Math.abs(yuan) >= 10000) {
    const wan = yuan / 10000
    return `¥${wan.toLocaleString('zh-CN', {
      minimumFractionDigits: wan >= 100 ? 0 : 1,
      maximumFractionDigits: 1
    })}万`
  }
  return `¥${yuan.toLocaleString('zh-CN', { maximumFractionDigits: 0 })}`
}

/** 百分比：0.6342 → 63.42% */
export function formatPercent(value, decimals = 1) {
  const n = Number(value)
  if (!Number.isFinite(n)) return '0%'
  return `${(n * 100).toFixed(decimals)}%`
}

/** 计算进度（0~1，封顶 1） */
export function calcProgress(raised, target) {
  const r = Number(raised) || 0
  const t = Number(target) || 0
  if (t <= 0) return 0
  return Math.min(r / t, 1)
}
