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
    donorCount: 28,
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
    donorCount: 11,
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
    donorCount: 3,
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
  }
]

const DONATION_SEED = [
  { donationNo: 'DNT20261121000001', projectNo: 'PRJ20261120000001', amount: 500000, donorName: '林**', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-11-21T04:00:00Z', txHash: '0x8f2a4c1d9e3b7a5f6c8d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b' },
  { donationNo: 'DNT20261121000002', projectNo: 'PRJ20261120000001', amount: 100000, donorName: '匿名用户', isAnonymous: true, status: 'CONFIRMED', donatedAt: '2026-11-21T06:12:00Z', txHash: '0x1a2b3c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b' },
  { donationNo: 'DNT20261123000005', projectNo: 'PRJ20261125000002', amount: 300000, donorName: '陈**', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-11-23T02:30:00Z', txHash: '0x2b3c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c' },
  { donationNo: 'DNT20261125000008', projectNo: 'PRJ20261128000003', amount: 50000, donorName: '王**', isAnonymous: false, status: 'CONFIRMED', donatedAt: '2026-11-25T09:45:00Z', txHash: '0x3c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d' }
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
const idempotencyIndex = new Map()
const seq = { donation: 1000 }

const delay = (ms) => new Promise((r) => setTimeout(r, ms))
const ok = (data, message = 'ok') => ({ code: '0', message, data, requestId: crypto.randomUUID?.() || 'mock', timestamp: new Date().toISOString() })
const fail = (code, message) => ({ code, message, data: null, requestId: 'mock', timestamp: new Date().toISOString() })

function nextDonationNo() {
  seq.donation += 1
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `DNT${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}${String(seq.donation).padStart(6, '0')}`
}

function paginate(list, page = 1, pageSize = 12) {
  const p = Number(page) || 1
  const size = Number(pageSize) || 12
  const start = (p - 1) * size
  return { list: list.slice(start, start + size), total: list.length, page: p, pageSize: size }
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

/* ---------------- 路由表 ---------------- */

const routes = {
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
      const token = localStorage.getItem('cc.accessToken') || ''
      const email = token.startsWith('mock.') ? decodeURIComponent(atob(token.split('.')[1])) : ''
      return USERS[email] ? ok(USERS[email]) : fail('ERR-10002', '登录已过期')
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
      return ok(paginate(list, params?.page, params?.pageSize))
    }
  },
  '/api/projects/:projectNo': {
    GET: ({ params }) => {
      const p = PROJECTS.find((x) => x.projectNo === params.projectNo)
      return p ? ok(p) : fail('ERR-20001', '项目不存在')
    }
  },
  '/api/projects/:projectNo/records': {
    GET: ({ params }) => {
      const list = donations
        .filter((d) => d.projectNo === params.projectNo && d.status === 'CONFIRMED')
        .map((d) => ({
          recordNo: d.donationNo,
          recordType: 'DONATION',
          amount: d.amount,
          occurredAt: d.donatedAt,
          counterparty: d.isAnonymous ? '匿名捐赠人' : d.donorName,
          status: 'CONFIRMED'
        }))
      return ok(paginate(list, params?.page, params?.pageSize))
    }
  },
  '/api/projects/:projectNo/trace': {
    GET: ({ params }) => {
      const p = PROJECTS.find((x) => x.projectNo === params.projectNo)
      if (!p) return fail('ERR-20001', '项目不存在')
      return ok({
        projectNo: p.projectNo,
        raisedAmount: p.raisedAmount,
        spentAmount: p.spentAmount,
        availableAmount: p.raisedAmount - p.spentAmount,
        donationCount: p.donorCount,
        expenseCount: p.spentAmount > 0 ? 2 : 0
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
      return ok(paginate(list, params?.page, params?.pageSize))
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
      return ok(paginate(list, params?.page, params?.pageSize))
    }
  }
}

/** 模拟网络延迟后返回统一响应体 */
export async function mockAdapter({ url, method = 'GET', params, data, idempotencyKey }) {
  await delay(LATENCY + Math.random() * 180)
  const path = url.split('?')[0]
  const hit = match(routes, method.toUpperCase(), path)
  if (!hit) {
    return fail('MOCK_NOT_FOUND', `Mock 未实现该接口：${method} ${path}`)
  }
  return hit.handler({ params: { ...params, ...hit.params }, data, idempotencyKey })
}

export function isMockEnabled() {
  return String(import.meta.env.VITE_USE_MOCK) === 'true'
}
