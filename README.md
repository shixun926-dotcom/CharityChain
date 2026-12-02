# 善链 · CharityChain

基于区块链技术的公益捐赠透明追踪平台。

**项目定位**：让每一笔捐赠都有记录，让每一笔资金流向都可以追溯，让公益项目的执行过程更加透明。

> 本项目使用**模拟资金**，不接入真实支付渠道，不涉及真实公益募捐业务。链上记录不具备法律效力。

## 快速开始

只想尽快看到界面（不需要数据库、链、后端）：

```bash
git clone https://github.com/shixun926-dotcom/CharityChain.git
cd CharityChain/frontend && npm ci && npm run dev
```

浏览器打开 <http://127.0.0.1:5173>，用 `donor@demo.com` / `Demo@123456` 登录。

完整的从零部署（含数据库、智能合约、后端、验证清单与常见问题）见 **[docs/DEPLOYMENT.md](./docs/DEPLOYMENT.md)**。

## 文档

| 文档 | 说明 |
|---|---|
| **[docs/DEPLOYMENT.md](./docs/DEPLOYMENT.md)** | **部署指南：从干净机器到跑通四条路径，含验证清单与 10 类常见问题** |
| [CharityChain-项目设计文档-v2.0.md](./CharityChain-项目设计文档-v2.0.md) | 主设计文档（14 章 + 3 附录），开发依据 |
| [设计规范.md](./设计规范.md) | 前端视觉规范（Slate 单色系），配色与组件配方的唯一依据 |
| [db/README.md](./db/README.md) | 数据库执行、时区约定、演示数据说明 |
| [frontend/README.md](./frontend/README.md) | 前端启动、Mock 切换、设计规范落地映射、冒烟测试 |
| [backend/README.md](./backend/README.md) | 后端公共层约定：响应体、错误码、异常、摘要、单号、测试 |
| [项目设计文档.md](./项目设计文档.md) | v1.0 原始大纲（存档） |

## 技术栈

| 层 | 技术 |
|---|---|
| 前端 | Vue 3 + Vite + Element Plus + ECharts |
| 后端 | Java 17 + Spring Boot 3.5 + MyBatis-Plus + Spring Security / JWT |
| 数据库 | MySQL 8.0.16+ |
| 区块链 | Solidity 0.8.20 + Hardhat 2.22 + Web3j 4.10（本地 EVM，chainId 31337） |

> 后端版本说明：设计文档 8.6 将 Spring Boot 标注为「3.2.x，需核实」。实际环境为 JDK 25，
> 3.2.x 已停止维护且对 JDK 25 支持不足，故选用 **3.5.6**（API 与分层约定不变，MyBatis-Plus 仍需
> `mybatis-plus-spring-boot3-starter`）。该决策已回写文档 8.6 与修订记录。

## 目录结构

```
CharityChain/
├── contracts/                  # 智能合约（已完成）
│   ├── contracts/CharityChain.sol
│   ├── test/CharityChain.test.js
│   ├── scripts/deploy.js
│   └── hardhat.config.js
├── db/                         # 数据库（已完成）
│   ├── schema.sql
│   ├── seed.sql
│   └── tools/{gen-seed.js, verify-digest.js}
├── backend/                    # Spring Boot（业务主线已完成）
│   ├── pom.xml
│   ├── scripts/e2e.mjs         # 20 项端到端冒烟（连真实 MySQL）
│   ├── src/main/java/com/charitychain/
│   │   ├── common/{api,constant,exception,util,config,web,mapper}
│   │   ├── auth/               # JWT 认证（API-01~04）
│   │   ├── user/               # 用户与我的捐赠
│   │   ├── project/            # 项目模块（API-20~32）
│   │   ├── donation/           # 捐赠模块（API-40/41/06）
│   │   ├── expense/            # 支出与冲销（API-50~55）
│   │   └── chain/              # Outbox 调度 + Mock 网关（阶段三换 Web3j）
│   ├── src/main/resources/chain/{deployment.json, CharityChain.abi}
│   └── src/test/java/...        # 98 项测试
├── frontend/                   # Vue 3 SPA（骨架 + 首批页面已完成）
│   ├── src/{api,components,layouts,router,stores,styles,utils,views}
│   ├── scripts/smoke.mjs       # 真实浏览器端到端冒烟（17 项）
│   └── README.md               # 设计规范落地说明
├── docs/DEPLOYMENT.md          # 部署指南（从零到跑通）
├── .env.example                # 环境变量模板
└── .gitignore
```

## 当前进度

| 阶段 | 内容 | 状态 |
|---|---|---|
| 一 | 设计文档、DDL、合约、工程骨架 + 前端基座 | **已完成** |
| 二 | 业务主线（不含链）：持久层、认证、项目、捐赠、支出、上链调度 | **已完成（2026-12-02，20 项端到端验证通过）** |
| 三 | 真实链接入（Web3j 网关）、链上链下验证 | 未开始（调度器与网关接口已就绪，替换 Mock 网关即可） |
| 四 | 联调、测试、答辩材料 | 未开始 |

### 已完成

| 模块 | 交付物 | 验证结果 |
|---|---|---|
| 设计文档 | v2.0 + v2.0.1 + v2.2 修订 | 章节完整，含 15 项待确认点 |
| 智能合约 | `CharityChain.sol`（与文档 5.3.1 逐字一致） | `hardhat compile` 通过；**26 项单元测试全绿** |
| 数据库 | 11 张表（含 v2.2 新增的 `sys_sequence`）+ 演示数据 | 约束实测拦截脏数据；**53 项一致性校验全通过** |
| 前端 | Vue 3 SPA（8 个页面，Mock 模式可独立演示） | **17 项浏览器冒烟全通过** |
| 后端公共层 | 响应体 / 错误码 / 异常 / 摘要 / 单号 / keccak 派生 | **98 项测试全绿**（含与 Node js-sha3 的交叉验证） |
| 认证模块 | API-01~04：注册 / 登录 / me / 改密码，JWT + 登录锁定 | 端到端验证（锁定、账号禁用即失效） |
| 项目模块 | API-20~32：公开查询 / 组织 CRUD / 提交审核 / 管理端审核 | 审核通过 → PUBLISHING → 上链确认 → PUBLISHED 全链路实测 |
| 捐赠模块 | API-40/41/06：幂等创建 / 轮询 / 我的捐赠，BIZ-06~10 全实现 | 幂等重放、金额上限、累计上限、raised_amount 条件更新实测 |
| 支出模块 | API-50~55：申请 / 审核（双重余额校验）/ 冲销（BIZ-21~23） | spent_amount 累加与冲销回补实测 |
| 上链调度 | Outbox：同事务建任务、2s 调度、乐观抢占、指数退避、SENDING 超时回收 | 状态机测试 + Mock 网关全链路实测（阶段三换 Web3j 网关零改动） |

### 待开发

| 优先级 | 模块 | 说明 |
|---|---|---|
| P0 | Web3j 网关 | 实现 `ChainGateway` 接口读 `deployment.json` + ABI 发真实交易（调度器/回写零改动） |
| P0 | 验证与统计 | API-22/60~67、70~76：链上链下比对（复用 `DigestService.matches`）、资金聚合 |
| P1 | 文件上传 | API-74/75：证明材料、封面（当前支出证明哈希由前端传入，已在文档 14.2 标注缺口） |
| P1 | 系统管理 | API-05/07~11：资料修改、用户治理 |
| P2 | 前端剩余页面 | 项目表单、组织支出管理、管理后台审核与任务列表、注册页 |
| P2 | 前端接真后端 | `.env.development` 改 `VITE_USE_MOCK=false`（字段命名已与 Mock 对齐） |

## 快速启动

### 前置依赖

```bash
java -version    # 17+
node -v          # 18+ / 20+
mysql --version  # 8.0.16+
```

### 1. 数据库

```bash
mysql -h 127.0.0.1 -u root -p < db/schema.sql
mysql -h 127.0.0.1 -u root -p < db/seed.sql
```

详见 [db/README.md](./db/README.md)。演示账号 `platform / Admin@123456`。

### 2. 智能合约

```bash
cd contracts
npm install
npx hardhat compile
npx hardhat test          # 预期 26 passing

# 终端 A：启动本地链
npx hardhat node

# 终端 B：部署
npx hardhat run scripts/deploy.js --network localhost
```

部署脚本会把合约地址与 ABI 写入 `backend/src/main/resources/chain/`，无需手工复制。

> ⚠️ `npx hardhat node` 是**内存态**，重启即丢全部链上数据（设计文档风险 R-01）。
> 答辩前必须改用持久化节点：`anvil --datadir ./chaindata --port 8545`。

### 3. 前端

```bash
cd frontend
npm install
npm run dev        # http://localhost:5173
```

当前 `VITE_USE_MOCK=true`，**后端未启动也能完整演示**：登录、浏览项目、捐赠（含 3 秒模拟上链）、链上核验。

演示账号（Mock 内置）：

| 角色 | 账号 | 密码 |
|---|---|---|
| 捐赠人 | `donor@demo.com` | `Demo@123456` |
| 公益组织 | `org@demo.com` | `Demo@123456` |
| 平台管理员 | `admin@demo.com` | `Demo@123456` |

后端就绪后把 `frontend/.env.development` 的 `VITE_USE_MOCK` 改为 `false`，前端代码无需改动。

### 4. 后端

后端阶段二起依赖 MySQL（建库见上文第 1 步），并要求提供 JWT 密钥：

```bash
# 设置环境变量（Windows PowerShell 用 $env:APP_JWT_SECRET="..."）
export APP_JWT_SECRET=$(openssl rand -base64 48)
export DB_PASSWORD='你的MySQL密码'

cd backend
mvn test             # 98 项测试，全绿
mvn spring-boot:run  # http://localhost:8080
```

**端到端冒烟**（服务启动后执行，需要 MySQL 与演示数据就绪）：

```bash
node backend/scripts/e2e.mjs   # 20 项断言：登录→建项目→审核→捐赠→支出→冲销全链路
```

> 注意：阶段二的上链走 **Mock 网关**（模拟出块，2 秒内确认），Outbox 调度、状态机、
> 业务回写全部是真实逻辑；阶段三实现 Web3j 网关后改 `CHAIN_GATEWAY_MODE=web3j` 即切换。
> 详见 [backend/README.md](./backend/README.md)。

## 环境变量

复制 `.env.example` 为 `.env` 后按需修改。`.env` 已在 `.gitignore` 中排除，**不要提交**。

必需项：

| 变量 | 说明 |
|---|---|
| `DB_USERNAME` / `DB_PASSWORD` | 数据库账号 |
| `APP_JWT_SECRET` | JWT 签名密钥，≥ 32 字符，用 `openssl rand -base64 48` 生成 |
| `CHAIN_CONTRACT_ADDRESS` | 部署输出，或由 `deployment.json` 读取 |
| `CHAIN_OPERATOR_PRIVATE_KEY` | 运营方私钥，仅本地开发 |

## 常用命令

```bash
# 合约
cd contracts && npx hardhat test
cd contracts && npx hardhat run scripts/deploy.js --network localhost

# 数据校验
MYSQL_PWD='你的密码' node db/tools/verify-digest.js

# 重新生成种子数据
cd db/tools && node gen-seed.js

# 前端构建与冒烟
cd frontend && npm run build
cd frontend && npm run smoke     # 需先 npm run dev

# 后端测试与启动
cd backend && mvn test
cd backend && mvn spring-boot:run
```

## 说明

- 所有金额以「分」为最小单位整型存储，仅展示层除以 100。
- 所有时间以 UTC 存储，展示层转东八区。直接执行 SQL 前需 `SET time_zone='+00:00'`。
- 链下 MySQL 为唯一真相源，区块链用于存证与事后验证。
- 生成的代码与部署方案在正式使用前需人工审计；涉及生产数据库变更务必先在测试环境验证。
