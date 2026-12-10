# 后端（charity-chain-backend）

Spring Boot 3.5.6 + Java 17 + MyBatis-Plus 3.5.7 + Spring Security/JWT + BouncyCastle（keccak）+ Web3j 4.10.3。

阶段二（业务主线）已交付：认证、项目、捐赠、支出/冲销、上链调度（Outbox + Mock 网关）。
阶段二·五（验证与统计）已交付：链上链下核验、链上台账与任务运维、资金流向与统计。
阶段三（真实链）已交付：Web3j 写入网关与读链账本，条件装配，Mock 模式零改动。
阶段四（系统管理）已交付：API-05/07~11 个人资料与账号治理，含自我操作/末位管理员/提权三重边界保护。
**`mvn test` 160 项通过、1 项真实链冒烟默认跳过；`backend/scripts/e2e.mjs` 20 项 + `e2e-sys-user.mjs` 23 项端到端断言全通过（连真实 MySQL）。**

## 启动

```bash
# 必需环境变量（缺一启动即失败，见 JwtProperties 的 fail-fast）
export APP_JWT_SECRET=$(openssl rand -base64 48)   # >= 32 字符，禁止提交真实值
export DB_PASSWORD='你的MySQL密码'                  # 数据库需先执行 db/schema.sql + db/seed.sql

mvn spring-boot:run        # 8080
# 或打包后运行
mvn -DskipTests package && java -jar target/charity-chain-backend-0.1.0-SNAPSHOT.jar
```

数据库连接读取 `DB_HOST/DB_PORT/DB_NAME/DB_USERNAME/DB_PASSWORD`（默认 127.0.0.1:3306/charity_chain/root）。
JDBC 已固定 `connectionTimeZone=UTC`——库里所有 DATETIME 存 UTC，这是摘要可重算的前提（文档 0.2）。

## 包结构

```
com.charitychain
├── audit/                  # F-SY-03 / API-76：操作日志（阶段三·五）
│   ├── annotation/         # @AuditLog：显式标注需记录的写操作
│   ├── aspect/             # AuditLogAspect：环绕通知，脱敏/耗时/异常码/失败降级
│   ├── entity/             # OperationLog（operation_log 表，只追加）
│   ├── mapper/             # OperationLogMapper（只有 insert/select）
│   ├── dto/                # OperationLogQuery / OperationLogVO
│   ├── service/            # OperationLogService（append 用 REQUIRES_NEW）
│   └── controller/         # SysLogController（API-76，SYS_ADMIN）
├── common/                 # 公共层（上一阶段交付，未改动职责）
│   ├── api/                # ApiResponse / PageResult / ErrorCode(45 项)
│   ├── exception/          # BizException / GlobalExceptionHandler
│   ├── util/               # DigestService / MoneyUtils / BizNoGenerator / Keccak256 / DonorRefDeriver
│   ├── mapper/             # SysSequenceMapper（单号取号）
│   ├── config/             # SecurityConfig / MybatisPlusConfig / JacksonConfig / TimeConfig / CryptoConfig
│   └── web/                # RequestIdFilter / RequestContext
├── auth/                   # API-01~04：注册/登录/me/改密码，JwtTokenProvider + JwtAuthenticationFilter
├── user/                   # API-05/06/07~11：个人资料、我的捐赠、系统账号治理
│   ├── controller/         # UserController(API-05/06) / SysUserController(API-07~11, SYS_ADMIN)
│   ├── service/            # UserProfileService(白名单) / SysUserService(三重边界保护)
│   ├── dto/                # ProfileUpdateReq / SysUserCreateReq / SysUserQuery / SysUserVO 等
│   └── mapper/             # SysUserMapper（+countActiveByRole 末位管理员保护）
├── project/                # API-20~32：公开查询、组织 CRUD+提交、管理端审核
├── donation/               # API-40/41/06：幂等创建（202）、轮询、我的捐赠
├── expense/                # API-50~55：申请、审核、冲销
├── file/                   # API-74/75：文件上传与鉴权下载（F-SY-01/02，阶段三·五）
│   ├── controller/         # FileController：POST /api/files、GET /api/files/{id}
│   ├── service/            # FileStorageService（安全校验核心）/ MagicNumberChecker（魔数）
│   ├── properties/         # FileStorageProperties（APP_STORAGE_ROOT / APP_UPLOAD_MAX_BYTES）
│   ├── entity/             # FileAttachment（file_attachment 表）
│   ├── mapper/             # FileAttachmentMapper
│   └── dto/                # FileVO（不含 storedPath）/ DownloadedFile
├── stats/                  # API-70~73：平台/组织统计；API-22 资金流向聚合
│   ├── controller/         # StatsController（公开 GET /api/stats/**，ORG /api/org/stats）
│   ├── service/            # StatsService（东八区归日，避开 MySQL 时区表依赖）
│   └── mapper/             # StatsMapper（纯聚合 SELECT，只读）
└── chain/                  # Outbox + 验证 + 运维 + 真实链
    ├── gateway/            # ChainGateway(写) / MockChainGateway / Web3jChainGateway
    ├── ledger/             # ChainLedger(读) / DbChainLedger / Web3jChainLedger
    ├── web3j/              # ContractFunctions(ABI 编解码) / Web3jConfig / ResolvedChainConfig
    ├── properties/         # ChainProperties(调度) / Web3jProperties(连接)
    ├── service/            # ChainTaskService / ChainVerifyService(API-62/63/64) / ChainQueryService(API-60/61/65~67)
    └── controller/         # ChainController(公开) / SysChainController(SYS_ADMIN)
```

## 验证与统计（阶段二·五）

| 能力 | 接口 | 关键实现 |
|---|---|---|
| 单条验证 | API-62 | `ChainVerifyService.verify`：重算摘要只走 `DigestService`，链上值只走 `ChainLedger`；四种结果分开返回 |
| 批量验证 | API-63 | 项目下捐赠 + 支出/冲销 + 项目自身逐条验证并汇总计数 |
| 项目链上状态 | API-64 | 链下项目字段 vs 链上 payload 快照并排返回 |
| 链上存证读取 | — | `ChainLedger` 与写入侧 `ChainGateway` 对称；Mock 阶段读成功任务的不可变 payload，阶段三换读链实现零改动 |
| 链上交易/任务 | API-60/61/65/66/67 | 全部只读，唯一写操作是 API-66 重推 DEAD 任务（不改业务记录） |
| 统计 | API-70/71/72/73 | 只统计 CONFIRMED；净支出只累加 EXPENSE+CONFIRMED，冲销靠 REVERSED 排除，不重复相减 |
| 资金流向 | API-22 | 可用余额取生成列，在途金额含 PENDING_REVIEW/APPROVED/FAILED |

> **篡改演示的关键**：`DbChainLedger` 读的是 `chain_task.payload`（任务创建时一次写入、之后不再改），
> 不是业务表的当前值。因此直接 `UPDATE donation_record SET amount=50` 后，重算摘要必然与
> 链上快照不符，MISMATCHED 的字段差异里会同时显示 `amount: 50 → 500000`。

> **种子数据的边界**：`db/seed.sql` 的历史记录没有对应上链任务（txHash 为空），
> 验证接口按设计返回 `NOT_ON_CHAIN`，**不是** MISMATCHED。要演示「验证通过」，
> 先用 e2e 脚本创建一笔真实捐赠，或直接对 e2e 产生的单号核验。

## 文件上传（API-74/75，阶段三·五）

| 能力 | 接口 | 关键实现 |
|---|---|---|
| 上传 | `POST /api/files` | multipart 字段 `bizType`/`bizId`/`file`；白名单 jpg/jpeg/png/webp/pdf，5MB 上限，UUID 重命名，按业务类型分目录，SHA-256 落库 |
| 下载 | `GET /api/files/{id}` | 鉴权后流式返回；`X-Content-Type-Options: nosniff` + `Cache-Control: no-store`；MIME 走白名单映射，不信任客户端 Content-Type |
| 绑定 | `FileStorageService.bind` | 供业务模块调用（非 HTTP 接口）：把上传时的空 `bizId` 回填为真实业务主键 |

**必须守住的六条**（设计文档 3.7）：

1. 扩展名白名单——**不校验 Content-Type**，客户端可伪造；
2. 魔数校验——挡住「把脚本改名成 .png」；
3. 用户文件名只用于展示，路径里只有 UUID + 白名单扩展名；
4. 存储根目录 `APP_STORAGE_ROOT` 默认 `./uploads`，**不在 Web 静态目录**，无法直接 URL 访问；
5. 下载归属：`EXPENSE_PROOF` 仅上传者本人与管理员；`PROJECT_COVER`/`PROGRESS_IMAGE`/`AVATAR` 任意登录用户可读（前台展示需要）；
6. 路径穿越防护：拒绝 `..`、绝对路径、盘符、反斜杠，并校验解析后路径仍在根目录内。

**错误码**：`ERR-50001` 类型不支持(400) / `ERR-50002` 超限(413) / `ERR-50003` 魔数不符(400) / `ERR-50004` 越权(403)。上传超限由 Spring 的 `MaxUploadSizeExceededException` 经全局处理器映射，不会兜底成 500。

> 📌 **两个最小假设**：① 上传接口按文档只要求「登录」，组织/管理员/普通用户均可上传；
> ② 文档把「图片重新编码」列为**可选**，本实现未做——白名单不含 SVG/HTML，
> 配合魔数 + 白名单 MIME + nosniff 已覆盖主要风险；若后续放开 SVG 必须补上。

## 操作日志（API-76，阶段三·五）

按文档 10.3，**只记录写操作、查询一律不记**。用 `@AuditLog(action=..., resourceType=...)`
显式标注在 20 个写接口上（登录/注册/改密、项目 CRUD+提交+审核+进度、捐赠、支出申请/审核/冲销、
用户创建/禁用/改角色/重置密码、上链任务重推、文件上传）。新增写接口时**必须显式加注解**，
不能指望"拦截所有非 GET"——那会把查询型 POST 也记进去。

| 能力 | 实现 |
|---|---|
| 记录内容 | 操作人（冗余 username/role_code）、action、资源类型/id、HTTP 方法/路径、requestId、IP、UA、耗时、成功标志、异常码、脱敏参数摘要 |
| 脱敏 | password/token/secret/privateKey/phone/idCard 等子串匹配 → `***`；复杂对象只取简单字段；文件/Request 跳过；摘要 ≤ 2000 字符 |
| 追踪 | `requestId` 取自 `RequestContext`，与 `X-Request-Id` 响应头完全一致（端到端已验证） |
| 失败也记 | 业务异常原样重抛，但 `success=0` 与 `errorCode` 落库——攻击/误操作不会因为事务回滚而消失 |
| 故障降级 | 日志写失败只记 ERROR 告警，**绝不影响业务结果**（审计不能成为业务单点） |
| 只追加 | Service/Mapper 不暴露 update/delete；Controller 只有 GET 查询 |

> **IP 取自 `X-Forwarded-For` 首段**（其次 X-Real-IP、remoteAddr）。XFF 客户端可伪造，
> 这里如实记录——伪造本身也是审计线索。生产部署在可信反代后应配置只接受来自代理的 XFF。

**查询**：`GET /api/sys/logs?page=1&size=10&action=&userId=&username=&success=&startAt=&endAt`，
仅 SYS_ADMIN（SecurityConfig 限定），固定按 id 倒序，不接受用户传入排序字段。
时间入参带时区，Service 内转 UTC 后比较，不依赖 MySQL 时区表。

## 真实链模式（阶段三）

```bash
# 1) 启动节点并部署（在 contracts/ 下）
npx hardhat node
npx hardhat run scripts/deploy.js --network localhost

# 2) 切换网关（未设置时默认 mock，行为与阶段二完全一致）
export CHAIN_GATEWAY_MODE=web3j
export CHAIN_RPC_URL=http://127.0.0.1:8545
export CHAIN_OPERATOR_PRIVATE_KEY=0x...    # 仅本地测试私钥，禁止提交真实值
mvn spring-boot:run
```

| 环境变量 | 默认 | 说明 |
|---|---|---|
| `CHAIN_GATEWAY_MODE` | `mock` | `web3j` 时加载 Web3j 配置、真实网关与读链账本 |
| `CHAIN_RPC_URL` | `http://127.0.0.1:8545` | 节点 RPC |
| `CHAIN_ID` | `31337` | Hardhat 本地链 |
| `CHAIN_CONTRACT_ADDRESS` | 空 | 留空读 `classpath:chain/deployment.json` |
| `CHAIN_OPERATOR_PRIVATE_KEY` | 空 | web3j 模式必填，缺失启动即失败 |
| `CHAIN_GAS_PRICE` / `CHAIN_GAS_LIMIT` | `2gwei` / `3,000,000` | 静态 gas 策略 |
| `CHAIN_RECEIPT_TIMEOUT_SECONDS` | `30` | 回执轮询超时 |

**关键实现点**：`Web3jChainGateway` 是 `ChainGateway` 的第二个实现，调度器、业务回写、验证服务零改动；
`Web3jChainLedger` 是 `ChainLedger` 的第二个实现，API-62/63/64 不用区分数据来源。
写入前用 `recordExists` 做幂等预检，预检失败一律抛异常（不能当作「不存在」）；
错误按 `ChainCallException.Type` 分流：`InsufficientBalance/NotOperator/revert` 为 PERMANENT 直接 DEAD，
网络/回执超时为 TRANSIENT 走指数退避。合约 ABI 编解码集中在 `ContractFunctions`，无代码生成步骤。

**真实链冒烟**（默认跳过，不影响普通单测）：
先启动节点+部署，再执行 `RUN_LIVE_CHAIN_TEST=true mvn -Dtest=Web3jLiveSmokeTest test`，
覆盖运营方授权 → createProject 发交易 → 等回执 → eth_call 读回并比对 digest。

## 系统账号治理（API-05/07~11，阶段四）

管理端接口前缀 `/api/sys/**`，由 SecurityConfig 限定 SYS_ADMIN；个人资料接口 `/api/users/me` 限登录用户。

| 接口 | 方法/路径 | 要点 |
|---|---|---|
| API-05 | `PUT /api/users/me` | 只接受昵称/邮箱（ORG 另有组织字段）；非组织用户提交组织字段按 `ERR-10002` 拒绝 |
| API-07 | `GET /api/sys/users` | 分页 + 角色/状态/关键词筛选；角色非法按 `ERR-20010` 拒绝；关键词三字段并集分组 |
| API-08 | `POST /api/sys/users` | 角色固定 ORG，请求体无 roleCode 字段；用户名重复 `ERR-20006` |
| API-09 | `PATCH /api/sys/users/{id}/status` | 禁用自己 `ERR-20008`；禁用末位 SYS_ADMIN `ERR-20009`；启用时清除失败计数与锁定 |
| API-10 | `PATCH /api/sys/users/{id}/role` | 改自己角色 `ERR-20008`；降级末位 SYS_ADMIN `ERR-20009`；角色白名单校验 |
| API-11 | `POST /api/sys/users/{id}/reset-password` | 重置自己密码 `ERR-20008`；同时清零失败计数与锁定 |

**三重边界保护**（`SysUserService` 所有写操作入口固定顺序，不可缺省）：
① 目标存在（`ERR-20007`）→ ② 不可操作自身（`ERR-20008`，文档 F-UM-07）→ ③ 末位 SYS_ADMIN 保护（`ERR-20009`）。

**新增错误码**：`ERR-20007~20010`（USER_NOT_FOUND / SELF_OPERATION_DENIED / LAST_ADMIN_DENIED / ROLE_INVALID），均按文档 7.3 的 2xxxx 段位追加。

**踩坑记录**：`eq(condition, column, value)` 的 `value` 会被立即求值，即使 `condition=false`。
因此 `Integer.valueOf(status)` 不能直接写在 value 位置——status 缺省时会抛 `NumberFormatException`
被全局兜底成 500。必须先判空再转换（此 bug 由真实 MySQL 联调抓出，单元测试因 mock 未覆盖缺省场景漏过，已补测）。

**端到端验证**：`node backend/scripts/e2e-sys-user.mjs`，23 项断言覆盖上述全部接口与边界，
脚本会创建 `e2e_sys_*` 临时账号，运行后需手动清理：
`DELETE FROM sys_user WHERE username LIKE 'e2e_sys_%';`

## 写一个新接口的固定姿势

1. **Controller** 只做参数绑定（`@Valid` DTO）与响应组装，业务判断一律下沉；
2. **Service** 入口做两层校验：角色（由 SecurityConfig 的 URL 分级保证）+ **数据归属**
   （`entity.orgUserId == currentUserId`，违反抛 `ERR-30301/40301`）；
3. 状态流转用**条件更新**（`UPDATE ... WHERE id=? AND status=?`），受影响行数为 0 即抛
   `ERR-30003`——先查后写的并发窗口一律不允许；
4. 需要上链的写操作，在同一事务里调 `ChainTaskService.createPending(...)`
   （传播级别 MANDATORY，脱离事务会直接抛异常，防孤儿任务）；
5. 金额一律「分」（long），时间一律 UTC（`LocalDateTime`，JDBC 会话时区已固定 UTC）。

## 上链调度（文档 4.5，阶段三前用 Mock 网关）

| 环节 | 现状 |
|---|---|
| Outbox 写入 | `ChainTaskService.createPending`，与业务表同一事务（`uk_task_biz` 唯一索引防重复投递） |
| 调度 | `ChainTaskScheduler`，2s 一轮，乐观抢占 `markSending`，单线程规避 nonce 问题 |
| 失败处置 | TRANSIENT → 指数退避 5/15/45/135/405s（上限 10 分钟），PERMANENT → 直接 DEAD + 业务置 FAILED |
| 崩溃恢复 | `SENDING` 超 5 分钟未更新 → 回收为 RETRY_WAIT（必须实现，否则 OOM 后任务永久卡死） |
| 网关 | `app.chain.gateway-mode=mock`（默认）：确定性 txHash 模拟出块；阶段三实现 `Web3jChainGateway` 即可切换 |

确认后的业务回写（`ChainTaskExecutor.confirmSuccess`）：

| bizType | 副作用 |
|---|---|
| PROJECT | `PUBLISHING → PUBLISHED`，回填 `chain_project_key` |
| DONATION | `PENDING → CONFIRMED`，`raised_amount += amount` |
| EXPENSE | `APPROVED → CONFIRMED`，`spent_amount += amount`（带余额条件） |
| REVERSAL | 冲销 CONFIRMED + 原支出 `REVERSED` + `spent_amount -= 原金额`（改状态生效，不做负数聚合） |

## 安全要点（文档 2.4）

- JWT HS256，`sub=userId`，2 小时；`APP_JWT_SECRET` 缺失或 < 32 字符启动即失败；
- 每次请求查库校验 `sys_user.status`——管理员禁用账号后，未过期 token 立即失效；
- 登录失败统一 `ERR-20001`（不区分账号不存在/密码错误，防枚举）；连续 5 次锁 15 分钟；
- BCrypt cost=10；权限点存在 `sys_role.permissions`（JSON），`/api/auth/me` 返回给前端。

## 单号与序列（v2.2）

`app.biz.biz-no-provider=db`（默认）：`sys_sequence` 表原子取号，跨重启唯一。
取号用「upsert + 读回 seq 列」两步——**不能用 `LAST_INSERT_ID()` 读业务序号**：
首次插入走 INSERT VALUES 分支不会设置它，池化连接上会读到其他表的残留自增值甚至 0，
表现为间歇性「当日单号已用尽」。详见 `db/schema.sql` 第 11 节注释。

## 测试

```bash
mvn test                                  # 191 项通过，1 项真实链冒烟默认跳过
node scripts/e2e.mjs                      # 20 项端到端（需服务已启动、库已初始化）
node scripts/e2e-file.mjs                 # 13 项文件模块端到端（上传/下载/越权/攻击拦截）
node scripts/e2e-audit.mjs                # 14 项操作日志端到端（落库/脱敏/追踪号/筛选/越权）
```

覆盖：摘要 7 条固定向量（Java==Node==文档）、keccak 派生与 js-sha3 交叉验证、
JWT 往返/过期/篡改、业务服务状态机与校验（Mockito）、调度器成功/退避/DEAD/冲销回写、
异常处理器（standalone MockMvc）、**文件魔数/白名单/归属/路径穿越**（真实临时目录）、
文件接口 JSON 契约与下载响应头、**审计切面成功/失败/脱敏/独立事务/故障降级**。

## 已知边界（如实说明，勿掩盖）

1. **上链默认 Mock 网关**（`CHAIN_GATEWAY_MODE=mock`）——`blockchain_transaction.contract_address` 是占位零地址；真实链接入需切 `web3j` 并启动节点；
2. 支出创建接口仍接收前端传入的 `proofSha256`，**未强制先上传文件再传 fileId**——API-74/75 已可用，但业务侧绑定（`FileStorageService.bind`）尚未接到支出流程里；
3. 审计日志与业务接口**不是同一事务**（刻意设计）：业务失败时审计仍提交，但极端情况下
   「业务已提交、审计写失败」只允许 ERROR 告警，不回滚业务——若合规要求强一致需改事务消息；
4. 文件存储单实例本地磁盘，无备份/无异地冗余——重新部署前需自行备份 `APP_STORAGE_ROOT`；
5. `@Scheduled` 调度器在数据库不可达时按轮次 WARN 降级，恢复后自动继续。
