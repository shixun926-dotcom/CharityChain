import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'

dayjs.extend(relativeTime)
dayjs.locale('zh-cn')

/**
 * 时间工具
 *
 * ⚠️ 关键约束（文档 6.6.4 / 12.4 第 1 项）：
 * 数据库统一存 UTC。后端应返回带时区的 ISO 字符串（如 2026-11-21T04:00:00Z）。
 * 若返回的是不带 Z 的裸时间（2026-11-21T04:00:00），dayjs 会按**本地时区**解析，
 * 结果整整偏移 8 小时 —— 与后端摘要计算踩的是同一个坑。
 * 因此这里统一补 Z，再做本地化展示。
 */
const NAIVE_PATTERN = /^\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}:\d{2}(\.\d+)?$/

function toDayjs(value) {
  if (!value) return null
  if (dayjs.isDayjs(value)) return value

  if (typeof value === 'string' && NAIVE_PATTERN.test(value.trim())) {
    return dayjs(`${value.trim().replace(' ', 'T')}Z`)
  }
  const d = dayjs(value)
  return d.isValid() ? d : null
}

/** 2026-11-21 12:00 */
export function formatDateTime(value, template = 'YYYY-MM-DD HH:mm') {
  const d = toDayjs(value)
  return d ? d.format(template) : '—'
}

/** 2026-11-21 */
export function formatDate(value) {
  return formatDateTime(value, 'YYYY-MM-DD')
}

/** 3 天前 / 2 小时前 */
export function fromNow(value) {
  const d = toDayjs(value)
  return d ? d.fromNow() : '—'
}

/** 剩余天数（用于募捐截止提醒），负数表示已过期 */
export function daysLeft(endAt) {
  const d = toDayjs(endAt)
  if (!d) return null
  return d.startOf('day').diff(dayjs().startOf('day'), 'day')
}

export { dayjs }
