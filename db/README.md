# 数据库层（db/）

对应设计文档《CharityChain-项目设计文档-v2.0.md》第 6 章。

## 目录

```
db/
├── schema.sql            # 建库 + 10 张表 + 索引 + 约束 + 4 条角色数据
├── seed.sql              # 演示数据（由 tools/gen-seed.js 生成，勿手改）
└── tools/
    ├── gen-seed.js       # 种子数据生成器（含摘要计算）
    ├── verify-digest.js  # 数据完整性校验（摘要重算 + 汇总核对）
    └── package.json
```

## 执行顺序

```bash
# 1. 建库建表（会先 DROP 全部表，仅限开发/演示环境）
mysql -h 127.0.0.1 -u root -p < db/schema.sql

# 2. 灌入演示数据
mysql -h 127.0.0.1 -u root -p < db/seed.sql

# 3. 校验数据完整性（44 条摘要 + 5 个项目汇总，必须全部通过）
MYSQL_PWD='你的root密码' node db/tools/verify-digest.js
```

> 密码不要写进任何文件。用 `MYSQL_PWD` 环境变量或交互式 `-p` 传入。
> 若 `mysql` 不在 PATH，`verify-digest.js` 会自动尝试常见安装路径；
> 也可以用 `MYSQL_BIN` 环境变量显式指定客户端路径。

## ⚠️ 时区约定（踩过一次的坑）

**本库所有 `DATETIME` 字段存的是 UTC 时间，但 MySQL 的 `NOW()` / `UNIX_TIMESTAMP()` 按「会话时区」解释。**

若会话时区是 `SYSTEM`（中国区通常为 `+08:00`），会产生两个后果：

1. `NOW()` 写入的是本地时间，与其它 UTC 值混在一列里，相差 8 小时；
2. `UNIX_TIMESTAMP(utc_datetime)` 凭空少 `28800` 秒，**使摘要重算结果与链上不一致**——表现为「数据一个字没改，验证却显示被篡改」。

因此：

| 场景 | 做法 |
|---|---|
| 执行 `schema.sql` / `seed.sql` | 脚本内部已含 `SET time_zone = '+00:00';`，无需额外操作 |
| 手工执行任何含 `NOW()` / `UNIX_TIMESTAMP()` 的 SQL | 连接上加 `--init-command="SET time_zone='+00:00'"` |
| Spring Boot 连接 | JDBC URL 带 `serverTimezone=UTC`（已在 8.4 配置中） |
| 查当前会话时区 | `SELECT @@session.time_zone, NOW(), UTC_TIMESTAMP();` 前两项相差 8 小时即未固定 |

用 `'+00:00'` 而不是 `'UTC'`：后者依赖 MySQL 时区表（需 `mysql_tzinfo_to_sql` 导入），偏移量形式无需任何依赖。

## 明文密码（演示用）

`seed.sql` 中 7 个账号的初始密码统一为：

```
Admin@123456
```

账号清单：

| 用户名 | 角色 | 说明 |
|---|---|---|
| `sysadmin` | `SYS_ADMIN` | 系统管理员：账号治理、上链任务、日志 |
| `platform` | `PLATFORM_ADMIN` | 平台管理员：项目审核、支出审核、冲销 |
| `org_xinghuo` | `ORG` | 星火助学基金会（2 个已发布项目 + 1 个待审） |
| `org_green` | `ORG` | 绿芽环保公益中心（1 个已发布 + 1 个草稿） |
| `user_xiaoming` / `user_ayi` / `user_laowang` | `USER` | 普通捐赠用户 |

密码以 BCrypt（cost 10）哈希存储，`seed.sql` 里的哈希由 `gen-seed.js` 实际生成，可直接登录。**生产环境必须要求首次登录改密。**

## 重新生成种子数据

数据结构或演示数据需要调整时，改 `tools/gen-seed.js` 里的常量数组，然后：

```bash
cd db/tools
npm install          # 首次
node gen-seed.js     # 输出到 ../seed.sql
```

**为什么用脚本而不是手写 SQL**：

1. 摘要必须严格按设计文档 5.5 规范计算，手写必然算错；
2. `raised_amount` / `spent_amount` 必须等于明细聚合，手写容易出现「列表页数字和流水加起来对不上」；
3. 固定基准时间，重跑结果完全一致，便于复现问题。

生成器在写文件前会自行断言「支出 ≤ 已筹」，不满足直接抛错，不产出坏数据。

## 演示数据概览

| 项目 | 状态 | 已筹 | 已支出 | 可用余额 |
|---|---|---|---|---|
| `PRJ20261120000001` 山区儿童助学计划 | `PUBLISHED` | 5,000,000 分 | 1,800,000 分 | 3,200,000 分 |
| `PRJ20261125000002` 乡村小学净水设备改造 | `PUBLISHED` | 2,400,000 分 | 1,200,000 分 | 1,200,000 分 |
| `PRJ20261128000003` 城市流浪动物冬季救助 | `PUBLISHED` | 800,000 分 | 0 | 800,000 分 |
| `PRJ20261201000004` 乡村小学图书角建设 | `DRAFT` | 0 | 0 | 0 |
| `PRJ20261201000005` 孤寡老人冬季物资包 | `PENDING_REVIEW` | 0 | 0 | 0 |

第一个项目的数字（¥50,000 / ¥18,000 / ¥32,000）刻意与设计文档 9.2 的资金流向示例对齐，截图和文档能对得上。

特意埋了这些状态用于演示：

- 捐赠：1 笔 `PENDING`（上链确认中）、1 笔 `FAILED`（上链失败）
- 支出：1 笔 `PENDING_REVIEW`（待审核）、1 笔 `REJECTED`（已驳回）、1 笔 `REVERSED`（已冲销）+ 1 笔对应冲销记录

## 已知限制

- **链上交易哈希为空是预期行为**。种子数据代表「链下已有历史数据」，需执行重建脚本把记录补写到链上后，`chain_tx_hash` 才会回填。在此之前，验证接口会返回 `NOT_ON_CHAIN` 而不是 `MISMATCHED`。
- 支出记录无真实附件文件（`proof_file_id` 为 `NULL`），`proof_sha256` 是 `SHA-256("SEED-PROOF:" + 单号)` 的占位值，参与摘要计算但不指向实体文件。正式流程要求证明材料必传（BIZ-13）。
- 项目封面 `cover_url` 为空，前端需有占位图兜底。
