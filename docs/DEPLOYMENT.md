# 部署指南

> 面向**第一次拿到这个仓库的人**：从一台干净的机器开始，按顺序执行即可跑起来。
>
> 所有命令默认在**项目根目录**执行（即包含 `README.md` 的那一层），除标注了 `cd` 的步骤。
>
> 若只想尽快看到界面，直接跳到 [路径 A](#路径-a只跑前端5-分钟)。

---

## 0. 先搞清楚：这个仓库现在能跑出什么

项目尚未全部开发完成。**四个部分可以独立验证**，其中前端与后端目前还没有真正对接。

| 路径 | 需要什么 | 你能看到什么 | 耗时 |
|---|---|---|---|
| **A 前端** | Node.js | 完整界面：首页、项目列表/详情、捐赠、链上核验、登录、两个后台 | 约 5 分钟 |
| **B 数据库** | MySQL 8 | 11 张表 + 7 账号 / 5 项目 / 42 笔捐赠 / 6 笔支出，并通过 49 项一致性校验 | 约 3 分钟 |
| **C 区块链** | Node.js | 合约编译、26 项单元测试、部署到本地链并拿到合约地址 | 约 8 分钟（首次需下载编译器） |
| **D 后端** | JDK 17+、Maven、MySQL | 191 项测试；启动后跑 **20 项业务链** + **13 项文件** + **14 项操作日志**端到端 | 约 10 分钟 |

> **重要**：后端阶段二已实现业务主线（认证 / 项目 / 捐赠 / 支出 / 上链调度），但要注意两点：
> - 上链走 **Mock 网关**（本地模拟出块，2 秒内确认）；Outbox 调度、状态机、业务回写是真实逻辑，
>   阶段三实现 Web3j 网关后改 `CHAIN_GATEWAY_MODE=web3j` 即切换；
> - 前端默认仍走内置 Mock（`VITE_USE_MOCK=true`），与后端字段命名已对齐，切换只需改环境变量。
>
> 四个路径都不需要真实支付渠道，也不消耗任何真实资产。

---

## 1. 环境要求

### 1.1 版本矩阵

| 依赖 | 最低版本 | 推荐 | 用途 | 不装会怎样 |
|---|---|---|---|---|
| Git | 2.30+ | 最新 | 拉取代码 | 无法 clone |
| Node.js | 18 | **20 LTS 或 22 LTS** | 合约 / 前端 / 数据脚本 | A、C 路径无法执行 |
| JDK | 17 | 17 或 21 | 后端 | D 路径无法执行 |
| Maven | 3.8+ | 3.9 | 后端构建 | D 路径无法执行 |
| MySQL | **8.0.16** | 8.0.30+ | 数据库 | B 路径无法执行 |

**MySQL 必须 ≥ 8.0.16**：建表脚本用到 `CHECK` 约束和生成列，低版本会直接报语法错误。

### 1.2 自检

```bash
git --version
node -v && npm -v
java -version && mvn -v
mysql --version
```

全部有输出即可继续。缺少项按下面安装：

| 系统 | 安装方式 |
|---|---|
| Windows | [Node.js](https://nodejs.org/zh-cn)（选 LTS 的 `.msi`）、[JDK 17](https://adoptium.net/temurin/releases/?version=17)、[MySQL 8](https://dev.mysql.com/downloads/installer/)（选 Server only 即可） |
| macOS | `brew install node openjdk@17 maven mysql` |
| Ubuntu / Debian | `sudo apt install -y nodejs npm openjdk-17-jdk maven mysql-server` |

Maven 若未随 IDE 安装，单独下载解压后把 `bin` 加入 `PATH` 即可。

### 1.3 占用的端口

| 端口 | 服务 | 说明 |
|---|---|---|
| 5173 | 前端 Vite | 开发服务器 |
| 8080 | 后端 Spring Boot | 业务接口 |
| 8545 | 本地链 RPC | Hardhat / Anvil |
| 3306 | MySQL | 数据库 |

端口被占用时，见 [5.4](#54-端口被占用)。

### 1.4 磁盘

首次安装完依赖约占用 **1.5 GB**（`contracts/node_modules` 约 270 MB，`frontend/node_modules` 约 230 MB，Maven 本地仓库视情况 200~500 MB）。

---

## 2. 拉取代码

```bash
git clone https://github.com/shixun926-dotcom/CharityChain.git
cd CharityChain
```

> 仓库为公开仓库，无需登录即可 clone。推送代码才需要凭据。
>
> 若 clone 中途报 `CONNECT tunnel failed, response 502` 或 `schannel: server closed abruptly`，
> 这是本机代理或 TLS 握手抖动，**直接重试即可**，与仓库无关。见 [5.11](#511-git-clone-报-tls-或代理错误)。

目录一览：

```
CharityChain/
├── contracts/    智能合约（Hardhat）
├── db/           建表脚本、种子数据、校验工具
├── backend/      Spring Boot 后端
├── frontend/     Vue 3 前端
├── docs/         部署与开发文档
├── 设计文档      设计文档与视觉规范
├── .env.example  环境变量模板
└── README.md
```

---

## 路径 A：只跑前端（5 分钟）

**这是最快看到成品的方式，不需要数据库、不需要链、不需要后端。**

### A1. 安装依赖

```bash
cd frontend
npm ci
```

`npm ci` 会严格按 `package-lock.json` 安装，比 `npm install` 更快且版本确定。若报 `lock file` 不一致，改用 `npm install`。

### A2. 启动

```bash
npm run dev
```

预期输出：

```
  VITE v5.x  ready in 400 ms
  ➜  Local:   http://127.0.0.1:5173/
```

> 配置里**固定监听 `127.0.0.1`**（`vite.config.js` 的 `server.host`）。Windows 下 Vite 默认只监听 IPv6，用 `curl 127.0.0.1` 会失败，这是刻意为之。

浏览器打开 <http://127.0.0.1:5173>。

### A3. 用演示账号登录

`frontend/.env.development` 中 `VITE_USE_MOCK=true`，登录由前端内置的 Mock 完成，无需后端。

| 角色 | 账号 | 密码 | 登录后跳转 |
|---|---|---|---|
| 捐赠人 | `donor@demo.com` | `Demo@123456` | `/my/donations` |
| 公益组织 | `org@demo.com` | `Demo@123456` | `/org/dashboard` |
| 平台管理员 | `admin@demo.com` | `Demo@123456` | `/admin/dashboard` |

登录页上直接点击账号即可自动填充。

### A4. 验证清单

| 操作 | 预期结果 |
|---|---|
| 打开首页 | 深色 Hero 区 + 3 个指标卡 + 项目卡片流，无白屏 |
| 点任一项目 | 进入详情页，右侧有捐赠卡片与进度条 |
| 点「立即捐赠」→ 选 ¥500 → 确认 | 弹出结果，显示单号 `DNT` 开头的 17 位编号 |
| 刚提交的 3 秒内 | 状态为「上链确认中」，**不会**立刻显示失败 |
| 等待约 3 秒 | 状态转为「已上链」，并出现交易哈希与区块高度 |
| 访问 `/verify?bizNo=...` | 显示链上核验结果（三种：一致 / 不一致 / 链上无记录） |
| 未登录访问 `/admin/dashboard` | 被重定向到登录页 |
| 浏览器控制台 | 无红色 JS 报错 |

> Mock 刻意实现了**幂等重放**和**异步上链**，所以轮询与状态流转是真的在跑，不是写死的成功页。接真后端时只改环境变量，业务代码不动。

### A5. 构建静态文件（可选）

```bash
npm run build      # 产物在 frontend/dist
npm run preview    # 以静态服务器预览，http://127.0.0.1:4173
```

构建成功会输出类似：

```
✓ built in 4.2s
dist/assets/index-xxxx.js    1,1xx kB │ gzip: 3xx kB
```

### A6. 端到端冒烟（可选）

需要本机装有 Chrome 或 Edge（脚本使用 `puppeteer-core`，**不会下载 Chromium**）。

```bash
# 终端 1
npm run dev
# 终端 2
npm run smoke
```

预期：

```
通过 17 / 17
```

---

## 路径 B：数据库

### B1. 确认 MySQL 已启动

```bash
# macOS / Linux
mysql -h 127.0.0.1 -u root -p -e "SELECT VERSION();"
```

Windows 若提示 `mysql` 不是内部或外部命令，说明没加进 `PATH`，用完整路径：

```bash
# 默认安装位置，版本号按实际改
"/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe" -u root -p -e "SELECT VERSION();"
```

> 后文统一用 `mysql` 代表该命令，Windows 用户自行替换为完整路径。

### B2. 建库建表

```bash
mysql -h 127.0.0.1 -u root -p --default-character-set=utf8mb4 < db/schema.sql
```

`--default-character-set=utf8mb4` **不能省**，否则 Windows 中文环境可能写入乱码。

该脚本会 `DROP DATABASE IF EXISTS charity_chain` 后重建，**可重复执行**。

### B3. 灌入演示数据

```bash
mysql -h 127.0.0.1 -u root -p --default-character-set=utf8mb4 < db/seed.sql
```

脚本末尾会自动跑一次**汇总字段与明细的一致性自查**，预期输出：

```
+-------------------+---------------+---------------+---------------+---------------+--------------+
| project_no        | 存储_已筹     | 明细_已筹     | 存储_支出     | 明细_支出     | 可用余额     |
+-------------------+---------------+---------------+---------------+---------------+--------------+
| PRJ20261120000001 |       5000000 |       5000000 |       1800000 |       1800000 |      3200000 |
| PRJ20261125000002 |       2400000 |       2400000 |       1200000 |       1200000 |      1200000 |
| PRJ20261128000003 |        800000 |        800000 |             0 |             0 |       800000 |
| PRJ20261201000004 |             0 |             0 |             0 |             0 |            0 |
| PRJ20261201000005 |             0 |             0 |             0 |             0 |            0 |
+-------------------+---------------+---------------+---------------+---------------+--------------+
```

**判断标准**：每一行的「存储_已筹 = 明细_已筹」「存储_支出 = 明细_支出」必须成立。任一行不等，说明种子数据被改坏了。

金额单位是**分**，所以 `5000000` 表示 ¥50,000.00。

### B4. 验证

```bash
mysql -h 127.0.0.1 -u root -p --default-character-set=utf8mb4 charity_chain -e "SHOW TABLES;"
```

应列出 **11 张表**（v2.2 新增 `sys_sequence`）：

```
blockchain_transaction   chain_task          charity_project    donation_record
expense_record           file_attachment     operation_log      project_progress
sys_role                 sys_sequence        sys_user
```

再跑一致性校验（会重算每笔记录的 SHA-256 摘要，与数据库存储值逐条比对）：

```bash
cd db/tools && npm ci && cd ../..
MYSQL_PWD='你的MySQL密码' node db/tools/verify-digest.js
```

> Windows 的 Git Bash 支持 `MYSQL_PWD='密码' node ... ` 这种前缀写法；PowerShell 请改用
> `$env:MYSQL_PWD='密码'; node db/tools/verify-digest.js`。

预期结尾：

```
校验通过：共 49 项，全部一致。
```

退出码为 `0`。若不为 0，见 [5.6](#56-摘要校验失败且差值恰好-8-小时)。

### B5. 演示账号

数据库中的账号密码哈希统一对应明文 **`Admin@123456`**（与前端 Mock 的 `Demo@123456` 不是同一套，注意区分）：

| 角色 | 账号 | 密码 |
|---|---|---|
| 系统管理员 | `sysadmin` | `Admin@123456` |
| 平台管理员 | `platform` | `Admin@123456` |
| 公益组织 | `org_xinghuo` / `org_green` | `Admin@123456` |
| 捐赠人 | `user_xiaoming` / `user_ayi` / `user_laowang` | `Admin@123456` |

> 这些是**演示数据**，仅用于本地开发。账号体系的后端接口尚未实现，所以现在**无法用这些账号登录前端**。

### B6. 重新生成种子数据（可选）

修改 `db/tools/gen-seed.js` 后：

```bash
cd db/tools && node gen-seed.js && cd ../..
mysql -h 127.0.0.1 -u root -p --default-character-set=utf8mb4 < db/seed.sql
```

生成器会在写文件前自校验「支出 ≤ 已筹」，并**真实计算**每条记录的摘要。

---

## 路径 C：区块链

### C1. 安装依赖

```bash
cd contracts
npm ci
```

约 630 个包（Hardhat toolbox 较重），首次 2~5 分钟。

### C2. 编译合约

```bash
npx hardhat compile
```

首次运行会从 `binaries.soliditylang.org` 下载 `solc 0.8.20`（约 10 MB），需要网络。

预期：`Compiled 1 Solidity file successfully`。产物在 `contracts/artifacts/`（已 gitignore）。

### C3. 跑单元测试

```bash
npx hardhat test
```

预期结尾：

```
  26 passing (2s)
```

测试覆盖 TC-C01 ~ TC-C20：项目创建、捐赠、支出记账、余额不足拒绝、冲销、权限控制、以及「ABI 中不存在任何可修改历史记录的写方法」这条不可篡改断言。

### C4. 启动本地链

**新开一个终端**，保持在 `contracts` 目录：

```bash
npx hardhat node
```

预期输出 20 个测试账户及私钥，并持续打印 `eth_` 请求日志。**这个终端不要关**。

> ⚠️ `npx hardhat node` 是**内存态**：进程退出即丢失全部链上数据。
> 需要持久化请改用 `anvil --datadir ./chaindata --port 8545`（Foundry），chainId 同为 31337，本仓库配置无需修改。

### C5. 部署合约

回到**另一个终端**的 `contracts` 目录：

```bash
npx hardhat run scripts/deploy.js --network localhost
```

预期输出：

```
部署账户: 0xf39Fd6e51aad88F6F4ce6aB8827279cffFb92266
合约地址: 0x5FbDB2315678afecb367f032d93F642f64180aa3
chainId: 31337
区块高度: 1
部署账户余额: 9999.999... ETH
```

地址通常固定为 `0x5FbDB2315678afecb367f032d93F642f64180aa3`（Hardhat 默认账户 0 的首个部署），但**以实际输出为准**。

### C6. 确认产物已写入后端

部署脚本会自动把地址与 ABI 写到后端资源目录，**不需要手工复制**：

```bash
cd ..
cat backend/src/main/resources/chain/deployment.json
```

预期：

```json
{
  "address": "0x5FbDB2315678afecb367f032d93F642f64180aa3",
  "chainId": "31337",
  "deployedAt": "...",
  "deployer": "0xf39Fd6e51aad88F6F4ce6aB8827279cffFb92266",
  "blockNumber": 1,
  "network": "localhost"
}
```

> 部署会使这个文件变动（`deployedAt`、`blockNumber`）。用 `git checkout -- backend/src/main/resources/chain/deployment.json` 可还原，**一般不需要提交**。

### C7. 验证链上确实有合约

```bash
curl -s -X POST http://127.0.0.1:8545 \
  -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","method":"eth_getCode","params":["0x5FbDB2315678afecb367f032d93F642f64180aa3","latest"],"id":1}'
```

返回的 `result` 是一长串 `0x6080604052...` 而不是 `0x`，说明合约已部署。

---

## 路径 D：后端

### D0. 前置：数据库已初始化（路径 B 必须先完成）

后端启动时连接 `charity_chain` 库（默认 `127.0.0.1:3306`），并通过 `sys_sequence` 表取业务单号。

### D1. 设置环境变量并跑测试

```bash
# JWT 密钥：>= 32 字符，缺失或过短启动即失败（有意为之，文档 2.4）
# Windows PowerShell：$env:APP_JWT_SECRET="..."
export APP_JWT_SECRET=$(openssl rand -base64 48)
export DB_PASSWORD='你的MySQL密码'
# 可选：文件存储根目录（默认 ./uploads，非 Web 静态目录）
export APP_STORAGE_ROOT=./uploads

cd backend
mvn test
```

预期结尾：

```
[INFO] Tests run: 191, Failures: 0, Errors: 0, Skipped: 1
[INFO] BUILD SUCCESS
```

> `Skipped: 1` 是真实链冒烟（`Web3jLiveSmokeTest`），默认跳过；
> 需要时用 `RUN_LIVE_CHAIN_TEST=true mvn -Dtest=Web3jLiveSmokeTest test` 显式开启（须先跑完路径 C）。

### D2. 启动

```bash
mvn spring-boot:run
```

预期：

```
Tomcat started on port 8080 (http)
Started CharityChainApplication in 4.7 seconds
```

### D3. 端到端冒烟（20 项业务链断言）

服务启动后，**另开一个终端**（不需要 node_modules，Node 18+ 自带 fetch）：

```bash
node backend/scripts/e2e.mjs
```

预期：

```
PASS ① 三类角色登录成功（JWT）
PASS ⑥ 组织创建项目草稿  — PRJ2026…
PASS ⑦ 审核通过 → PUBLISHING + 上链任务号
PASS ⑧ 链上确认后自动发布 → PUBLISHED
PASS ⑨ 创建捐赠 → 202 + PENDING + 单号
PASS ⑩ 幂等重放返回首次单号（202，不是 409）
PASS ⑪ 轮询 → CONFIRMED + txHash + 区块号
PASS ⑯ spent_amount 累加为 300，余额 200
PASS ⑱ 冲销确认：原支出 REVERSED + spent 回补为 0
通过 20 / 20，耗时 ~13s
```

这一步覆盖了：JWT 鉴权与越权拦截、项目状态机（草稿→审核→PUBLISHING→PUBLISHED）、
捐赠幂等与上链轮询、`raised_amount`/`spent_amount` 条件更新、双重余额校验、冲销回补。

### D3-2. 文件模块冒烟（13 项断言）

```bash
node backend/scripts/e2e-file.mjs
```

预期：

```
PASS  API-74 上传成功 | 0
PASS  响应不含内部路径 storedPath
PASS  SHA-256 为 64 位小写 hex
PASS  MIME 按白名单而非客户端 Content-Type | application/pdf
PASS  API-75 本人下载字节一致
PASS  下载响应头 nosniff / no-store
PASS  管理员可下载证明材料
PASS  他人下载证明材料被拒 403 | 403 ERR-50004
PASS  魔数不符被拒 400 | 400 ERR-50003
PASS  非白名单扩展名被拒 400 | 400 ERR-50001
PASS  超过 5MB 被拒 413 | 413 ERR-50002
PASS  未登录下载被拒 401
结果：13 PASS / 0 FAIL
```

> 脚本使用演示账号 `org_xinghuo`（组织）与 `user_xiaoming`（普通用户），
> 需要先执行路径 B 的种子数据。产生的临时文件落在 `backend/uploads`，
> 数据库记录可用 `DELETE FROM file_attachment;` 清理。

### D3-3. 操作日志冒烟（14 项断言）

```bash
node backend/scripts/e2e-audit.mjs
```

预期：

```
PASS  X-Request-Id 头体一致 | e2e-audit-login-0001 / e2e-audit-login-0001
PASS  成功登录日志已记录
PASS  失败登录日志已记录且 errorCode 正确
PASS  项目创建日志已记录
PASS  密码不明文入日志
PASS  日志包含脱敏标记
PASS  时间格式带 +08:00（DATETIME(3) 允许毫秒）
PASS  失败筛选生效
PASS  组织访问日志被拒 403
结果：14 PASS / 0 FAIL
```

脚本会触发成功登录、错误密码登录与项目创建，再用 SYS_ADMIN 查询 `API-76`，
验证日志落库、脱敏、`X-Request-Id` 一致性与越权拦截。产生的日志与草稿项目脚本末尾自动清理。

### D4. 手工验证统一响应体

```bash
curl -i http://127.0.0.1:8080/api/projects
```

预期 200 + `{"code":"0",...}`。未携带 token 访问受保护接口：

```bash
curl -i http://127.0.0.1:8080/api/admin/projects
# 401 + {"code":"ERR-20003","message":"未登录",...}
```

> 与公共层阶段不同：现在「未登录」在进入路由匹配前就被拦截，返回 401 而不是 404——
> 这是文档 2.3「其余 → authenticated」的正确行为。

### D4-2. 运维端点：健康检查与接口文档

```bash
# 健康检查：匿名只返回总体状态（明细含磁盘路径与库名，不对外）
curl -s http://127.0.0.1:8080/actuator/health

# 需要看 db / chainTasks 明细时带管理员 token
TOKEN=$(curl -s -X POST http://127.0.0.1:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"platform","password":"Admin@123456"}' | python -c "import sys,json;print(json.load(sys.stdin)['data']['accessToken'])")
curl -s http://127.0.0.1:8080/actuator/health -H "Authorization: Bearer $TOKEN" | python -m json.tool

# 接口文档（浏览器打开可直接试调：点 Authorize 填 accessToken）
#   http://127.0.0.1:8080/swagger-ui.html
curl -s http://127.0.0.1:8080/v3/api-docs | head -c 200
```

带 token 时能看到：

```json
{
  "status": "UP",
  "components": {
    "db": { "status": "UP", "details": { "database": "MySQL" } },
    "chainTasks": { "status": "UP", "details": { "mode": "mock", "pendingTasks": 4, "deadTasks": 0 } }
  }
}
```

> `chainTasks` 是自定义检查项：`DEAD > 0` 时状态变为 `DEGRADED`（HTTP 仍是 200，
> 避免有历史失败任务的实例被负载均衡摘掉），需要管理员到「上链任务」页重推。
> 该检查不发起 RPC，链节点连通性看 API-67 `/api/sys/chain/health`。

### D4-3. 限流与维护任务

注册接口默认同 IP 每小时 20 次。想现场验证拦截，把阈值临时调小：

```bash
APP_RATE_LIMIT_REGISTER_PER_HOUR=2 mvn spring-boot:run
# 连续 3 次注册（用户名已存在即可，不会真的建用户）
# 第 3 次：429 + {"code":"ERR-10005","message":"注册过于频繁..."}
```

维护任务默认开启，cron 全部可配（`app.maintenance.*`）：

| 任务 | 默认 cron | 行为 |
|---|---|---|
| 项目到期关闭 | 每小时第 5 分 | `PUBLISHED` 且已过 `end_at` → `CLOSED` |
| 状态对账 | 每小时第 20 分 | 链上任务成功但业务仍在中间态 → 回填 |
| 汇总校验 | 每天 03:10 | 账面与明细不一致 → **只告警**，不改数据 |
| 摘要巡检 | 每天 03:30 | 抽查最近 20 条重算摘要比对 |
| 死任务清理 | 每天 04:00 | 删除 30 天前的 `DEAD` 任务 |

> 演示「到期自动关闭」时，把 `app.maintenance.close-expired-cron` 改成 `0 * * * * *`
> 重启即可，不用改代码。

### D5. 打包成可执行 jar（可选）

```bash
mvn -DskipTests package
APP_JWT_SECRET=xxx DB_PASSWORD=xxx java -jar target/charity-chain-backend-0.1.0-SNAPSHOT.jar
```

---

## 3. 一次性跑全套（懒人版）

四个终端窗口，互不干扰（后端需先 `export APP_JWT_SECRET=$(openssl rand -base64 48)` 与 `DB_PASSWORD`）：

| 终端 | 目录 | 命令 | 作用 |
|---|---|---|---|
| 1 | `contracts` | `npx hardhat node` | 本地链（阶段二可跳过，上链走 Mock 网关） |
| 2 | `backend` | `mvn spring-boot:run` | 后端（8080） |
| 3 | `frontend` | `npm run dev` | 前端（5173，默认 Mock 模式） |

数据库只需在开始前执行一次（路径 B）。随后 `node backend/scripts/e2e.mjs` 可一键验证后端业务链。

---

## 4. 验证清单（全部路径）

按顺序勾选，任何一项不符先查 [常见问题](#5-常见问题)。

| # | 命令 | 预期 |
|---|---|---|
| 1 | `node -v` | `v18` 以上 |
| 2 | `cd frontend && npm ci && npm run build` | `✓ built in ...`，无报错 |
| 3 | `cd frontend && npm run dev` + 打开 5173 | 首页正常渲染，无白屏 |
| 4 | 用 `donor@demo.com` 登录 | 跳转 `/my/donations` |
| 5 | 捐赠 ¥500 | 出现 `DNT` 单号，3 秒后转「已上链」 |
| 6 | `mysql ... < db/schema.sql` | 无报错 |
| 7 | `SHOW TABLES;` | 11 张表（含 `sys_sequence`） |
| 8 | `node db/tools/verify-digest.js` | `校验通过：共 49 项，全部一致。` |
| 9 | `cd contracts && npx hardhat test` | `26 passing` |
| 10 | 部署后 `cat deployment.json` | `address` 非空、`chainId` 为 `31337` |
| 11 | `eth_getCode` | 返回 `0x6080...` 而非 `0x` |
| 12 | `cd backend && mvn test` | `Tests run: 191, Failures: 0` |
| 13 | `node backend/scripts/e2e.mjs`（服务已启动） | `通过 20 / 20` |
| 14 | 未带 token `curl /api/admin/projects` | 401 + `ERR-20003` |
| 15 | `node backend/scripts/e2e-file.mjs`（服务已启动） | `13 PASS / 0 FAIL` |
| 16 | 上传后 `ls $APP_STORAGE_ROOT` | 文件在业务子目录，不在 Web 静态目录 |
| 17 | `node backend/scripts/e2e-audit.mjs`（服务已启动） | `14 PASS / 0 FAIL` |
| 18 | 用 SYS_ADMIN `GET /api/sys/logs` | 返回写操作日志，密码字段为 `***` |

---

## 5. 常见问题

### 5.1 `npm ci` 很慢或超时

换国内镜像（不改动仓库文件）：

```bash
npm config set registry https://registry.npmmirror.com
```

或单次指定：

```bash
npm ci --registry=https://registry.npmmirror.com
```

装完可用 `npm config delete registry` 还原。

### 5.2 Hardhat 编译卡在下载 solc

`npx hardhat compile` 需要访问 `binaries.soliditylang.org`。若被墙：

```bash
# 方式一：走代理
export HTTPS_PROXY=http://127.0.0.1:7890

# 方式二：手动下载编译器放到缓存目录
# 下载 soljson-v0.8.20+commit.a1b79de6.js 放到
#   Windows: %USERPROFILE%\.cache\hardhat\compilers\0.8.20\
#   macOS/Linux: ~/.cache/hardhat/compilers/0.8.20/
```

### 5.3 MySQL 连接报 `Public Key Retrieval is not allowed`

MySQL 8 默认使用 `caching_sha2_password`。命令行加 `-p` 交互输入密码一般不受影响；**Java 连接串**需追加参数：

```
jdbc:mysql://127.0.0.1:3306/charity_chain?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&allowPublicKeyRetrieval=true&useSSL=false
```

### 5.4 端口被占用

```bash
# Windows
netstat -ano | findstr :5173
# macOS / Linux
lsof -i :5173
```

按 PID 结束后重试。前端也可临时换端口：`npm run dev -- --port 5174`。

### 5.5 中文显示为 `???` 或乱码

1. 执行 SQL 时务必带 `--default-character-set=utf8mb4`；
2. Windows 终端先 `chcp 65001` 切换到 UTF-8；
3. 确认库字符集：`SHOW CREATE DATABASE charity_chain;` 应为 `utf8mb4`。

### 5.6 摘要校验失败且差值恰好 8 小时

这是**时区解释问题，不是数据被篡改**。

数据库里存的是 UTC，但 MySQL 会话时区为 `SYSTEM`（中国区即 `+08:00`），`UNIX_TIMESTAMP()` 会按本地时区解读，导致重算结果与存储值差 28800 秒。

`db/schema.sql`、`db/seed.sql`、`db/tools/verify-digest.js` 内部都已固定 `SET time_zone='+00:00'`，正常执行不会触发。**只有你自己手写 SQL 校验时**才需要注意，请先执行：

```sql
SET time_zone = '+00:00';
```

### 5.7 Windows PowerShell 里 `&&` 报错

PowerShell 5.x 不支持 `&&`。任选其一：

- 改用 CMD 或 Git Bash；
- 分开执行两条命令；
- 升级到 PowerShell 7+。

### 5.8 `npx hardhat node` 重启后前端显示「链上无记录」

内存态节点的必然结果（设计文档风险 R-01）。重新执行 **C5 部署**即可；已有数据库记录与链上数据的对应关系靠业务单号确定，重新部署不会破坏数据一致性。

正式演示建议改用持久化节点：

```bash
anvil --datadir ./chaindata --port 8545
```

### 5.9 `mvn test` 报 `invalid target release: 17`

JDK 版本低于 17，或 `JAVA_HOME` 指向了旧版本：

```bash
java -version       # 确认 ≥ 17
echo $JAVA_HOME     # 确认指向 JDK 17+
```

### 5.10 后端启动报 8080 已被占用

上一轮的进程没退干净，或 IDEA 里还开着一个实例。见 [5.4](#54-端口被占用)。

### 5.11 `git clone` 报 TLS 或代理错误

典型报错：

```
fatal: unable to access '...': CONNECT tunnel failed, response 502
fatal: unable to access '...': schannel: server closed abruptly (missing close_notify)
```

这两条都**与仓库本身无关**，是本机代理 / TLS 握手的瞬时故障。按顺序尝试：

```bash
# 1. 直接重试（多数情况下第二次就成功）
git clone https://github.com/shixun926-dotcom/CharityChain.git

# 2. 关闭代理后重试
unset HTTPS_PROXY HTTP_PROXY

# 3. 换用 OpenSSL 后端（Windows 的 schannel 对某些代理不友好）
git -c http.sslBackend=openssl clone https://github.com/shixun926-dotcom/CharityChain.git

# 4. 换 SSH（需已配置公钥）
git clone git@github.com:shixun926-dotcom/CharityChain.git
```

---

## 6. 停止与清理

```bash
# 停止服务：在各终端按 Ctrl + C
# 前端 / 合约 / 后端 都是前台进程，Ctrl+C 即退出
```

彻底清理：

```bash
# 删除数据库（会丢失全部演示数据）
mysql -h 127.0.0.1 -u root -p -e "DROP DATABASE IF EXISTS charity_chain;"

# 删除依赖与构建产物（可随时重装）
rm -rf contracts/node_modules contracts/artifacts contracts/cache
rm -rf frontend/node_modules frontend/dist
rm -rf db/tools/node_modules
cd backend && mvn clean
```

---

## 7. 部署到服务器（参考，未在仓库内实现）

本仓库面向本地演示，**没有提供**容器化或云部署脚本。若需要对外提供访问，建议：

| 层 | 做法 |
|---|---|
| 前端 | `npm run build` 后把 `frontend/dist` 交给 Nginx 托管 |
| 反代 | Nginx `location /api/ { proxy_pass http://127.0.0.1:8080; }`，前后端同源，**不需要开 CORS** |
| 后端 | `java -jar` + systemd 守护，环境变量从 `/etc/charitychain/env` 注入 |
| 数据库 | 独立 MySQL 实例，只允许后端网段访问 |
| 链 | 演示用 Anvil 持久化；如需真实网络，需自建节点并妥善保管运营方私钥 |

**不要把运营方私钥提交到仓库**。`.env` 已在 `.gitignore` 中排除，`.env.example` 里只有 Hardhat 公开测试私钥（全网公开，仅限本地链）。

---

## 8. 端口与目录速查

| 项 | 值 |
|---|---|
| 前端 | <http://127.0.0.1:5173> |
| 后端 | <http://127.0.0.1:8080> |
| 链 RPC | <http://127.0.0.1:8545> |
| 数据库 | `127.0.0.1:3306/charity_chain` |
| 合约地址 | `backend/src/main/resources/chain/deployment.json` |
| 数据库脚本 | `db/schema.sql`、`db/seed.sql` |
| 设计文档 | `CharityChain-项目设计文档-v2.0.md` |
| 视觉规范 | `设计规范.md` |

---

## 9. 接下来读什么

| 你想做的事 | 看这里 |
|---|---|
| 了解系统设计、状态机、表结构、接口契约 | [CharityChain-项目设计文档-v2.0.md](../CharityChain-项目设计文档-v2.0.md) |
| 改前端、加页面、遵守视觉规范 | [frontend/README.md](../frontend/README.md)、[设计规范.md](../设计规范.md) |
| 写后端接口、用统一响应/异常/摘要 | [backend/README.md](../backend/README.md) |
| 改表结构、理解演示数据 | [db/README.md](../db/README.md) |
