/**
 * Mock 适配器（后端未就绪时的占位实现）
 *
 * 目的：接口契约（文档 7.4）已定，前端可以先按契约开发页面与交互。
 * 切换到真实后端：把 .env 的 VITE_USE_MOCK 改为 false，业务代码零改动。
 *
 * 已模拟的两个关键行为，必须在 mock 里保留，否则前端逻辑无法验证：
 * 1. 幂等：同一 Idempotency-Key 重复提交返回首次结果，不新增记录；
 * 2. 异步上链：创建捐赠后先返回 PENDING，数秒后才变 CONFIRMED（前端轮询据此更新）。
 */

const LATENCY = 260

/** 演示数据与 db/seed.sql 的 5 个项目保持一致，避免视觉稿与真实数据对不上 */
const PROJECTS = [
  {
    projectNo: 'PRJ20261120000001',
    title: '山区儿童助学计划',
    summary: '为云南怒江三所村小的 320 名学生提供一年的学杂费与过冬物资。',
    content:
      '怒江州福贡县地处峡谷深处，学生上下学需步行 1-2 小时山路。当地家庭年收入普遍低于 8000 元，学杂费与过冬衣物是主要负担。\n\n本项目覆盖三所村小共 320 名学生，按每人每年 156 元的标准发放学杂费补助，并为每人配发一套过冬物资（棉衣、手套、棉被）。\n\n所有款项由平台按月拨付，每笔支出均上传采购凭证并在链上存证，捐赠人可随时核验。',
    orgName: '云岭公益基金会',
    categoryCode: 'EDU',
    targetAmount: 10000000,
    raisedAmount: 5000000,
    spentAmount: 1800000,
    donorCount: 5,
    status: 'PUBLISHED',
    startAt: '2026-11-20T01:00:00Z',
    endAt: '2027-02-28T15:59:00Z',
    coverColor: 'slate',
    progressList: [
      { title: '完成三所村小实地走访', content: '已确认 320 名学生名单，公示于项目页附件。', createdAt: '2026-11-26T02:20:00Z' },
      { title: '首批过冬物资已发放', content: '棉衣 320 套、棉被 320 床已完成发放，签收单已存证。', createdAt: '2026-11-30T06:10:00Z' }
    ]
  },
  {
    projectNo: 'PRJ20261125000002',
    title: '乡村小学净水设备改造',
    summary: '为贵州毕节 4 所乡村小学安装反渗透净水设备，解决 780 名师生饮水安全问题。',
    content:
      '当地地下水硬度与氟含量偏高，学生长期饮用后出现牙齿发黄等问题。\n\n项目计划为 4 所学校各安装一套 0.5 吨/小时反渗透净水设备，含三年滤芯更换服务。设备采购、安装、验收全过程在链上留痕。',
    orgName: '黔行助学服务中心',
    categoryCode: 'MEDICAL',
    targetAmount: 5000000,
    raisedAmount: 2400000,
    spentAmount: 1200000,
    donorCount: 3,
    status: 'PUBLISHED',
    startAt: '2026-11-25T01:00:00Z',
    endAt: '2027-01-31T15:59:00Z',
    coverColor: 'slate',
    progressList: [
      { title: '两所学校设备已安装调试完成', content: '出水水质检测报告已上传，符合 GB 5749-2022 标准。', createdAt: '2026-11-28T03:00:00Z' }
    ]
  },
  {
    projectNo: 'PRJ20261128000003',
    title: '城市流浪动物冬季救助',
    summary: '为市区 6 个救助点的 210 只流浪猫狗提供冬季饲料与驱虫服务。',
    content:
      '冬季是流浪动物死亡率最高的季节。本项目与 6 个社区救助点合作，按月配送饲料并安排一次集中驱虫。\n\n每笔饲料采购与医疗支出均上传发票与现场照片，链上可查。',
    orgName: '黔行助学服务中心',
    categoryCode: 'OTHER',
    targetAmount: 3000000,
    raisedAmount: 800000,
    spentAmount: 0,
    donorCount: 2,
    status: 'PUBLISHED',
    startAt: '2026-11-28T01:00:00Z',
    endAt: '2026-12-31T15:59:00Z',
    coverColor: 'slate',
    progressList: []
  },
  {
    projectNo: 'PRJ20261201000004',
    title: '乡村小学图书角建设',
    summary: '为 12 所村小各建一个 500 册规模的图书角。',
    content: '项目处于草稿状态，尚未提交审核。',
    orgName: '黔行助学服务中心',
    categoryCode: 'EDU',
    targetAmount: 4000000,
    raisedAmount: 0,
    spentAmount: 0,
    donorCount: 0,
    status: 'DRAFT',
    startAt: '2026-12-10T01:00:00Z',
    endAt: '2027-03-10T15:59:00Z',
    coverColor: 'slate',
    progressList: []
  },
  {
    projectNo: 'PRJ20261201000005',
    title: '孤寡老人冬季物资包',
    summary: '为 200 户独居老人配送米面油与取暖物资。',
    content: '项目已提交审核，等待平台管理员核验材料。',
    orgName: '云岭公益基金会',
    categoryCode: 'POVERTY',
    targetAmount: 3000000,
    raisedAmount: 0,
    spentAmount: 0,
    donorCount: 0,
    status: 'PENDING_REVIEW',
    startAt: '2026-12-05T01:00:00Z',
    endAt: '2027-03-05T15:59:00Z',
    coverColor: 'slate',
    progressList: []
  },
  {
    // 被驳回样本：组织端要能看到「驳回原因」并改后重提
    projectNo: 'PRJ20261205000006',
    title: '困境儿童心理陪伴计划',
    summary: '为 120 名困境儿童提供为期半年的每周一次心理陪伴服务。',
    content: '项目拟与本地 3 家社工机构合作，由持证心理咨询师提供一对一陪伴。',
    orgName: '黔行助学服务中心',
    categoryCode: 'OTHER',
    targetAmount: 2000000,
    raisedAmount: 0,
    spentAmount: 0,
    donorCount: 0,
    status: 'REJECTED',
    reviewRemark: '缺少合作机构的资质证明与咨询师执业证书，请补充材料后重新提交。',
    startAt: '2026-12-10T01:00:00Z',
    endAt: '2027-06-10T15:59:00Z',
    coverColor: 'slate',
    progressList: []
  },
  {
    // 已结束样本：验证「结束后仍可查流水、不可再捐」
    projectNo: 'PRJ20261207000007',
    title: '社区老人助餐计划',
    summary: '为 3 个社区共 150 位独居老人提供为期两个月的午间助餐。',
    content: '项目已完成执行并结项，资金流水与结项报告均可在项目页查看。',
    orgName: '黔行助学服务中心',
    categoryCode: 'POVERTY',
    targetAmount: 1000000,
    raisedAmount: 900000,
    spentAmount: 600000,
    donorCount: 2,
    status: 'CLOSED',
    startAt: '2026-10-01T01:00:00Z',
    endAt: '2026-12-01T15:59:00Z',
    coverColor: 'slate',
    progressList: [
      { title: '助餐服务结项', content: '累计供餐 4,860 份，结项报告与支出凭证已归档。', createdAt: '2026-12-02T02:00:00Z' }
    ]
  }
]

/**
 * 捐赠种子。金额之和必须等于对应项目的 raisedAmount，
 * 否则资金流向页的「累计捐赠」与流水明细加起来对不上，演示时一眼就被看出来。
 */
const DONATION_SEED = [
  { donationNo: 'DNT20261121000001', projectNo: 'PRJ20261120000001', amount: 500000, donorName: '林**', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-11-21T04:00:00Z', txHash: '0x8f2a4c1d9e3b7a5f6c8d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b' },
  { donationNo: 'DNT20261121000002', projectNo: 'PRJ20261120000001', amount: 100000, donorName: '匿名用户', isAnonymous: true, status: 'CONFIRMED', donatedAt: '2026-11-21T06:12:00Z', txHash: '0x1a2b3c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b' },
  { donationNo: 'DNT20261124000003', projectNo: 'PRJ20261120000001', amount: 1500000, donorName: '周**', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-11-24T02:36:00Z', txHash: '0x4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e' },
  { donationNo: 'DNT20261128000004', projectNo: 'PRJ20261120000001', amount: 2000000, donorName: '爱心企业 A', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-11-28T08:05:00Z', txHash: '0x5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f' },
  { donationNo: 'DNT20261203000005', projectNo: 'PRJ20261120000001', amount: 900000, donorName: '陈**', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-12-03T11:20:00Z', txHash: '0x6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f7a' },
  { donationNo: 'DNT20261123000006', projectNo: 'PRJ20261125000002', amount: 300000, donorName: '陈**', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-11-23T02:30:00Z', txHash: '0x2b3c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c' },
  { donationNo: 'DNT20261127000007', projectNo: 'PRJ20261125000002', amount: 1200000, donorName: '爱心企业 B', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-11-27T06:40:00Z', txHash: '0x7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f7a8b' },
  { donationNo: 'DNT20261202000008', projectNo: 'PRJ20261125000002', amount: 900000, donorName: '吴**', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-12-02T03:15:00Z', txHash: '0x8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f7a8b9c' },
  { donationNo: 'DNT20261125000009', projectNo: 'PRJ20261128000003', amount: 50000, donorName: '王**', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-11-25T09:45:00Z', txHash: '0x3c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d' },
  { donationNo: 'DNT20261206000010', projectNo: 'PRJ20261128000003', amount: 750000, donorName: '赵**', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-12-06T05:05:00Z', txHash: '0x9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f7a8b9c0d' },
  { donationNo: 'DNT20261005000011', projectNo: 'PRJ20261207000007', amount: 500000, donorName: '郑**', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-10-05T03:10:00Z', txHash: '0xad0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e' },
  { donationNo: 'DNT20261020000012', projectNo: 'PRJ20261207000007', amount: 400000, donorName: '匿名用户', isAnonymous: true, status: 'CONFIRMED', donatedAt: '2026-10-20T07:45:00Z', txHash: '0xbe1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f' }
]

/**
 * 支出种子。同一项目的分类金额之和必须等于该项目的 spentAmount，
 * 这样「支出分类占比」环形图与顶部「累计支出」才自洽（口径见文档 6.6.3）。
 */
const EXPENSE_SEED = [
  { expenseNo: 'EXP20261124000001', projectNo: 'PRJ20261120000001', categoryCode: 'SUPPLIES', amount: 1080000, purpose: '首批过冬物资采购（棉衣 320 套）', status: 'CONFIRMED', occurredAt: '2026-11-24T03:20:00Z', txHash: '0xaa1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b' },
  { expenseNo: 'EXP20261127000002', projectNo: 'PRJ20261120000001', categoryCode: 'SERVICE', amount: 450000, purpose: '物资运输与发放服务费', status: 'CONFIRMED', occurredAt: '2026-11-27T06:10:00Z', txHash: '0xbb2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c' },
  { expenseNo: 'EXP20261130000003', projectNo: 'PRJ20261120000001', categoryCode: 'TRAVEL', amount: 270000, purpose: '志愿者往返怒江差旅', status: 'CONFIRMED', occurredAt: '2026-11-30T02:40:00Z', txHash: '0xcc3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d' },
  { expenseNo: 'EXP20261128000004', projectNo: 'PRJ20261125000002', categoryCode: 'SUPPLIES', amount: 800000, purpose: '净水设备主机采购（2 套）', status: 'CONFIRMED', occurredAt: '2026-11-28T05:00:00Z', txHash: '0xdd4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e' },
  { expenseNo: 'EXP20261201000005', projectNo: 'PRJ20261125000002', categoryCode: 'SERVICE', amount: 400000, purpose: '设备安装与水质检测服务', status: 'CONFIRMED', occurredAt: '2026-12-01T07:30:00Z', txHash: '0xee5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f' },
  { expenseNo: 'EXP20261101000006', projectNo: 'PRJ20261207000007', categoryCode: 'SUPPLIES', amount: 600000, purpose: '助餐食材集中采购（两个月）', status: 'CONFIRMED', occurredAt: '2026-11-01T02:15:00Z', txHash: '0xcf2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a' }
]

const USERS = {
  'donor@demo.com': {
    id: 5,
    username: 'donor@demo.com',
    nickname: '林小善',
    roleCode: 'USER',
    avatarUrl: '',
    email: 'donor@demo.com',
    phone: '138****0001',
    permissions: ['project:read', 'donation:create', 'donation:read:self']
  },
  'org@demo.com': {
    id: 4,
    username: 'org@demo.com',
    nickname: '黔行助学服务中心',
    roleCode: 'ORG',
    avatarUrl: '',
    orgName: '黔行助学服务中心',
    email: 'org@demo.com',
    permissions: ['project:read', 'project:write', 'expense:create', 'expense:read:self']
  },
  'admin@demo.com': {
    id: 2,
    username: 'admin@demo.com',
    nickname: '李运营',
    roleCode: 'PLATFORM_ADMIN',
    avatarUrl: '',
    email: 'admin@demo.com',
    permissions: ['project:read', 'project:review', 'expense:review', 'donation:read:all']
  }
}

const PASSWORDS = { 'donor@demo.com': 'Demo@123456', 'org@demo.com': 'Demo@123456', 'admin@demo.com': 'Demo@123456' }

/* ---------------- 内存状态 ---------------- */

const donations = [...DONATION_SEED]
const expenses = [...EXPENSE_SEED]
const idempotencyIndex = new Map()
const seq = { donation: 1000, project: 100, expense: 2000 }
/** 上传的文件（Mock 只记元数据，不存内容）：id -> FileVO */
const files = new Map()

/* ---------------- 演示态持久化 ----------------
 * Mock 是纯内存态，整页刷新（切账号、按 F5）就会回到初始种子。
 * 答辩演示时「组织提交 → 换成管理员审核」必然要切账号或刷新，
 * 不持久化就会看到「刚提交的支出不见了」。这里挂到 sessionStorage：
 * 同标签页刷新保留，关掉标签页自动清空，不影响真实种子数据。
 */
const STATE_KEY = 'cc.mock.state.v1'

function restoreState() {
  try {
    const raw = sessionStorage.getItem(STATE_KEY)
    if (!raw) return
    const saved = JSON.parse(raw)
    if (Array.isArray(saved.projects) && saved.projects.length) {
      PROJECTS.splice(0, PROJECTS.length, ...saved.projects)
    }
    if (Array.isArray(saved.expenses)) expenses.splice(0, expenses.length, ...saved.expenses)
    if (Array.isArray(saved.donations)) donations.splice(0, donations.length, ...saved.donations)
    if (saved.seq) Object.assign(seq, saved.seq)
    if (Array.isArray(saved.files)) saved.files.forEach(([id, vo]) => files.set(id, vo))
  } catch {
    // 字段结构变更（开发期）时忽略旧快照，退回种子数据
  }
}

function persistState() {
  try {
    sessionStorage.setItem(STATE_KEY, JSON.stringify({
      projects: PROJECTS,
      expenses,
      donations,
      seq,
      files: [...files.entries()]
    }))
  } catch {
    // 超配额（浏览器隐私模式）时静默降级为纯内存
  }
}

restoreState()

const delay = (ms) => new Promise((r) => setTimeout(r, ms))
const ok = (data, message = 'ok') => ({ code: '0', message, data, requestId: crypto.randomUUID?.() || 'mock', timestamp: new Date().toISOString() })
const fail = (code, message) => ({ code, message, data: null, requestId: 'mock', timestamp: new Date().toISOString() })

/** 当前登录用户（Mock 用 token 里编码的邮箱反查，不信任 localStorage 里的 user 对象） */
function currentUser() {
  const token = localStorage.getItem('cc.accessToken') || ''
  const email = token.startsWith('mock.') ? decodeURIComponent(atob(token.split('.')[1])) : ''
  return USERS[email] || null
}

/** 项目单号：PRJ + yyyyMMdd + 6 位序号（与后端 BizNoGenerator 同格式） */
function nextProjectNo() {
  seq.project += 1
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `PRJ${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}${String(seq.project).padStart(6, '0')}`
}

/** 组织名：Mock 的组织账号用 orgName，缺省回落到昵称 */
function orgNameOf(user) {
  return user?.orgName || user?.nickname || ''
}

/** 项目表单校验（对齐后端 ProjectUpsertReq 的约束，让前端能提前看到同样的错误） */
function validateProjectPayload(data) {
  if (!data?.title?.trim()) return fail('ERR-10002', '项目标题不能为空')
  if (!data?.summary?.trim()) return fail('ERR-10002', '项目简介不能为空')
  if (!data?.content?.trim()) return fail('ERR-10002', '项目详情不能为空')
  const amount = Number(data?.targetAmount)
  if (!Number.isFinite(amount) || amount < 100) return fail('ERR-40004', '目标金额最低 1 元')
  if (amount > 100000000) return fail('ERR-40004', '目标金额最高 100 万元')
  const start = new Date(data?.startAt).getTime()
  const end = new Date(data?.endAt).getTime()
  if (!Number.isFinite(start) || !Number.isFinite(end)) return fail('ERR-40005', '起止时间不完整')
  if (end <= start) return fail('ERR-40005', '结束时间必须晚于开始时间')
  return null
}

/** 支出单号：EXP + yyyyMMdd + 6 位序号（与后端 BizNoGenerator 同格式） */
function nextExpenseNo() {
  seq.expense += 1
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `EXP${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}${String(seq.expense).padStart(6, '0')}`
}

/** 某项目的在途支出（PENDING_REVIEW / APPROVED / FAILED），与后端口径一致 */
function inFlightOf(projectNo) {
  return expenses
    .filter((e) => e.projectNo === projectNo && e.recordType !== 'REVERSAL')
    .filter((e) => ['PENDING_REVIEW', 'APPROVED', 'FAILED'].includes(e.status))
    .reduce((sum, e) => sum + e.amount, 0)
}

/** 可申请额度 = 已筹 − 已支出 − 在途 */
function availableOf(project) {
  return project.raisedAmount - project.spentAmount - inFlightOf(project.projectNo)
}

/** 支出 VO：补项目标题、组织名与凭证，字段与后端 ExpenseVO 对齐 */
function expenseVO(e) {
  const project = PROJECTS.find((p) => p.projectNo === e.projectNo)
  const proof = e.proofFileId ? files.get(e.proofFileId) : null
  return {
    expenseNo: e.expenseNo,
    projectNo: e.projectNo,
    projectTitle: project?.title || '',
    orgName: project?.orgName || '',
    recordType: e.recordType || 'EXPENSE',
    reversalOfId: e.reversalOfId ?? null,
    amount: e.amount,
    categoryCode: e.categoryCode,
    purpose: e.purpose,
    occurredAt: e.occurredAt,
    status: e.status,
    reviewRemark: e.reviewRemark ?? null,
    reviewedAt: e.reviewedAt ?? null,
    proofSha256: e.proofSha256 || '0'.repeat(64),
    proof: proof
      ? {
          fileId: proof.id,
          originalName: proof.originalName,
          mimeType: proof.mimeType,
          sizeBytes: proof.sizeBytes,
          sha256: proof.sha256
        }
      : null,
    chain: e.txHash
      ? { recordKey: `0x${e.expenseNo.toLowerCase()}`, txHash: e.txHash, blockNumber: 1024, confirmedAt: e.occurredAt }
      : null
  }
}

/** 项目 VO：补 availableAmount（后端为生成列 raised − spent），列表与详情都要有 */
function projectVO(p) {
  return { ...p, availableAmount: Math.max(p.raisedAmount - p.spentAmount, 0) }
}

function nextDonationNo() {
  seq.donation += 1
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `DNT${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}${String(seq.donation).padStart(6, '0')}`
}

function paginate(list, page = 1, size = 12) {
  const p = Number(page) || 1
  const s = Number(size) || 12
  const start = (p - 1) * s
  return {
    list: list.slice(start, start + s),
    page: p,
    size: s,
    total: list.length,
    pages: Math.ceil(list.length / s) || 0
  }
}

/** 找到第一个匹配的规则 */
function match(routes, method, path) {
  for (const [pattern, handlers] of Object.entries(routes)) {
    const keys = []
    const regex = new RegExp(
      '^' +
        pattern.replace(/:[^/]+/g, (m) => {
          keys.push(m.slice(1))
          return '([^/]+)'
        }) +
        '$'
    )
    const m = path.match(regex)
    if (!m) continue
    const handler = handlers[method]
    if (!handler) continue
    const params = {}
    keys.forEach((k, i) => {
      params[k] = decodeURIComponent(m[i + 1])
    })
    return { handler, params }
  }
  return null
}

/**
 * 项目已确认资金流水（字段名严格对齐后端 FundFlowVO：
 * bizNo / happenedAt / party / txHash / status，页面才能 Mock 与真后端共用）
 */
function fundFlowOf(projectNo) {
  const inflow = donations
    .filter((d) => d.projectNo === projectNo && d.status === 'CONFIRMED')
    .map((d) => ({
      recordType: 'DONATION',
      bizNo: d.donationNo,
      amount: d.amount,
      happenedAt: d.donatedAt,
      party: d.isAnonymous ? '匿名捐赠人' : d.donorName,
      txHash: d.txHash,
      donorRef: null,
      status: d.status
    }))

  const outflow = expenses
    .filter((e) => e.projectNo === projectNo && ['CONFIRMED', 'REVERSED'].includes(e.status))
    .map((e) => ({
      recordType: 'EXPENSE',
      bizNo: e.expenseNo,
      amount: e.amount,
      happenedAt: e.occurredAt,
      party: e.purpose,
      txHash: e.txHash,
      donorRef: null,
      status: e.status
    }))

  return [...inflow, ...outflow].sort((a, b) => (a.happenedAt < b.happenedAt ? 1 : -1))
}

/** 支出分类汇总（对齐后端 ProjectTraceVO.expenseByCategory） */
function categorySummary(projectNo) {
  const map = new Map()
  expenses
    .filter((e) => e.projectNo === projectNo && e.status === 'CONFIRMED')
    .forEach((e) => {
      const code = e.categoryCode || 'OTHER'
      const item = map.get(code) || { categoryCode: code, amount: 0, count: 0 }
      item.amount += e.amount
      item.count += 1
      map.set(code, item)
    })
  return [...map.values()].sort((a, b) => b.amount - a.amount)
}

/* ---------------- 路由表 ---------------- */

const routes = {
  /* ---------------- 管理端项目审核（API-31/32） ---------------- */
  '/api/admin/projects': {
    GET: ({ params }) => {
      const me = currentUser()
      if (!me || !['PLATFORM_ADMIN', 'SYS_ADMIN'].includes(me.roleCode)) {
        return fail('ERR-40301', '需要管理员权限')
      }
      let list = [...PROJECTS]
      if (params?.status) list = list.filter((p) => p.status === params.status)
      if (params?.keyword) list = list.filter((p) => p.title.includes(String(params.keyword)))
      // 待审优先：审核页先把活干了，再看待处理的
      list.sort((a, b) => {
        const pa = a.status === 'PENDING_REVIEW' ? 0 : 1
        const pb = b.status === 'PENDING_REVIEW' ? 0 : 1
        return pa !== pb ? pa - pb : (a.projectNo < b.projectNo ? 1 : -1)
      })
      const pageData = paginate(list, params?.page, params?.size ?? params?.pageSize)
      return ok({ ...pageData, list: pageData.list.map(projectVO) })
    }
  },
  '/api/admin/projects/:projectNo/review': {
    POST: ({ params, data }) => {
      const me = currentUser()
      if (!me || !['PLATFORM_ADMIN', 'SYS_ADMIN'].includes(me.roleCode)) {
        return fail('ERR-40301', '需要管理员权限')
      }
      const project = PROJECTS.find((p) => p.projectNo === params.projectNo)
      if (!project) return fail('ERR-20001', '项目不存在')
      if (project.status !== 'PENDING_REVIEW') {
        return fail('ERR-30001', `当前状态 ${project.status} 不允许审核`)
      }
      const approved = Boolean(data?.approved)
      if (!approved && !data?.remark?.trim()) {
        return fail('ERR-30004', '驳回时必须填写审核意见')
      }
      project.reviewRemark = data?.remark?.trim() || null
      project.reviewedAt = new Date().toISOString()
      if (!approved) {
        project.status = 'REJECTED'
        return ok({ projectNo: project.projectNo, status: 'REJECTED' })
      }
      project.status = 'PUBLISHING'
      // 模拟异步上链：1.2s 后变 PUBLISHED（与后端 Outbox 调度效果一致）
      setTimeout(() => {
        project.status = 'PUBLISHED'
        project.publishTxHash = `0x${Math.random().toString(16).slice(2).padEnd(64, '0').slice(0, 64)}`
        persistState()
      }, 1200)
      return ok({
        projectNo: project.projectNo,
        status: 'PUBLISHING',
        hint: '已通过审核，项目正在上链存证，完成后自动开始募捐'
      })
    }
  },

  /* ---------------- 文件上传（API-74） ---------------- */
  '/api/files': {
    POST: ({ formData }) => {
      const me = currentUser()
      if (!me) return fail('ERR-10002', '登录已过期')
      const file = formData?.get?.('file')
      if (!file) return fail('ERR-10002', '文件不能为空')
      const bizType = formData.get('bizType') || 'EXPENSE_PROOF'
      const ext = (file.name.split('.').pop() || '').toLowerCase()
      if (!['jpg', 'jpeg', 'png', 'webp', 'pdf'].includes(ext)) {
        return fail('ERR-50001', '仅支持 jpg/jpeg/png/webp/pdf 格式')
      }
      if (file.size > 5 * 1024 * 1024) return fail('ERR-50003', '文件超过 5MB')
      // 假摘要：Mock 里不真算哈希，但形状与后端一致（64 位小写 hex），
      // 且每次不同——固定规律的假值在演示时一眼就能看出不是真摘要
      let sha = ''
      for (let i = 0; i < 64; i += 1) sha += '0123456789abcdef'[Math.floor(Math.random() * 16)]
      seq.file = (seq.file || 3000) + 1
      const vo = {
        id: seq.file,
        bizType,
        bizId: null,
        originalName: file.name,
        ext,
        mimeType: ext === 'pdf' ? 'application/pdf' : `image/${ext === 'jpg' ? 'jpeg' : ext}`,
        sizeBytes: file.size,
        sha256: sha,
        uploadedAt: new Date().toISOString()
      }
      files.set(vo.id, vo)
      return ok(vo)
    }
  },

  /* ---------------- 组织端支出（API-50~52） ---------------- */
  '/api/org/expenses': {
    GET: ({ params }) => {
      const me = currentUser()
      if (!me) return fail('ERR-10002', '登录已过期')
      const myProjectNos = PROJECTS.filter((p) => p.orgName === orgNameOf(me)).map((p) => p.projectNo)
      let list = expenses.filter((e) => myProjectNos.includes(e.projectNo))
      if (params?.projectNo) list = list.filter((e) => e.projectNo === params.projectNo)
      if (params?.status) list = list.filter((e) => e.status === params.status)
      const sorted = [...list].sort((a, b) => (a.expenseNo < b.expenseNo ? 1 : -1))
      const page = paginate(sorted, params?.page, params?.size ?? params?.pageSize)
      return ok({ ...page, list: page.list.map(expenseVO) })
    },
    POST: ({ data }) => {
      const me = currentUser()
      if (!me) return fail('ERR-10002', '登录已过期')
      const project = PROJECTS.find((p) => p.projectNo === data?.projectNo)
      if (!project) return fail('ERR-20001', '项目不存在')
      if (project.orgName !== orgNameOf(me)) return fail('ERR-40301', '无权操作该项目')
      if (!['PUBLISHED', 'CLOSED'].includes(project.status)) {
        return fail('ERR-30001', `当前状态 ${project.status} 不允许提交支出`)
      }
      const amount = Number(data?.amount)
      if (!Number.isFinite(amount) || amount <= 0) return fail('ERR-10002', '支出金额必须大于 0')
      const left = availableOf(project)
      if (amount > left) {
        return fail('ERR-40102', `可用余额不足：可申请 ${left} 分，本次申请 ${amount} 分`)
      }
      if (!data?.purpose?.trim()) return fail('ERR-10002', '用途说明不能为空')
      if (!data?.occurredAt) return fail('ERR-10002', '发生时间不能为空')

      let proofSha = (data.proofSha256 || '').toLowerCase() || '0'.repeat(64)
      if (data.proofFileId) {
        const proof = files.get(Number(data.proofFileId))
        if (!proof) return fail('ERR-30002', '凭证文件不存在，请重新上传')
        proofSha = proof.sha256 // 以服务端文件摘要为准
      }

      const record = {
        expenseNo: nextExpenseNo(),
        projectNo: project.projectNo,
        recordType: 'EXPENSE',
        amount,
        categoryCode: data.categoryCode,
        purpose: data.purpose.trim(),
        occurredAt: data.occurredAt,
        status: 'PENDING_REVIEW',
        proofSha256: proofSha,
        proofFileId: data.proofFileId || null,
        id: Date.now()
      }
      expenses.unshift(record)
      if (data.proofFileId) {
        const proof = files.get(Number(data.proofFileId))
        if (proof) files.set(proof.id, { ...proof, bizId: record.id })
      }
      return ok(expenseVO(record))
    }
  },
  '/api/org/expenses/:expenseNo': {
    GET: ({ params }) => {
      const me = currentUser()
      if (!me) return fail('ERR-10002', '登录已过期')
      const record = expenses.find((e) => e.expenseNo === params.expenseNo)
      if (!record) return fail('ERR-30002', '支出记录不存在')
      const project = PROJECTS.find((p) => p.projectNo === record.projectNo)
      if (project?.orgName !== orgNameOf(me)) return fail('ERR-40301', '无权查看该支出')
      return ok(expenseVO(record))
    }
  },

  /* ---------------- 管理端支出（API-53~55） ---------------- */
  '/api/admin/expenses': {
    GET: ({ params }) => {
      const me = currentUser()
      if (!me || !['PLATFORM_ADMIN', 'SYS_ADMIN'].includes(me.roleCode)) {
        return fail('ERR-40301', '需要管理员权限')
      }
      let list = [...expenses]
      if (params?.status) list = list.filter((e) => e.status === params.status)
      // 待审的排最前，其余按单号倒序（审核页要先干活）
      list.sort((a, b) => {
        const pa = a.status === 'PENDING_REVIEW' ? 0 : 1
        const pb = b.status === 'PENDING_REVIEW' ? 0 : 1
        if (pa !== pb) return pa - pb
        return a.expenseNo < b.expenseNo ? 1 : -1
      })
      const page = paginate(list, params?.page, params?.size ?? params?.pageSize)
      return ok({ ...page, list: page.list.map(expenseVO) })
    }
  },
  '/api/admin/expenses/:expenseNo/review': {
    POST: ({ params, data }) => {
      const me = currentUser()
      if (!me || !['PLATFORM_ADMIN', 'SYS_ADMIN'].includes(me.roleCode)) {
        return fail('ERR-40301', '需要管理员权限')
      }
      const record = expenses.find((e) => e.expenseNo === params.expenseNo)
      if (!record) return fail('ERR-30002', '支出记录不存在')
      if (record.status !== 'PENDING_REVIEW') {
        return fail('ERR-30001', `当前状态 ${record.status} 不允许审核`)
      }
      const approved = Boolean(data?.approved)
      if (!approved && !data?.remark?.trim()) {
        return fail('ERR-10002', '驳回时必须填写审核意见')
      }
      record.reviewRemark = data?.remark?.trim() || null
      record.reviewedAt = new Date().toISOString()
      if (!approved) {
        record.status = 'REJECTED'
        return ok({ expenseNo: record.expenseNo, status: 'REJECTED' })
      }
      // 通过时重新校验余额（模拟后端第二道校验）
      const project = PROJECTS.find((p) => p.projectNo === record.projectNo)
      if (record.amount > availableOf(project) + record.amount) {
        return fail('ERR-40102', '可用余额不足，无法通过审核')
      }
      record.status = 'APPROVED'
      // 模拟异步上链：1.2s 后变 CONFIRMED 并累加项目已支出
      setTimeout(() => {
        record.status = 'CONFIRMED'
        record.txHash = `0x${Math.random().toString(16).slice(2).padEnd(64, '0').slice(0, 64)}`
        project.spentAmount += record.amount
        // 异步回写也要落快照，否则刷新后停在「待上链」
        persistState()
      }, 1200)
      return ok({ expenseNo: record.expenseNo, status: 'APPROVED', hint: '等待链上记账确认' })
    }
  },
  '/api/admin/expenses/:expenseNo/reverse': {
    POST: ({ params, data }) => {
      const me = currentUser()
      if (!me || !['PLATFORM_ADMIN', 'SYS_ADMIN'].includes(me.roleCode)) {
        return fail('ERR-40301', '需要管理员权限')
      }
      const record = expenses.find((e) => e.expenseNo === params.expenseNo)
      if (!record) return fail('ERR-30002', '支出记录不存在')
      if (record.recordType === 'REVERSAL') return fail('ERR-40104', '冲销记录不可再冲销')
      if (record.status !== 'CONFIRMED') return fail('ERR-40104', '仅已上链的支出可冲销')
      if (!data?.reason?.trim()) return fail('ERR-10002', '冲销必须填写原因')
      const reversal = {
        id: Date.now(),
        expenseNo: nextExpenseNo().replace('EXP', 'REV'),
        projectNo: record.projectNo,
        recordType: 'REVERSAL',
        reversalOfId: record.id,
        amount: record.amount,
        categoryCode: record.categoryCode,
        purpose: `冲销 ${record.expenseNo}: ${data.reason.trim()}`,
        occurredAt: new Date().toISOString(),
        status: 'CONFIRMED',
        txHash: `0x${Math.random().toString(16).slice(2).padEnd(64, '0').slice(0, 64)}`
      }
      record.status = 'REVERSED'
      expenses.unshift(reversal)
      const project = PROJECTS.find((p) => p.projectNo === record.projectNo)
      if (project) project.spentAmount = Math.max(project.spentAmount - record.amount, 0)
      return ok({ reversalNo: reversal.expenseNo, status: 'CONFIRMED' })
    }
  },

  /* ---------------- 组织端（API-25~30） ---------------- */
  '/api/org/projects': {
    GET: ({ params }) => {
      const me = currentUser()
      if (!me) return fail('ERR-10002', '登录已过期')
      const org = orgNameOf(me)
      let list = PROJECTS.filter((p) => p.orgName === org)
      if (params?.status) list = list.filter((p) => p.status === params.status)
      if (params?.keyword) list = list.filter((p) => p.title.includes(String(params.keyword)))
      const pageData = paginate(list, params?.page, params?.size ?? params?.pageSize)
      return ok({ ...pageData, list: pageData.list.map(projectVO) })
    },
    POST: ({ data }) => {
      const me = currentUser()
      if (!me) return fail('ERR-10002', '登录已过期')
      const invalid = validateProjectPayload(data)
      if (invalid) return invalid
      const project = {
        projectNo: nextProjectNo(),
        title: data.title.trim(),
        summary: data.summary.trim(),
        content: data.content,
        coverUrl: data.coverUrl || '',
        categoryCode: data.categoryCode || 'OTHER',
        targetAmount: Number(data.targetAmount),
        startAt: data.startAt,
        endAt: data.endAt,
        orgName: orgNameOf(me),
        raisedAmount: 0,
        spentAmount: 0,
        donorCount: 0,
        status: 'DRAFT',
        coverColor: 'slate',
        progressList: []
      }
      PROJECTS.unshift(project)
      return ok(project)
    }
  },
  '/api/org/projects/:projectNo': {
    PUT: ({ params, data }) => {
      const me = currentUser()
      if (!me) return fail('ERR-10002', '登录已过期')
      const project = PROJECTS.find(
        (p) => p.projectNo === params.projectNo && p.orgName === orgNameOf(me)
      )
      if (!project) return fail('ERR-20001', '项目不存在')
      if (!['DRAFT', 'REJECTED'].includes(project.status)) {
        return fail('ERR-30001', `当前状态 ${project.status} 不允许编辑（仅草稿/被驳回可改）`)
      }
      const invalid = validateProjectPayload(data)
      if (invalid) return invalid
      Object.assign(project, {
        title: data.title.trim(),
        summary: data.summary.trim(),
        content: data.content,
        coverUrl: data.coverUrl || '',
        categoryCode: data.categoryCode || 'OTHER',
        targetAmount: Number(data.targetAmount),
        startAt: data.startAt,
        endAt: data.endAt
      })
      return ok(project)
    },
    DELETE: ({ params }) => {
      const me = currentUser()
      if (!me) return fail('ERR-10002', '登录已过期')
      const index = PROJECTS.findIndex(
        (p) => p.projectNo === params.projectNo && p.orgName === orgNameOf(me)
      )
      if (index < 0) return fail('ERR-20001', '项目不存在')
      if (PROJECTS[index].status !== 'DRAFT') return fail('ERR-40008', '仅草稿可以删除')
      PROJECTS.splice(index, 1)
      return ok(null)
    }
  },
  '/api/org/projects/:projectNo/submit': {
    POST: ({ params }) => {
      const me = currentUser()
      if (!me) return fail('ERR-10002', '登录已过期')
      const project = PROJECTS.find(
        (p) => p.projectNo === params.projectNo && p.orgName === orgNameOf(me)
      )
      if (!project) return fail('ERR-20001', '项目不存在')
      if (!['DRAFT', 'REJECTED'].includes(project.status)) {
        return fail('ERR-30001', '当前状态不允许提交审核')
      }
      project.status = 'PENDING_REVIEW'
      project.submittedAt = new Date().toISOString()
      return ok(project)
    }
  },
  '/api/org/projects/:projectNo/progress': {
    POST: ({ params, data }) => {
      const me = currentUser()
      if (!me) return fail('ERR-10002', '登录已过期')
      const project = PROJECTS.find(
        (p) => p.projectNo === params.projectNo && p.orgName === orgNameOf(me)
      )
      if (!project) return fail('ERR-20001', '项目不存在')
      if (!['PUBLISHED', 'CLOSED'].includes(project.status)) {
        return fail('ERR-30001', '项目未发布，不能发布进度')
      }
      if (!data?.title?.trim() || !data?.content?.trim()) {
        return fail('ERR-10002', '进度标题和内容不能为空')
      }
      project.progressList = project.progressList || []
      project.progressList.unshift({
        title: data.title.trim(),
        content: data.content.trim(),
        progressPercent: data.progressPercent ?? 0,
        createdAt: new Date().toISOString()
      })
      return ok(null)
    }
  },

  '/api/auth/login': {
    POST: ({ data }) => {
      const email = (data?.username || '').trim()
      const user = USERS[email]
      if (!user || PASSWORDS[email] !== data?.password) {
        return fail('ERR-10001', '账号或密码错误')
      }
      return ok({
        accessToken: `mock.${btoa(encodeURIComponent(email))}.token`,
        tokenType: 'Bearer',
        expiresIn: 7200,
        user
      })
    }
  },
  '/api/auth/me': {
    GET: () => {
      const user = currentUser()
      return user ? ok(user) : fail('ERR-10002', '登录已过期')
    }
  },
  '/api/stats/overview': {
    GET: () => {
      const published = PROJECTS.filter((p) => p.status === 'PUBLISHED')
      return ok({
        totalRaised: PROJECTS.reduce((s, p) => s + p.raisedAmount, 0),
        totalSpent: PROJECTS.reduce((s, p) => s + p.spentAmount, 0),
        donationCount: donations.length + 38,
        projectCount: PROJECTS.length,
        publishedCount: published.length,
        chainRecordCount: donations.length + 42,
        donorCount: 42,
        orgCount: 2
      })
    }
  },
  '/api/stats/trend': {
    GET: ({ params }) => {
      const days = Number(params?.days) || 14
      const list = Array.from({ length: days }, (_, i) => {
        const d = new Date()
        d.setDate(d.getDate() - (days - 1 - i))
        return {
          date: d.toISOString().slice(0, 10),
          amount: Math.round((0.4 + Math.abs(Math.sin(i * 1.7)) * 0.9) * 420000),
          count: 1 + ((i * 3) % 5)
        }
      })
      return ok(list)
    }
  },
  '/api/stats/projects/rank': {
    GET: () => {
      const list = PROJECTS.filter((p) => p.status === 'PUBLISHED')
        .sort((a, b) => b.raisedAmount - a.raisedAmount)
        .map((p) => ({ projectNo: p.projectNo, title: p.title, raisedAmount: p.raisedAmount }))
      return ok(list)
    }
  },
  '/api/projects': {
    GET: ({ params }) => {
      let list = PROJECTS.filter((p) => ['PUBLISHED', 'CLOSED'].includes(p.status))
      if (params?.categoryCode && params.categoryCode !== 'ALL') {
        list = list.filter((p) => p.categoryCode === params.categoryCode)
      }
      if (params?.keyword) {
        const kw = String(params.keyword)
        list = list.filter((p) => p.title.includes(kw) || p.orgName.includes(kw))
      }
      if (params?.status) list = list.filter((p) => p.status === params.status)
      const pageData = paginate(list, params?.page, params?.size ?? params?.pageSize)
      return ok({ ...pageData, list: pageData.list.map(projectVO) })
    }
  },
  '/api/projects/:projectNo': {
    GET: ({ params }) => {
      const p = PROJECTS.find((x) => x.projectNo === params.projectNo)
      return p ? ok(projectVO(p)) : fail('ERR-20001', '项目不存在')
    }
  },
  '/api/projects/:projectNo/records': {
    GET: ({ params }) => {
      let list = fundFlowOf(params.projectNo)
      if (params?.direction === 'IN') list = list.filter((r) => r.recordType !== 'EXPENSE')
      if (params?.direction === 'OUT') list = list.filter((r) => r.recordType === 'EXPENSE')
      return ok(paginate(list, params?.page, params?.size ?? params?.pageSize))
    }
  },
  '/api/projects/:projectNo/trace': {
    GET: ({ params }) => {
      const p = PROJECTS.find((x) => x.projectNo === params.projectNo)
      if (!p) return fail('ERR-20001', '项目不存在')
      const confirmed = fundFlowOf(p.projectNo).filter((r) => r.recordType === 'EXPENSE')
      return ok({
        projectNo: p.projectNo,
        title: p.title,
        targetAmount: p.targetAmount,
        raisedAmount: p.raisedAmount,
        spentAmount: p.spentAmount,
        availableAmount: p.raisedAmount - p.spentAmount,
        inFlightAmount: 0,
        donationCount: p.donorCount,
        expenseCount: confirmed.length,
        expenseByCategory: categorySummary(p.projectNo)
      })
    }
  },
  '/api/projects/:projectNo/progress': {
    GET: ({ params }) => {
      const p = PROJECTS.find((x) => x.projectNo === params.projectNo)
      return ok(p?.progressList || [])
    }
  },
  '/api/donations': {
    POST: ({ data, idempotencyKey }) => {
      if (!idempotencyKey) return fail('ERR-40005', '幂等键缺失')

      // 幂等：同一 Key 重复提交，返回首次结果（HTTP 仍 202）
      if (idempotencyIndex.has(idempotencyKey)) {
        const no = idempotencyIndex.get(idempotencyKey)
        const existing = donations.find((d) => d.donationNo === no)
        return ok({
          donationNo: existing.donationNo,
          status: existing.status,
          amount: existing.amount,
          digest: existing.digest,
          pollAfterMs: 1500,
          pollUrl: `/api/donations/${existing.donationNo}`,
          idempotentReplay: true
        })
      }

      const project = PROJECTS.find((p) => p.projectNo === data?.projectNo)
      if (!project) return fail('ERR-20001', '项目不存在')
      if (project.status !== 'PUBLISHED') return fail('ERR-40002', '项目已结束，无法捐赠')

      const amount = Number(data?.amount)
      if (!Number.isFinite(amount) || amount <= 0) return fail('ERR-40001', '捐赠金额必须大于 0')
      if (amount < 100) return fail('ERR-40001', '捐赠金额不得低于 1 元')

      const donationNo = nextDonationNo()
      const record = {
        donationNo,
        projectNo: project.projectNo,
        amount,
        donorName: '林小善',
        isAnonymous: !!data?.isAnonymous,
        status: 'PENDING',
        donatedAt: new Date().toISOString(),
        digest: 'mock-digest-' + donationNo,
        txHash: null
      }
      donations.unshift(record)
      idempotencyIndex.set(idempotencyKey, donationNo)

      // 模拟异步上链：3 秒后转为 CONFIRMED 并生成交易哈希
      setTimeout(() => {
        record.status = 'CONFIRMED'
        record.txHash = '0x' + Array.from({ length: 64 }, () => '0123456789abcdef'[Math.floor(Math.random() * 16)]).join('')
      }, 3000)

      return ok({
        donationNo,
        status: 'PENDING',
        amount,
        digest: record.digest,
        pollAfterMs: 1500,
        pollUrl: `/api/donations/${donationNo}`
      })
    }
  },
  '/api/donations/:donationNo': {
    GET: ({ params }) => {
      const d = donations.find((x) => x.donationNo === params.donationNo)
      if (!d) return fail('ERR-40001', '捐赠记录不存在')
      return ok({
        donationNo: d.donationNo,
        projectNo: d.projectNo,
        projectTitle: PROJECTS.find((p) => p.projectNo === d.projectNo)?.title,
        amount: d.amount,
        status: d.status,
        donatedAt: d.donatedAt,
        digest: d.digest,
        txHash: d.txHash,
        blockNumber: d.txHash ? 128 + donations.indexOf(d) : null,
        isAnonymous: d.isAnonymous
      })
    }
  },
  '/api/users/me/donations': {
    GET: ({ params }) => {
      const list = donations
        .filter((d) => d.projectNo)
        .map((d) => ({
          donationNo: d.donationNo,
          projectNo: d.projectNo,
          projectTitle: PROJECTS.find((p) => p.projectNo === d.projectNo)?.title,
          amount: d.amount,
          status: d.status,
          donatedAt: d.donatedAt,
          txHash: d.txHash
        }))
      return ok(paginate(list, params?.page, params?.size ?? params?.pageSize))
    }
  },
  '/api/chain/verify': {
    GET: ({ params }) => {
      const { recordType = 'DONATION', bizNo } = params || {}
      const found = donations.find((d) => d.donationNo === bizNo)
      if (recordType === 'DONATION' && !found) {
        return ok({ result: 'NOT_ON_CHAIN', recordType, bizNo, message: '未找到该记录' })
      }
      if (found && found.status === 'PENDING') {
        return ok({
          result: 'NOT_ON_CHAIN',
          recordType,
          bizNo,
          offChainDigest: found.digest,
          onChainDigest: null,
          checkedAt: new Date().toISOString(),
          message: '该记录正在上链，请稍后重试'
        })
      }
      return ok({
        result: 'MATCHED',
        recordType,
        bizNo,
        offChainDigest: found?.digest || 'demo-digest',
        onChainDigest: found?.digest || 'demo-digest',
        onChainRecordedAt: found?.donatedAt || new Date().toISOString(),
        checkedAt: new Date().toISOString(),
        message: '数据与链上存证一致'
      })
    }
  },
  '/api/chain/transactions': {
    GET: ({ params }) => {
      const list = donations
        .filter((d) => d.txHash)
        .map((d) => ({
          txHash: d.txHash,
          recordType: 'DONATION',
          bizNo: d.donationNo,
          amount: d.amount,
          blockNumber: 120 + donations.indexOf(d),
          recordedAt: d.donatedAt
        }))
      return ok(paginate(list, params?.page, params?.size ?? params?.pageSize))
    }
  }
}

/** 模拟网络延迟后返回统一响应体 */
export async function mockAdapter({ url, method = 'GET', params, data, formData, idempotencyKey }) {
  await delay(LATENCY + Math.random() * 180)
  const path = url.split('?')[0]
  const hit = match(routes, method.toUpperCase(), path)
  if (!hit) {
    return fail('MOCK_NOT_FOUND', `Mock 未实现该接口：${method} ${path}`)
  }
  const result = hit.handler({ params: { ...params, ...hit.params }, data, formData, idempotencyKey })
  // 只有写操作需要落快照，读接口不动状态
  if (method.toUpperCase() !== 'GET' && result?.code === '0') persistState()
  return result
}

export function isMockEnabled() {
  return String(import.meta.env.VITE_USE_MOCK) === 'true'
}
