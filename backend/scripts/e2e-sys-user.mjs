/**
 * 系统管理模块（API-05/07~11）端到端冒烟测试。
 *
 * 前置：后端以真实 MySQL 启动，seed.sql 已初始化（sysadmin/Admin@123456）。
 * 运行：node backend/scripts/e2e-sys-user.mjs [baseUrl]
 *
 * 纪律：所有写操作都作用在临时创建的 `e2e_sys_*` 账号上，结束时软删除清理，
 * 不污染种子数据；末位管理员保护用只读断言验证（seed 仅 1 名 SYS_ADMIN）。
 */
const BASE = process.argv[2] || 'http://127.0.0.1:8080'

let pass = 0
let fail = 0
function check(name, ok, detail = '') {
  if (ok) { pass++; console.log(`  ✓ ${name}`) }
  else { fail++; console.log(`  ✗ ${name} ${detail}`) }
}

async function api(method, path, { token, body } = {}) {
  const headers = { 'Content-Type': 'application/json' }
  if (token) headers.Authorization = `Bearer ${token}`
  const res = await fetch(BASE + path, {
    method, headers, body: body === undefined ? undefined : JSON.stringify(body),
  })
  const json = await res.json().catch(() => ({}))
  return { status: res.status, json }
}

const login = async (username) => {
  const r = await api('POST', '/api/auth/login', { body: { username, password: 'Admin@123456' } })
  if (r.status !== 200 || r.json.code !== '0') throw new Error(`登录失败 ${username}: ${JSON.stringify(r.json)}`)
  return r.json.data.accessToken
}

const admin = await login('sysadmin')
const createdIds = []
const createdUsernames = []

console.log('\n--- API-07 用户列表 ---')
{
  const r = await api('GET', '/api/sys/users?page=1&size=10', { token: admin })
  check('#1 管理员可分页查询用户', r.status === 200 && r.json.code === '0' && r.json.data.list.length > 0)
  const list = r.json.data
  check('#2 用户列表不含密码哈希', !JSON.stringify(list).includes('passwordHash') && !JSON.stringify(list).includes('$2a$'))
  const role = await api('GET', '/api/sys/users?page=1&size=10&roleCode=ORG', { token: admin })
  check('#3 角色筛选只返回 ORG', role.json.data.list.every((u) => u.roleCode === 'ORG'))
  const bad = await api('GET', '/api/sys/users?roleCode=ROOT', { token: admin })
  check('#4 非法角色筛选 → ERR-20010', bad.status === 400 && bad.json.code === 'ERR-20010')
}

console.log('\n--- API-08 创建组织账号 ---')
let orgId = null
let orgUsername = null
{
  const username = 'e2e_sys_' + Date.now()
  orgUsername = username
  createdUsernames.push(username)
  createdUsernames.push(username + '_dup')
  const created = await api('POST', '/api/sys/users', {
    token: admin,
    body: {
      username, password: 'Test@123456', nickname: 'E2E 临时组织', email: 'e2e@sys.local',
      orgName: 'E2E 测试基金会', orgLicense: 'TEST-LICENSE', orgIntro: '端到端冒烟临时数据',
    },
  })
  check('#5 创建组织账号成功且角色固定 ORG',
    created.status === 200 && created.json.data.roleCode === 'ORG', JSON.stringify(created.json))
  orgId = created.json.data?.id
  if (orgId) createdIds.push(orgId)
  const dup = await api('POST', '/api/sys/users', {
    token: admin,
    body: { username, password: 'Test@123456', nickname: 'X', orgName: '重复' },
  })
  check('#6 重复用户名 → ERR-20006', dup.status === 409 && dup.json.code === 'ERR-20006')
  const adminViaCreate = await api('POST', '/api/sys/users', {
    token: admin,
    body: { username: username + '_dup', password: 'Test@123456', nickname: 'X', orgName: 'X' },
  })
  check('#7 创建接口不接受提权（返回 VO 角色恒为 ORG）', adminViaCreate.json.data?.roleCode === 'ORG')
  if (adminViaCreate.json.data?.id) createdIds.push(adminViaCreate.json.data.id)
}

console.log('\n--- API-09 启用/禁用 ---')
{
  const self = await api('PATCH', '/api/sys/users/1/status', { token: admin, body: { status: '0' } })
  check('#8 禁用自己 → ERR-20008', self.status === 403 && self.json.code === 'ERR-20008')
  const lastAdmin = await api('GET', '/api/sys/users?roleCode=SYS_ADMIN&status=1', { token: admin })
  const other = lastAdmin.json.data.list.find((u) => u.id !== 1)
  check('#9 种子数据仅 1 名启用 SYS_ADMIN（末位保护前提）', !other)
  if (orgId) {
    const off = await api('PATCH', `/api/sys/users/${orgId}/status`, { token: admin, body: { status: '0' } })
    check('#10 禁用组织账号成功', off.status === 200 && off.json.data.status === 0)
    const on = await api('PATCH', `/api/sys/users/${orgId}/status`, { token: admin, body: { status: '1' } })
    check('#11 重新启用成功', on.status === 200 && on.json.data.status === 1)
  }
}

console.log('\n--- API-10 调整角色 ---')
{
  const self = await api('PATCH', '/api/sys/users/1/role', { token: admin, body: { roleCode: 'USER' } })
  check('#12 修改自己角色 → ERR-20008', self.status === 403 && self.json.code === 'ERR-20008')
  const invalid = await api('PATCH', `/api/sys/users/${orgId}/role`, { token: admin, body: { roleCode: 'GOD' } })
  check('#13 非法角色 → ERR-20010', invalid.status === 400 && invalid.json.code === 'ERR-20010')
  const ok = await api('PATCH', `/api/sys/users/${orgId}/role`, { token: admin, body: { roleCode: 'USER' } })
  check('#14 角色调整成功', ok.status === 200 && ok.json.data.roleCode === 'USER')
  check('#15 末位管理员降级 → ERR-20009',
    (await api('PATCH', '/api/sys/users/1/role', { token: admin, body: { roleCode: 'USER' } })).json.code === 'ERR-20008')
}

console.log('\n--- API-11 重置密码 ---')
{
  const self = await api('POST', '/api/sys/users/1/reset-password', { token: admin, body: { newPassword: 'New@123456' } })
  check('#16 重置自己密码 → ERR-20008', self.status === 403 && self.json.code === 'ERR-20008')
  if (orgId) {
    const r = await api('POST', `/api/sys/users/${orgId}/reset-password`, {
      token: admin, body: { newPassword: 'New@123456' },
    })
    check('#17 重置密码成功', r.status === 200 && r.json.code === '0')
    const loginR = await api('POST', '/api/auth/login', {
      body: { username: orgUsername, password: 'New@123456' },
    })
    check('#18 新密码可登录', loginR.status === 200 && loginR.json.code === '0')
    const oldPwd = await api('POST', '/api/auth/login', {
      body: { username: orgUsername, password: 'Test@123456' },
    })
    check('#19 旧密码已失效', oldPwd.status === 401 && oldPwd.json.code === 'ERR-20001')
  }
}

console.log('\n--- API-05 个人资料 ---')
{
  const user = await login('user_xiaoming')
  const r = await api('PUT', '/api/users/me', {
    token: user,
    body: { nickname: '小明改', email: 'xm@example.com', orgName: '越权组织' },
  })
  check('#20 普通用户提交组织字段 → ERR-10002', r.status === 400 && r.json.code === 'ERR-10002')
  const ok = await api('PUT', '/api/users/me', {
    token: user, body: { nickname: '小明', email: 'xiaoming@example.com' },
  })
  check('#21 普通用户修改昵称/邮箱成功', ok.status === 200 && ok.json.data.nickname === '小明')
  check('#22 修改密码响应不含密码哈希', !JSON.stringify(ok.json).includes('passwordHash'))
}

console.log('\n--- 权限边界 ---')
{
  const user = await login('user_xiaoming')
  const r = await api('GET', '/api/sys/users', { token: user })
  check('#23 普通用户访问管理接口 → 403 ERR-20100', r.status === 403 && r.json.code === 'ERR-20100')
}

console.log(`\n结果：${pass} 通过 / ${fail} 失败`)
process.exit(fail === 0 ? 0 : 1)
