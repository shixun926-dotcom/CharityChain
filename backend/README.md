# 后端（charity-chain-backend）

Spring Boot 3.5.6 + Java 17 + MyBatis-Plus 3.5.7 + Spring Security/JWT + BouncyCastle（keccak）。

阶段二（业务主线）已交付：认证、项目、捐赠、支出/冲销、上链调度（Outbox + Mock 网关）。
**`mvn test` 98 项全绿；`backend/scripts/e2e.mjs` 20 项端到端断言全通过（连真实 MySQL）。**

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
├── common/                 # 公共层（上一阶段交付，未改动职责）
│   ├── api/                # ApiResponse / PageResult / ErrorCode(45 项)
│   ├── exception/          # BizException / GlobalExceptionHandler
│   ├── util/               # DigestService / MoneyUtils / BizNoGenerator / Keccak256 / DonorRefDeriver
│   ├── mapper/             # SysSequenceMapper（单号取号）
│   ├── config/             # SecurityConfig / MybatisPlusConfig / JacksonConfig / TimeConfig / CryptoConfig
│   └── web/                # RequestIdFilter / RequestContext
├── auth/                   # API-01~04：注册/登录/me/改密码，JwtTokenProvider + JwtAuthenticationFilter
├── user/                   # 用户实体与 /api/users/me/donations（API-06）
├── project/                # API-20~32：公开查询、组织 CRUD+提交、管理端审核
├── donation/               # API-40/41/06：幂等创建（202）、轮询、我的捐赠
├── expense/                # API-50~55：申请、审核、冲销
└── chain/                  # Outbox：ChainTaskService(写) / ChainTaskScheduler(调度) / ChainGateway(网关)
```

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
mvn test                                  # 98 项
node scripts/e2e.mjs                      # 20 项端到端（需服务已启动、库已初始化）
```

覆盖：摘要 7 条固定向量（Java==Node==文档）、keccak 派生与 js-sha3 交叉验证、
JWT 往返/过期/篡改、四个业务服务的状态机与校验（Mockito）、调度器成功/退避/DEAD/冲销回写、
异常处理器（standalone MockMvc）。

## 已知边界（如实说明，勿掩盖）

1. 上链走 Mock 网关，`blockchain_transaction.contract_address` 是占位零地址；
2. 支出证明材料：文件上传（API-74）未实现，`proofSha256` 由前端传入或全零占位（文档 14.2）；
3. API-42（全量捐赠）、API-60~67（验证/交易）、70~76（统计/文件/日志）未实现；
4. `@Scheduled` 调度器在数据库不可达时按轮次 WARN 降级，恢复后自动继续。
