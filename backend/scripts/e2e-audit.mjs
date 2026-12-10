/**
 * 操作日志端到端冒烟（API-76 + F-SY-03）。
 * 前置：后端已启动、MySQL 演示数据就绪。
 * 用法：node backend/scripts/e2e-audit.mjs
 */
const BASE = process.env.BASE_URL || 'http://127.0.0.1:8080'

let pass = 0, fail = 0
function check(name, ok, detail = '') {
  if (ok) { pass++; console.log(`  PASS  ${name}${detail ? ' | ' + detail : ''}`) }
  else { fail++; console.log(`  FAIL  ${name}${detail ? ' | ' + detail : ''}`) }
}

async function call(method, path, { token, body, requestId } = {}) {
  const headers = { 'Content-Type': 'application/json' }
  if (token) headers.Authorization = `Bearer ${token}`
  if (requestId) headers['X-Request-Id'] = requestId
  const r = await fetch(BASE + path, { method, headers, body: body ? JSON.stringify(body) : undefined })
  return { status: r.status, responseId: r.headers.get('x-request-id'), json: await r.json().catch(() => ({})) }
}

console.log('=== 操作日志端到端冒烟 ===')

// 1. 成功登录（应产生 USER_LOGIN 成功日志）
const traceLogin = 'e2e-audit-login-0001'
const login = await call('POST', '/api/auth/login', {
  body: { username: 'sysadmin', password: 'Admin@123456' }, requestId: traceLogin
})
check('管理员登录成功', login.status === 200 && login.json.code === '0')
const adminToken = login.json.data?.accessToken
check('X-Request-Id 头体一致', login.responseId === traceLogin && login.json.requestId === traceLogin,
  `${login.responseId} / ${login.json.requestId}`)

// 2. 失败登录（应产生 USER_LOGIN 失败日志，ERR-20001）
const traceFail = 'e2e-audit-fail-0002'
const badLogin = await call('POST', '/api/auth/login', {
  body: { username: 'sysadmin', password: 'WrongPassword9933' }, requestId: traceFail
})
check('错误密码返回 401 + ERR-20001', badLogin.status === 401 && badLogin.json.code === 'ERR-20001')

// 3. 组织创建项目（应产生 PROJECT_CREATE）
const orgLogin = await call('POST', '/api/auth/login', {
  body: { username: 'org_xinghuo', password: 'Admin@123456' }
})
const orgToken = orgLogin.json.data?.accessToken
const traceCreate = 'e2e-audit-create-0003'
const created = await call('POST', '/api/org/projects', {
  token: orgToken, requestId: traceCreate,
  body: {
    title: '审计冒烟项目', summary: 's', content: 'c', categoryCode: 'EDU', targetAmount: 100000,
    startAt: new Date(Date.now() - 3600e3).toISOString(),
    endAt: new Date(Date.now() + 30 * 86400e3).toISOString()
  }
})
check('组织创建项目成功', created.status === 200 && created.json.code === '0', created.json.code)

// 4. 查询日志（API-76）
const logs = await call('GET', '/api/sys/logs?page=1&size=50', { token: adminToken })
check('API-76 查询成功', logs.status === 200 && logs.json.code === '0', logs.json.code)
const list = logs.json.data?.list || []

const byTrace = (t) => list.find(x => x.requestId === t)
check('成功登录日志已记录', !!byTrace(traceLogin) && byTrace(traceLogin).success === true)
check('登录日志动作/资源正确', byTrace(traceLogin)?.action === 'USER_LOGIN' &&
  byTrace(traceLogin)?.resourceType === 'USER')
check('失败登录日志已记录且 errorCode 正确', byTrace(traceFail)?.success === false &&
  byTrace(traceFail)?.errorCode === 'ERR-20001')
check('项目创建日志已记录', byTrace(traceCreate)?.action === 'PROJECT_CREATE' &&
  byTrace(traceCreate)?.success === true)

// 5. 脱敏断言：detail 中不能出现任何明文密码
const allDetail = list.map(x => x.detail || '').join('|')
check('密码不明文入日志', !allDetail.includes('Admin@123456') &&
  !allDetail.includes('WrongPassword9933') && !allDetail.includes('SuperSecret'))
check('日志包含脱敏标记', allDetail.includes('password=***') || allDetail.includes('password=******'))

// 6. 日志时间格式为东八区 ISO-8601
check('时间格式带 +08:00（DATETIME(3) 允许毫秒）', /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d{1,3})?\+08:00$/.test(
  byTrace(traceLogin)?.createdAt || ''))

// 7. 筛选：只看失败
const failures = await call('GET', '/api/sys/logs?page=1&size=50&success=false', { token: adminToken })
check('失败筛选生效', failures.status === 200 &&
  (failures.json.data?.list || []).every(x => x.success === false))

// 8. 越权：组织访问 SYS_ADMIN 接口
const denied = await call('GET', '/api/sys/logs', { token: orgToken })
check('组织访问日志被拒 403', denied.status === 403 && denied.json.code === 'ERR-20100')

// 9. 清理：删除本轮创建的草稿项目
if (created.json.data?.projectNo) {
  await call('DELETE', `/api/org/projects/${created.json.data.projectNo}`, { token: orgToken })
}

console.log(`\n结果：${pass} PASS / ${fail} FAIL`)
process.exit(fail === 0 ? 0 : 1)
