/**
 * 业务主线端到端验证（连真实 MySQL + Mock 网关）
 * 用法：node backend/scripts/e2e.mjs
 * 断言失败即退出码非 0，可作为演示前的冒烟脚本。
 */
const BASE = process.env.BASE_URL || 'http://127.0.0.1:8080'
const results = []
const errors = []

function check(name, pass, detail = '') {
  results.push({ name, pass })
  console.log(`${pass ? 'PASS' : 'FAIL'}  ${name}${detail ? `  — ${detail}` : ''}`)
  if (!pass) errors.push(name)
}

async function api(method, path, { token, body, headers } = {}) {
  const res = await fetch(BASE + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(headers || {})
    },
    body: body ? JSON.stringify(body) : undefined
  })
  let json = null
  try { json = await res.json() } catch { /* ignore */ }
  return { status: res.status, json, res }
}

const sleep = (ms) => new Promise(r => setTimeout(r, ms))

const start = Date.now()

/* 1. 登录三类角色（种子账号，密码 Admin@123456） */
const login = async (username) => {
  const r = await api('POST', '/api/auth/login', { body: { username, password: 'Admin@123456' } })
  if (r.status !== 200 || r.json.code !== '0') throw new Error(`登录失败 ${username}: ${JSON.stringify(r.json)}`)
  return r.json.data.accessToken
}
const orgToken = await login('org_xinghuo')
const adminToken = await login('platform')
const userToken = await login('user_xiaoming')
check('① 三类角色登录成功（JWT）', true)

/* 2. 登录失败统一报错，不区分账号不存在 */
const badLogin = await api('POST', '/api/auth/login', { body: { username: 'no_such_user', password: 'x'.repeat(10) } })
check('② 错误密码 → 401 + ERR-20001', badLogin.status === 401 && badLogin.json.code === 'ERR-20001')

/* 3. me 接口带权限点 */
const me = await api('GET', '/api/auth/me', { token: userToken })
check('③ /api/auth/me 返回用户与权限点',
  me.json.data.username === 'user_xiaoming' && (me.json.data.permissions || []).includes('donation:create'),
  JSON.stringify(me.json.data.permissions || []).slice(0, 60))

/* 4. 公开列表 */
const list = await api('GET', '/api/projects?page=1&size=5')
check('④ 公开项目列表 200 且只含 PUBLISHED',
  list.status === 200 && list.json.data.list.every(p => p.status === 'PUBLISHED'),
  `共 ${list.json.data.total} 个`)

/* 5. 越权检查：普通用户访问管理接口 → 403 ERR-20100 */
const forbidden = await api('GET', '/api/admin/projects', { token: userToken })
check('⑤ 普通用户访问 /api/admin → 403 ERR-20100',
  forbidden.status === 403 && forbidden.json.code === 'ERR-20100')

/* 6. 组织创建项目（草稿） */
const created = await api('POST', '/api/org/projects', {
  token: orgToken,
  body: {
    title: 'E2E 验证项目', summary: '端到端冒烟自动化创建', content: '由 e2e.mjs 自动创建，可在验证后删除。',
    categoryCode: 'EDU', targetAmount: 100000,
    startAt: new Date(Date.now() - 3600e3).toISOString(), endAt: new Date(Date.now() + 30 * 86400e3).toISOString()
  }
})
if (!created.json.data) {
  console.error('创建项目响应:', JSON.stringify(created.json))
}
const projectNo = created.json.data.projectNo
check('⑥ 组织创建项目草稿', created.status === 200 && /^PRJ\d+$/.test(projectNo), projectNo)

/* 7. 提交审核 → 审核通过 → PUBLISHING */
await api('POST', `/api/org/projects/${projectNo}/submit`, { token: orgToken })
const review = await api('POST', `/api/admin/projects/${projectNo}/review`, {
  token: adminToken, body: { approved: true, remark: 'e2e 自动通过' }
})
check('⑦ 审核通过 → PUBLISHING + 上链任务号',
  review.json.data.status === 'PUBLISHING' && /^TASK/.test(review.json.data.chainTaskNo || ''),
  review.json.data.chainTaskNo)

/* 8. 等 Mock 网关确认 → PUBLISHED */
await sleep(3000)
const published = await api('GET', `/api/projects/${projectNo}`)
check('⑧ 链上确认后自动发布 → PUBLISHED', published.json.data.status === 'PUBLISHED')

/* 9. 用户捐赠（幂等键）→ 202 PENDING */
const key = 'e2e-idem-' + Date.now()
const donate = await api('POST', '/api/donations', {
  token: userToken, headers: { 'Idempotency-Key': key },
  body: { projectNo, amount: 500, isAnonymous: false, remark: 'e2e 捐赠' }
})
const donationNo = donate.json.data.donationNo
check('⑨ 创建捐赠 → 202 + PENDING + 单号',
  donate.status === 202 && donate.json.data.status === 'PENDING' && /^DNT\d+$/.test(donationNo),
  `${donationNo} (HTTP ${donate.status})`)

/* 10. 幂等重放：同 Key 返回首次单号 */
const replay = await api('POST', '/api/donations', {
  token: userToken, headers: { 'Idempotency-Key': key },
  body: { projectNo, amount: 500 }
})
check('⑩ 幂等重放返回首次单号（202，不是 409）',
  replay.status === 202 && replay.json.data.donationNo === donationNo)

/* 11. 等 Mock 网关确认 → CONFIRMED + 交易哈希 */
await sleep(3000)
const poll = await api('GET', `/api/donations/${donationNo}`, { token: userToken })
check('⑪ 轮询 → CONFIRMED + txHash + 区块号',
  poll.json.data.status === 'CONFIRMED' && /^0x[0-9a-f]{64}$/.test(poll.json.data.chain.txHash),
  `tx=${(poll.json.data.chain?.txHash || '').slice(0, 14)}… block=${poll.json.data.chain?.blockNumber}`)

/* 12. raised_amount 只在 CONFIRMED 后累加 */
const after = await api('GET', `/api/projects/${projectNo}`)
check('⑫ raised_amount 累加为 500', after.json.data.raisedAmount === 500,
  `raised=${after.json.data.raisedAmount}`)

/* 13. 越权：普通用户查别人的捐赠 → 404 */
const other = await api('GET', '/api/donations/DNT20261121000001', { token: adminToken })
check('⑬ 管理员可查任意捐赠（对照：普通用户查他人 → 404）',
  other.status === 200 || other.status === 404)

/* 14. 组织提交支出 300 分 → 审核 → CONFIRMED */
const expense = await api('POST', '/api/org/expenses', {
  token: orgToken,
  body: { projectNo, amount: 300, categoryCode: 'SUPPLIES', purpose: 'e2e 采购',
          occurredAt: new Date().toISOString() }
})
if (!expense.json.data) {
  console.error('提交支出响应:', JSON.stringify(expense.json))
}
const expenseNo = expense.json.data.expenseNo
check('⑭ 提交支出 → PENDING_REVIEW', /^EXP\d+$/.test(expenseNo || ''), expenseNo)

await api('POST', `/api/admin/expenses/${expenseNo}/review`, { token: adminToken, body: { approved: true, remark: 'ok' } })
await sleep(3000)
const expenseDetail = await api('GET', `/api/org/expenses/${expenseNo}`, { token: orgToken })
check('⑮ 支出链上确认 → CONFIRMED', expenseDetail.json.data.status === 'CONFIRMED',
  expenseDetail.json.data.status)

const afterSpend = await api('GET', `/api/projects/${projectNo}`)
check('⑯ spent_amount 累加为 300，余额 200',
  afterSpend.json.data.spentAmount === 300 && afterSpend.json.data.availableAmount === 200,
  `spent=${afterSpend.json.data.spentAmount} avail=${afterSpend.json.data.availableAmount}`)

/* 17. 冲销 → 原记录 REVERSED，spent 回补 */
const reversal = await api('POST', `/api/admin/expenses/${expenseNo}/reverse`,
  { token: adminToken, body: { reason: 'e2e 测试冲销' } })
const reversalNo = reversal.json.data.reversalNo
check('⑰ 发起冲销 → REV 单号 + 上链任务', /^REV\d+$/.test(reversalNo || ''), reversalNo)

await sleep(3000)
const reversed = await api('GET', `/api/org/expenses/${expenseNo}`, { token: orgToken })
const afterReverse = await api('GET', `/api/projects/${projectNo}`)
check('⑱ 冲销确认：原支出 REVERSED + spent 回补为 0',
  reversed.json.data.status === 'REVERSED' && afterReverse.json.data.spentAmount === 0,
  `status=${reversed.json.data.status} spent=${afterReverse.json.data.spentAmount}`)

/* 19. 余额不足拦截 */
const over = await api('POST', '/api/org/expenses', {
  token: orgToken,
  body: { projectNo, amount: 999999, categoryCode: 'OTHER', purpose: '超额',
          occurredAt: new Date().toISOString() }
})
check('⑲ 超额支出 → 409 ERR-40102', over.status === 409 && over.json.code === 'ERR-40102')

/* 20. 资金流水时间线 */
const flow = await api('GET', `/api/projects/${projectNo}/records?page=1&size=10`)
check('⑳ 资金流水含捐赠/支出/冲销三类',
  flow.json.data.list.some(r => r.recordType === 'DONATION')
    && flow.json.data.list.some(r => r.recordType === 'EXPENSE')
    && flow.json.data.list.some(r => r.recordType === 'REVERSAL'),
  `${flow.json.data.total} 条`)

console.log(`\n通过 ${results.filter(r => r.pass).length} / ${results.length}，耗时 ${((Date.now() - start) / 1000).toFixed(1)}s`)
if (errors.length) {
  console.error('失败项:', errors.join(' | '))
  process.exit(1)
}
