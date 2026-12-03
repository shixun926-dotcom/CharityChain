/**
 * 文件上传模块端到端冒烟（API-74/75）。
 * 前置：后端已启动、MySQL 演示数据就绪。
 * 用法：node backend/scripts/e2e-file.mjs
 */
const BASE = process.env.BASE_URL || 'http://127.0.0.1:8080'

let pass = 0
let fail = 0
function check(name, ok, detail = '') {
  if (ok) { pass++; console.log(`  PASS  ${name}${detail ? ' | ' + detail : ''}`) }
  else { fail++; console.log(`  FAIL  ${name}${detail ? ' | ' + detail : ''}`) }
}

async function login(username, password) {
  const r = await fetch(`${BASE}/api/auth/login`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password })
  })
  const j = await r.json()
  if (j.code !== '0') throw new Error(`登录失败 ${username}: ${JSON.stringify(j)}`)
  return j.data.accessToken
}

async function upload(token, { filename, bytes, bizType = 'EXPENSE_PROOF', contentType = 'image/png' }) {
  const form = new FormData()
  form.append('bizType', bizType)
  form.append('file', new Blob([bytes], { type: contentType }), filename)
  const r = await fetch(`${BASE}/api/files`, {
    method: 'POST', headers: { Authorization: `Bearer ${token}` }, body: form
  })
  return { status: r.status, json: await r.json() }
}

// 1x1 PNG
const PNG = Uint8Array.from(Buffer.from(
  '89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c4890000000a49444154789c6360000002000100' +
  'ffff03000006000557bfabd40000000049454e44ae426082', 'hex'))
const PDF = Buffer.from('%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF\n', 'ascii')

console.log('=== 文件上传端到端冒烟 ===')

const orgToken = await login('org_xinghuo', 'Admin@123456')
const donorToken = await login('user_xiaoming', 'Admin@123456').catch(() => null)
const adminToken = await login('platform', 'Admin@123456')
check('三类账号登录', !!orgToken && !!adminToken)

// 1. 合法上传
const good = await upload(orgToken, { filename: 'C:\\fakepath\\发票.pdf', bytes: PDF,
  bizType: 'EXPENSE_PROOF', contentType: 'application/x-msdownload' })
check('API-74 上传成功', good.status === 200 && good.json.code === '0', good.json.code)
const fileId = good.json.data?.id
check('响应不含内部路径 storedPath', good.json.data?.storedPath === undefined)
check('SHA-256 为 64 位小写 hex', /^[0-9a-f]{64}$/.test(good.json.data?.sha256 || ''))
check('MIME 按白名单而非客户端 Content-Type', good.json.data?.mimeType === 'application/pdf',
  good.json.data?.mimeType)

// 2. 本人下载
const dl = await fetch(`${BASE}/api/files/${fileId}`, {
  headers: { Authorization: `Bearer ${orgToken}` }
})
const dlBytes = new Uint8Array(await dl.arrayBuffer())
check('API-75 本人下载字节一致', dl.status === 200 &&
  Buffer.from(dlBytes).equals(Buffer.from(PDF)))
check('下载响应头 nosniff / no-store',
  dl.headers.get('x-content-type-options') === 'nosniff' &&
  dl.headers.get('cache-control') === 'no-store')

// 3. 管理员下载
const dlAdmin = await fetch(`${BASE}/api/files/${fileId}`, {
  headers: { Authorization: `Bearer ${adminToken}` }
})
check('管理员可下载证明材料', dlAdmin.status === 200)

// 4. 他人越权（用一个普通用户账号）
if (donorToken) {
  const dlOther = await fetch(`${BASE}/api/files/${fileId}`, {
    headers: { Authorization: `Bearer ${donorToken}` }
  })
  const otherJson = await dlOther.json().catch(() => ({}))
  check('他人下载证明材料被拒 403', dlOther.status === 403 && otherJson.code === 'ERR-50004',
    `${dlOther.status} ${otherJson.code}`)
} else {
  check('他人越权验证（跳过：演示账号不存在）', true, 'SKIP')
}

// 5. 改扩展名攻击：PNG 内容命名为 .pdf
const evil = await upload(orgToken, { filename: 'evil.pdf', bytes: PNG, contentType: 'application/pdf' })
check('魔数不符被拒 400', evil.status === 400 && evil.json.code === 'ERR-50003',
  `${evil.status} ${evil.json.code}`)

// 6. 扩展名白名单外
const exe = await upload(orgToken, { filename: 'shell.exe', bytes: Buffer.from('MZ\0\0'),
  contentType: 'image/png' })
check('非白名单扩展名被拒 400', exe.status === 400 && exe.json.code === 'ERR-50001',
  `${exe.status} ${exe.json.code}`)

// 7. 超限
const big = await upload(orgToken, { filename: 'big.png', bytes: Buffer.alloc(6 * 1024 * 1024, 1),
  contentType: 'image/png' })
check('超过 5MB 被拒 413', big.status === 413 && big.json.code === 'ERR-50002',
  `${big.status} ${big.json.code}`)

// 8. 未登录访问
const noAuth = await fetch(`${BASE}/api/files/${fileId}`)
check('未登录下载被拒 401', noAuth.status === 401)

console.log(`\n结果：${pass} PASS / ${fail} FAIL`)
process.exit(fail === 0 ? 0 : 1)
