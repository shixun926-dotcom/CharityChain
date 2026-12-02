# 前端工程说明

Vue 3 SPA，与后端通过 REST/JSON 通信。设计与配色遵循根目录 [设计规范.md](../设计规范.md)（Slate 单色系）。

## 启动

```bash
npm install
npm run dev        # http://localhost:5173，/api 自动代理到 :8080
npm run build      # 产物在 dist/
npm run smoke      # 端到端冒烟（需先 npm run dev，另开终端执行）
```

## Mock 与真实后端

`.env.development` 中 `VITE_USE_MOCK`：

| 值 | 行为 |
|---|---|
| `true`（当前） | 走 `src/api/mock.js`，数据与 `db/seed.sql` 对齐，含**幂等重放**与**异步上链（3 秒后 PENDING→CONFIRMED）** |
| `false` | 走真实后端，业务代码零改动 |

切换只改这一个变量。接口路径、请求体、响应体严格按设计文档 7.4，Mock 与真实实现可以互相替换。

## 设计规范的落地方式

**核心约束：组件里不允许出现 hex 色值。** 颜色一律走 `src/styles/tokens.css` 的变量，否则换肤与统一调整会失效（规范 §9.4）。

| 规范条目 | 落地位置 |
|---|---|
| §9.1 CSS 令牌（Slate 11 档 / 语义三件套 / 阴影） | `src/styles/tokens.css`，原样照抄，仅补充间距与字号 |
| 覆盖 Element Plus 默认蓝色主题 | `src/styles/element.css`，`--el-color-primary` 改为 slate-900 |
| §5.3 按钮层级 | 主按钮 slate-900 实心；危险按钮**白底红字红边**（`.el-button--danger` 已覆盖） |
| §5.5 状态标签三件套 | `components/StatusTag.vue`：统一 `--slate-100` 底 + `--slate-700` 字 + 6px 语义圆点 |
| §5.8 指标卡 | `components/StatCard.vue`：统一 slate 色相，靠图标与文案区分，**不用红橙蓝绿** |
| §5.9 图表 | `components/charts/TrendChart.vue`：单序列只用 slate，禁彩虹色 |
| §5.7 深色侧栏 | `layouts/DarkShell.vue`：渐变 + 同色系光晕，选中态**实心白底 + slate-900 字 + 投影** |
| §7.3 语义色不能当正文 | `utils/constants.js` 的 `TONE_TEXT` 提供「文字深值」，如 `--ok` 只用于图形，文字用 `--ok-text` |

### 新增页面时的四条自检

1. 有没有直接写 `#xxxxxx`？→ 改为令牌变量。
2. 是否一屏出现了两个主按钮？→ 只保留一个 `type="primary"`。
3. 状态是不是只靠颜色表达？→ 用 `StatusTag`，文字必须写明状态。
4. 语义主值是否被用作正文？→ 文字用 `--*-text` 系列（如 `--ok-text`）。

### 已知的规范偏差（有意为之）

| 位置 | 偏差 | 理由 |
|---|---|---|
| 登录页左侧品牌区 | 深色占约 47% 宽，超过 §5.1 的「深色区 ≤ 视口 1/3」 | 登录页为品牌识别页，整屏深色是通行做法（规范 §3.5 也把登录页列入深色场景） |

## 目录

```
src/
├── api/            # 接口层，与文档 7.4 一一对应
│   ├── request.js  # 唯一允许出现 HTTP 细节的地方
│   └── mock.js     # 后端未就绪时的契约实现
├── components/     # StatusTag / MoneyText / StatCard / ProjectCard / ChainStatus ...
├── layouts/        # PublicLayout / OrgLayout / AdminLayout（+ DarkShell）
├── router/         # 路由与守卫（登录态、角色）
├── stores/         # auth（token、用户、权限点）
├── styles/         # tokens → base → element（顺序不可换）
├── utils/          # money（分↔元）/ datetime（UTC→本地）/ constants（状态字典）
└── views/          # public / auth / user / org / admin
```

## 三条容易踩的约定

**1. 金额一律用「分」传输。** 展示用 `MoneyText`，入参是分；提交前用 `yuanToFen()` 转回分。后端不信任前端，会重新校验。

**2. 幂等键必须在点击那一刻生成。**
```js
if (!idempotencyKey) idempotencyKey = uuid()   // 只生成一次，失败重试复用
```
绝不能放在请求拦截器里自动生成——那样每次重试都是新 key，四层幂等的第一层直接失效（文档 5.8）。

**3. PENDING 不等于失败。** 刚提交的捐赠是「上链确认中」，不是「未上链」也不是「验证失败」。`ChainStatus` 与核验页都按四种结果分别渲染，不要退化成布尔值。

## 冒烟测试覆盖

`scripts/smoke.mjs` 用真实 Edge 浏览器验证 17 项，重点在前后端分离的衔接点而非「页面能否打开」：

- 未登录访问 `/admin/dashboard` → 守卫重定向到 `/login`
- 真实输入账号密码 → token 与用户信息写入 localStorage → 跳转对应角色首页
- 侧栏选中态实际计算样式为 `rgb(255,255,255)` 底 + `rgb(15,23,42)` 字
- 项目详情 → 捐赠弹窗 → 提交 → 轮询至「已上链」
- 控制台无 JS 错误、无 404 资源
