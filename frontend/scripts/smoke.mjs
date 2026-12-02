/**
 * 前端冒烟测试（真实浏览器）
 *
 * 目的：验证前后端分离最易出错的四个衔接点，而不是"页面能不能打开"：
 *   1. 登录 → 拿到 token → 写入 localStorage
 *   2. 路由守卫放行，受保护页面能渲染
 *   3. 深色侧栏选中态与布局正确
 *   4. 控制台无 JS 报错
 *
 * 用法：先 `npm run dev`，另开终端执行 `node scripts/smoke.mjs`
 * 依赖系统已安装的 Edge，不下载 Chromium。
 */
import puppeteer from 'puppeteer-core'
import { mkdirSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { dirname, join } from 'node:path'

const __dirname = dirname(fileURLToPath(import.meta.url))
const SHOT_DIR = join(__dirname, '..', '.shots')
mkdirSync(SHOT_DIR, { recursive: true })

const BASE = process.env.BASE_URL || 'http://localhost:5173'
const EDGE = process.env.EDGE_PATH || 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'

const errors = []
const results = []

function check(name, pass, detail = '') {
  results.push({ name, pass, detail })
  console.log(`${pass ? 'PASS' : 'FAIL'}  ${name}${detail ? `  — ${detail}` : ''}`)
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

const browser = await puppeteer.launch({
  executablePath: EDGE,
  headless: 'new',
  args: ['--disable-gpu', '--window-size=1440,1100']
})

const page = await browser.newPage()
await page.setViewport({ width: 1440, height: 1100, deviceScaleFactor: 1 })

page.on('console', (msg) => {
  if (msg.type() === 'error') errors.push(msg.text())
})
page.on('pageerror', (err) => errors.push(err.message))

const notFound = []
page.on('response', (res) => {
  if (res.status() === 404) notFound.push(res.url())
})

try {
  /* ---------- 1. 未登录访问受保护路由，应被守卫弹回登录页 ---------- */
  await page.goto(`${BASE}/admin/dashboard`, { waitUntil: 'networkidle2' })
  await sleep(600)
  const guardRedirect = await page.evaluate(() => location.pathname)
  check('未登录访问 /admin/dashboard 被重定向到 /login', guardRedirect === '/login', `实际 ${guardRedirect}`)

  /* ---------- 2. 登录（真实输入，触发 v-model） ---------- */
  await page.waitForSelector('.form-wrap input', { timeout: 5000 })
  const inputs = await page.$$('.form-wrap input')
  await inputs[0].click({ clickCount: 3 })
  await inputs[0].type('admin@demo.com')
  await inputs[1].click({ clickCount: 3 })
  await inputs[1].type('Demo@123456')
  await sleep(200)
  await page.click('.submit')
  await sleep(1800)

  const afterLogin = await page.evaluate(() => ({
    path: location.pathname,
    token: localStorage.getItem('cc.accessToken'),
    user: localStorage.getItem('cc.user')
  }))
  check('登录成功后跳转到管理后台', afterLogin.path === '/admin/dashboard', `实际 ${afterLogin.path}`)
  check('accessToken 已持久化', Boolean(afterLogin.token))
  check('用户信息已持久化', Boolean(afterLogin.user))

  /* ---------- 3. 后台渲染与侧栏选中态 ---------- */
  const shell = await page.evaluate(() => {
    const active = document.querySelector('.nav-item.is-active')
    const cs = active ? getComputedStyle(active) : null
    return {
      text: document.body.innerText,
      activeLabel: active?.innerText?.trim() || '',
      activeBg: cs?.backgroundColor || '',
      activeColor: cs?.color || '',
      statCards: document.querySelectorAll('.stat').length
    }
  })
  check('后台标题渲染', shell.text.includes('平台概览'))
  check('侧栏选中项为「平台概览」', shell.activeLabel.includes('平台概览'), shell.activeLabel)
  check('选中态为实心白底', shell.activeBg.replace(/\s/g, '') === 'rgb(255,255,255)', shell.activeBg)
  check('选中态文字为 slate-900', shell.activeColor.replace(/\s/g, '') === 'rgb(15,23,42)', shell.activeColor)
  check('指标卡渲染 4 张', shell.statCards === 4, `${shell.statCards} 张`)

  await page.screenshot({ path: join(SHOT_DIR, 'admin.png') })

  /* ---------- 4. 前台捐赠流程：打开详情 → 弹窗 → 提交 → 轮询上链 ---------- */
  await page.goto(`${BASE}/projects/PRJ20261120000001`, { waitUntil: 'networkidle2' })
  await page
    .waitForFunction(() => document.querySelector('.donate-btn'), { timeout: 10000 })
    .catch(() => null)
  await sleep(300)

  const detail = await page.evaluate(() => ({
    title: document.querySelector('.title')?.innerText || '',
    raised: document.querySelector('.d-amount')?.innerText || ''
  }))
  check('项目详情渲染', detail.title.includes('山区儿童助学计划'), detail.title)
  check('已募集金额与种子数据一致', detail.raised.includes('50,000'), detail.raised)

  await page.click('.donate-btn')
  await page.waitForSelector('.amount-presets', { timeout: 5000 })
  check('捐赠弹窗打开', true)

  // 选择 ¥500 并提交
  await page.evaluate(() => {
    const preset = [...document.querySelectorAll('.preset')].find((b) => b.innerText.includes('500'))
    preset?.click()
  })
  await sleep(200)
  await page.evaluate(() => {
    const btn = [...document.querySelectorAll('.el-dialog__footer button')].find((b) => b.innerText.includes('确认捐赠'))
    btn?.click()
  })

  await page.waitForFunction(() => document.querySelector('.result'), { timeout: 8000 }).catch(() => null)
  await sleep(300)

  // 只检查弹窗内的结果区，避免整页流水表里的单号造成假阳性
  const pendingState = await page.evaluate(() => ({
    text: document.querySelector('.result')?.innerText || '',
    statusText: document.querySelector('.result .chain, .result')?.innerText || ''
  }))
  check('提交后展示捐赠单号', /DNT\d+/.test(pendingState.text), pendingState.text.split('\n')[0] || '')
  check('提交后不误报失败', !pendingState.text.includes('上链失败'), '刚提交时应为「上链确认中」')

  // 等待 mock 的 3 秒上链完成
  await page.waitForFunction(
    () => (document.querySelector('.result')?.innerText || '').includes('已上链'),
    { timeout: 12000 }
  ).catch(() => null)
  const confirmed = await page.evaluate(() => document.querySelector('.result')?.innerText || '')
  check('轮询后状态转为已上链', confirmed.includes('已上链'), confirmed.replace(/\n/g, ' / ').slice(0, 80))

  await page.screenshot({ path: join(SHOT_DIR, 'donate.png') })

  /* ---------- 5. 错误与资源 ---------- */
  const realErrors = errors.filter((e) => !e.includes('favicon'))
  check('控制台无 JS 错误', realErrors.length === 0, realErrors.slice(0, 2).join(' | '))
  const badRes = notFound.filter((u) => !u.includes('favicon'))
  check('无 404 资源', badRes.length === 0, badRes.slice(0, 2).join(' | '))
} catch (err) {
  check('脚本执行未中断', false, err.message)
} finally {
  await browser.close()
}

const failed = results.filter((r) => !r.pass)
console.log(`\n通过 ${results.length - failed.length}/${results.length}`)
process.exit(failed.length ? 1 : 0)
