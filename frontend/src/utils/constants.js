/**
 * 枚举与字典
 * 严格对齐《项目设计文档 v2.0》附录 A 状态码总表，禁止在组件内另起文案。
 *
 * 设计约束（规范 §5.5）：状态标签底色统一 slate-100，
 * 只有 6px 圆点携带语义色。因此这里 tone 只决定圆点颜色。
 */

/** 语义色令牌，供 StatusTag / 图表 / 圆点复用 */
export const TONES = {
  gray: 'var(--slate-400)',
  ok: 'var(--ok)',
  warn: 'var(--warn)',
  serious: 'var(--serious)',
  crit: 'var(--crit)',
  info: 'var(--info)',
  brand: 'var(--brand)'
}

/**
 * 语义色的「文字深值」，专用于浅底上的文字（规范 §3.3 三件套）。
 * 主值（如 #12a150）白底仅 3.37:1，只能作图形；文字必须用这一组。
 */
export const TONE_TEXT = {
  gray: 'var(--slate-600)',
  ok: 'var(--ok-text)',
  warn: 'var(--warn-text)',
  serious: 'var(--serious-text)',
  crit: 'var(--crit-text)',
  info: 'var(--info-text)',
  brand: 'var(--brand-d)'
}

export const ROLE = {
  USER: 'USER',
  ORG: 'ORG',
  PLATFORM_ADMIN: 'PLATFORM_ADMIN',
  SYS_ADMIN: 'SYS_ADMIN'
}

export const ROLE_LABEL = {
  USER: '普通用户',
  ORG: '公益组织',
  PLATFORM_ADMIN: '平台管理员',
  SYS_ADMIN: '系统管理员'
}

/** 项目状态 */
export const PROJECT_STATUS = {
  DRAFT: { label: '草稿', tone: 'gray' },
  PENDING_REVIEW: { label: '待审核', tone: 'warn' },
  REJECTED: { label: '已驳回', tone: 'crit' },
  PUBLISHING: { label: '上链中', tone: 'info' },
  PUBLISHED: { label: '募捐中', tone: 'ok' },
  CLOSED: { label: '已结束', tone: 'gray' }
}

/** 捐赠状态 */
export const DONATION_STATUS = {
  PENDING: { label: '上链确认中', tone: 'info' },
  CONFIRMED: { label: '已上链', tone: 'ok' },
  FAILED: { label: '上链失败', tone: 'crit' }
}

/** 支出状态 */
export const EXPENSE_STATUS = {
  PENDING_REVIEW: { label: '待审核', tone: 'warn' },
  APPROVED: { label: '待上链', tone: 'info' },
  REJECTED: { label: '已驳回', tone: 'crit' },
  CONFIRMED: { label: '已上链', tone: 'ok' },
  FAILED: { label: '上链失败', tone: 'crit' },
  REVERSED: { label: '已冲销', tone: 'gray' }
}

/** 上链任务状态（管理后台用） */
export const CHAIN_TASK_STATUS = {
  PENDING: { label: '待投递', tone: 'gray' },
  SENDING: { label: '投递中', tone: 'info' },
  RETRY_WAIT: { label: '等待重试', tone: 'warn' },
  SUCCESS: { label: '成功', tone: 'ok' },
  DEAD: { label: '需人工处理', tone: 'crit' }
}

/**
 * 链上核验结果（API 返回 result 字段）
 * 四种结果必须分别渲染，不能用「是否通过」布尔值（文档 7.2 · API-31）
 */
export const CHAIN_RESULT = {
  MATCHED: { label: '链上一致', tone: 'ok', desc: '数据库记录与链上存证完全匹配' },
  MISMATCHED: { label: '数据不一致', tone: 'crit', desc: '链上摘要与重新计算的摘要不同，记录可能被篡改' },
  NOT_ON_CHAIN: { label: '尚未上链', tone: 'warn', desc: '该记录还在上链队列中，请稍后重试' },
  OFFCHAIN_MISSING: { label: '链上有、库中无', tone: 'serious', desc: '链上存在此存证，但数据库中找不到对应记录' }
}

/** 项目分类 */
export const PROJECT_CATEGORY = {
  EDU: '教育助学',
  MEDICAL: '医疗救助',
  POVERTY: '扶贫济困',
  DISASTER: '灾害救援',
  OTHER: '其他公益'
}

/** 支出分类 */
export const EXPENSE_CATEGORY = {
  SUPPLIES: '物资采购',
  MEDICAL: '医疗支出',
  TRAVEL: '差旅运输',
  SERVICE: '服务费用',
  OTHER: '其他'
}

/** 兼容未知枚举：永远返回可渲染对象，避免页面出现 undefined */
export function statusMeta(dict, code) {
  return dict[code] || { label: code || '未知', tone: 'gray' }
}

export function toneColor(tone) {
  return TONES[tone] || TONES.gray
}

/** 浅底上的文字色（对比度达标） */
export function toneTextColor(tone) {
  return TONE_TEXT[tone] || TONE_TEXT.gray
}

/** 捐赠支付方式（当前仅模拟支付，占位） */
export const PAY_METHODS = [
  { value: 'MOCK', label: '模拟支付' }
]
