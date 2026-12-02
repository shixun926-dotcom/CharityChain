-- ============================================================
-- 善链 CharityChain · 数据库初始化脚本
-- 依据：《CharityChain-项目设计文档-v2.0.md》6.4 建表语句
-- 目标：MySQL 8.0.16+（CHECK 约束与生成列依赖此版本）
-- 用法：mysql -u root -p < db/schema.sql
-- 说明：本脚本可重复执行（DROP TABLE IF EXISTS），仅用于开发/演示环境
-- ============================================================

CREATE DATABASE IF NOT EXISTS charity_chain
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE charity_chain;

-- ------------------------------------------------------------
-- 时区约定（重要，别删）
-- ------------------------------------------------------------
-- 本库所有 DATETIME 字段存的是 UTC 时间。
-- 但 MySQL 的 NOW()、UNIX_TIMESTAMP()、DATE() 都按「会话时区」解释，
-- 若会话时区是 SYSTEM(+08:00)，会导致：
--   1. NOW() 写入的是本地时间，与其它 UTC 值混在一起（差 8 小时）；
--   2. UNIX_TIMESTAMP(utc_datetime) 凭空少 28800 秒，
--      进而使摘要重算结果与链上不一致 —— 表现为「数据没改但验证失败」。
-- 因此脚本内显式固定为 UTC。应用侧对应配置是 JDBC 的 serverTimezone=UTC。
-- 用 '+00:00' 偏移量而非 'UTC' 名称，因为后者依赖时区表（mysql_tzinfo_to_sql）。
SET time_zone = '+00:00';

-- ------------------------------------------------------------
-- 幂等清理：按外键依赖的反序删除，保证脚本可重复执行
-- ⚠️ 会清空全部数据，仅用于开发/演示环境，生产环境禁止执行
-- ------------------------------------------------------------
SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS operation_log;
DROP TABLE IF EXISTS file_attachment;
DROP TABLE IF EXISTS project_progress;
DROP TABLE IF EXISTS blockchain_transaction;
DROP TABLE IF EXISTS chain_task;
DROP TABLE IF EXISTS expense_record;
DROP TABLE IF EXISTS donation_record;
DROP TABLE IF EXISTS charity_project;
DROP TABLE IF EXISTS sys_user;
DROP TABLE IF EXISTS sys_role;
DROP TABLE IF EXISTS sys_sequence;
SET FOREIGN_KEY_CHECKS = 1;

-- ============================================================
-- 1. 角色字典
-- ============================================================
CREATE TABLE sys_role (
    code        VARCHAR(32)  NOT NULL COMMENT '角色编码 USER/ORG/PLATFORM_ADMIN/SYS_ADMIN',
    name        VARCHAR(50)  NOT NULL COMMENT '角色名称',
    description VARCHAR(200)          DEFAULT NULL COMMENT '说明',
    permissions JSON         NOT NULL COMMENT '权限点数组，如 ["project:read","donation:create"]',
    created_at  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (code)
) ENGINE = InnoDB COMMENT = '角色字典';

INSERT INTO sys_role (code, name, description, permissions) VALUES
('USER',           '普通用户',   '浏览项目、模拟捐赠、查看记录', '["project:read","donation:create","donation:read:own","chain:verify"]'),
('ORG',            '公益组织',   '创建项目、提交支出申请',       '["project:read","project:write","expense:create","expense:read:own","donation:read:own","chain:verify"]'),
('PLATFORM_ADMIN', '平台管理员', '审核项目与支出、查看全量数据', '["project:read","project:review","expense:review","expense:reverse","donation:read:all","chain:verify","stats:read"]'),
('SYS_ADMIN',      '系统管理员', '账号治理、任务运维、日志审计', '["user:manage","chain:task:retry","log:read","stats:read","project:read","chain:verify"]');

-- ============================================================
-- 2. 用户
-- ============================================================
CREATE TABLE sys_user (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    username      VARCHAR(50)     NOT NULL COMMENT '登录名',
    password_hash VARCHAR(100)    NOT NULL COMMENT 'BCrypt 哈希，禁止明文/MD5',
    nickname      VARCHAR(50)              DEFAULT NULL,
    avatar_url    VARCHAR(500)             DEFAULT NULL,
    email         VARCHAR(100)             DEFAULT NULL,
    phone         VARCHAR(20)              DEFAULT NULL,
    role_code     VARCHAR(32)     NOT NULL COMMENT '角色（MVP 单角色）',
    -- 组织专属信息
    org_name      VARCHAR(100)             DEFAULT NULL COMMENT '组织名称，仅 ORG 角色填写',
    org_license   VARCHAR(50)              DEFAULT NULL COMMENT '统一社会信用代码（仅登记，不校验）',
    org_intro     VARCHAR(1000)            DEFAULT NULL,
    status        TINYINT         NOT NULL DEFAULT 1 COMMENT '1 正常 0 禁用',
    login_fail_cnt INT            NOT NULL DEFAULT 0 COMMENT '连续登录失败次数',
    locked_until  DATETIME                 DEFAULT NULL COMMENT '锁定截止时间',
    last_login_at DATETIME                 DEFAULT NULL,
    created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    deleted       TINYINT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_username (username),
    KEY idx_user_role_status (role_code, status),
    CONSTRAINT fk_user_role FOREIGN KEY (role_code) REFERENCES sys_role (code)
) ENGINE = InnoDB COMMENT = '用户（含公益组织账号）';

-- ============================================================
-- 3. 公益项目
-- ============================================================
CREATE TABLE charity_project (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    project_no     VARCHAR(32)     NOT NULL COMMENT '业务单号 PRJ+yyyyMMdd+6位',
    title          VARCHAR(100)    NOT NULL,
    summary        VARCHAR(300)    NOT NULL COMMENT '列表页简介',
    content        MEDIUMTEXT      NOT NULL COMMENT '详情富文本',
    cover_url      VARCHAR(500)             DEFAULT NULL,
    category_code  VARCHAR(32)     NOT NULL DEFAULT 'OTHER' COMMENT 'EDU/MEDICAL/POVERTY/DISASTER/OTHER',
    org_user_id    BIGINT UNSIGNED NOT NULL COMMENT '创建者（ORG 角色用户）',
    target_amount  BIGINT          NOT NULL COMMENT '目标金额（分）',
    raised_amount  BIGINT          NOT NULL DEFAULT 0 COMMENT '累计已筹（分），仅统计 CONFIRMED 捐赠',
    spent_amount   BIGINT          NOT NULL DEFAULT 0 COMMENT '累计已支出（分），仅统计 CONFIRMED 净支出',
    -- 可用余额为派生值，用生成列保证永不与明细不一致
    available_amount BIGINT GENERATED ALWAYS AS (raised_amount - spent_amount) STORED
                   COMMENT '可用余额（分），只读',
    status         VARCHAR(20)     NOT NULL DEFAULT 'DRAFT'
                   COMMENT 'DRAFT/PENDING_REVIEW/REJECTED/PUBLISHING/PUBLISHED/CLOSED',
    start_at       DATETIME        NOT NULL COMMENT '募捐开始（UTC）',
    end_at         DATETIME        NOT NULL COMMENT '募捐截止（UTC）',
    submitted_at   DATETIME                 DEFAULT NULL,
    published_at   DATETIME                 DEFAULT NULL COMMENT '上链确认后写入',
    closed_at      DATETIME                 DEFAULT NULL,
    review_remark  VARCHAR(500)             DEFAULT NULL COMMENT '审核意见（驳回必填）',
    reviewed_by    BIGINT UNSIGNED          DEFAULT NULL,
    reviewed_at    DATETIME                 DEFAULT NULL,
    chain_project_key CHAR(66)              DEFAULT NULL COMMENT 'bytes32 hex，带 0x',
    chain_tx_hash  CHAR(66)                 DEFAULT NULL,
    version        INT             NOT NULL DEFAULT 0 COMMENT '乐观锁',
    created_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    deleted        TINYINT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_project_no (project_no),
    UNIQUE KEY uk_project_chain_key (chain_project_key),
    KEY idx_project_list (status, published_at),
    KEY idx_project_org (org_user_id, status),
    KEY idx_project_deadline (status, end_at),
    CONSTRAINT fk_project_org FOREIGN KEY (org_user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_project_reviewer FOREIGN KEY (reviewed_by) REFERENCES sys_user (id),
    CONSTRAINT ck_project_amount CHECK (target_amount > 0
                                    AND raised_amount >= 0
                                    AND spent_amount >= 0
                                    AND raised_amount >= spent_amount),
    CONSTRAINT ck_project_time CHECK (end_at > start_at)
) ENGINE = InnoDB COMMENT = '公益项目';

-- ============================================================
-- 4. 捐赠记录
-- ============================================================
CREATE TABLE donation_record (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    donation_no    VARCHAR(32)     NOT NULL COMMENT 'DNT+yyyyMMdd+6位',
    project_id     BIGINT UNSIGNED NOT NULL,
    project_no     VARCHAR(32)     NOT NULL COMMENT '冗余，供摘要重算使用',
    user_id        BIGINT UNSIGNED NOT NULL COMMENT '捐赠人',
    amount         BIGINT          NOT NULL COMMENT '金额（分）',
    donated_at     DATETIME        NOT NULL COMMENT '捐赠时间（UTC，秒精度，参与摘要）',
    status         VARCHAR(16)     NOT NULL DEFAULT 'PENDING'
                   COMMENT 'PENDING/CONFIRMED/FAILED',
    digest         CHAR(64)        NOT NULL COMMENT '链下计算的 SHA-256（64 hex，不含 0x）',
    donor_ref      CHAR(42)        NOT NULL COMMENT '派生地址，参与摘要',
    chain_record_key CHAR(66)               DEFAULT NULL COMMENT 'bytes32 hex = keccak256(donation_no)',
    chain_tx_hash  CHAR(66)                 DEFAULT NULL,
    chain_block_number BIGINT               DEFAULT NULL,
    chain_confirmed_at DATETIME             DEFAULT NULL,
    client_request_id VARCHAR(64)  NOT NULL COMMENT '幂等键，前端 UUID',
    is_anonymous   TINYINT         NOT NULL DEFAULT 0 COMMENT '1 匿名（前台隐藏昵称）',
    remark         VARCHAR(200)             DEFAULT NULL,
    created_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_donation_no (donation_no),
    UNIQUE KEY uk_donation_idem (user_id, client_request_id) COMMENT '幂等：同一用户同一 Key 只有一条',
    UNIQUE KEY uk_donation_chain_key (chain_record_key),
    KEY idx_donation_project (project_id, status, donated_at),
    KEY idx_donation_user (user_id, donated_at),
    KEY idx_donation_status_ct (status, created_at),
    CONSTRAINT fk_donation_project FOREIGN KEY (project_id) REFERENCES charity_project (id),
    CONSTRAINT fk_donation_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT ck_donation_amount CHECK (amount > 0)
) ENGINE = InnoDB COMMENT = '捐赠记录';

-- ============================================================
-- 5. 支出 / 冲销记录
-- ============================================================
CREATE TABLE expense_record (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    expense_no     VARCHAR(32)     NOT NULL COMMENT 'EXP/REV+yyyyMMdd+6位',
    project_id     BIGINT UNSIGNED NOT NULL,
    project_no     VARCHAR(32)     NOT NULL COMMENT '冗余，供摘要重算',
    org_user_id    BIGINT UNSIGNED NOT NULL COMMENT '提交人（组织）',
    record_type    VARCHAR(16)     NOT NULL DEFAULT 'EXPENSE'
                   COMMENT 'EXPENSE 支出 / REVERSAL 冲销',
    reversal_of_id BIGINT UNSIGNED          DEFAULT NULL COMMENT '冲销指向的原支出 id',
    amount         BIGINT          NOT NULL COMMENT '金额（分）',
    category_code  VARCHAR(32)              DEFAULT NULL COMMENT 'SUPPLIES/MEDICAL/TRAVEL/SERVICE/OTHER',
    purpose        VARCHAR(500)             DEFAULT NULL COMMENT '用途说明',
    occurred_at    DATETIME        NOT NULL COMMENT '发生时间（UTC，秒精度，参与摘要）',
    proof_file_id  BIGINT UNSIGNED          DEFAULT NULL COMMENT '证明材料附件 id',
    proof_sha256   CHAR(64)        NOT NULL COMMENT '证明材料 SHA-256（无文件时为 64 个 0）',
    digest         CHAR(64)        NOT NULL,
    status         VARCHAR(16)     NOT NULL DEFAULT 'PENDING_REVIEW'
                   COMMENT 'PENDING_REVIEW/APPROVED/REJECTED/CONFIRMED/FAILED/REVERSED',
    review_remark  VARCHAR(500)             DEFAULT NULL,
    reviewed_by    BIGINT UNSIGNED          DEFAULT NULL,
    reviewed_at    DATETIME                 DEFAULT NULL,
    chain_record_key CHAR(66)               DEFAULT NULL,
    chain_tx_hash  CHAR(66)                 DEFAULT NULL,
    chain_block_number BIGINT               DEFAULT NULL,
    chain_confirmed_at DATETIME             DEFAULT NULL,
    created_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_expense_no (expense_no),
    UNIQUE KEY uk_expense_reversal (reversal_of_id) COMMENT '一笔支出只能被冲销一次',
    UNIQUE KEY uk_expense_chain_key (chain_record_key),
    KEY idx_expense_project (project_id, status, occurred_at),
    KEY idx_expense_org (org_user_id, status),
    KEY idx_expense_review (status, created_at),
    CONSTRAINT fk_expense_project FOREIGN KEY (project_id) REFERENCES charity_project (id),
    CONSTRAINT fk_expense_org FOREIGN KEY (org_user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_expense_reversal FOREIGN KEY (reversal_of_id) REFERENCES expense_record (id),
    CONSTRAINT ck_expense_amount CHECK (amount > 0),
    CONSTRAINT ck_expense_reversal_type CHECK (
        (record_type = 'EXPENSE'  AND reversal_of_id IS NULL) OR
        (record_type = 'REVERSAL' AND reversal_of_id IS NOT NULL)
    )
) ENGINE = InnoDB COMMENT = '资金支出 / 冲销记录';

-- ============================================================
-- 6. 上链任务队列
-- ============================================================
CREATE TABLE chain_task (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    task_no       VARCHAR(40)     NOT NULL COMMENT 'TASK+yyyyMMddHHmmss+6位',
    biz_type      VARCHAR(16)     NOT NULL COMMENT 'PROJECT/DONATION/EXPENSE/REVERSAL',
    biz_id        BIGINT UNSIGNED NOT NULL COMMENT '业务表主键',
    biz_no        VARCHAR(32)     NOT NULL COMMENT '业务单号',
    record_key    CHAR(66)        NOT NULL COMMENT 'bytes32 hex = keccak256(bizNo)',
    payload       JSON            NOT NULL COMMENT '调用合约所需全部参数（自包含，便于重放）',
    status        VARCHAR(16)     NOT NULL DEFAULT 'PENDING'
                  COMMENT 'PENDING/SENDING/RETRY_WAIT/SUCCESS/DEAD',
    retry_count   INT             NOT NULL DEFAULT 0,
    next_retry_at DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    last_error    VARCHAR(1000)            DEFAULT NULL COMMENT '脱敏后的错误摘要',
    last_tx_hash  CHAR(66)                 DEFAULT NULL,
    created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_task_no (task_no),
    UNIQUE KEY uk_task_biz (biz_type, biz_id) COMMENT '一条业务记录只有一个任务，防重复投递',
    UNIQUE KEY uk_task_record_key (record_key),
    KEY idx_task_dispatch (status, next_retry_at),
    KEY idx_task_stale (status, updated_at)
) ENGINE = InnoDB COMMENT = '上链任务（Outbox）';

-- ============================================================
-- 7. 链上交易台账
-- ============================================================
CREATE TABLE blockchain_transaction (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tx_hash       CHAR(66)        NOT NULL,
    biz_type      VARCHAR(16)     NOT NULL,
    biz_id        BIGINT UNSIGNED NOT NULL,
    biz_no        VARCHAR(32)     NOT NULL,
    record_key    CHAR(66)        NOT NULL,
    contract_address CHAR(42)     NOT NULL,
    method        VARCHAR(40)     NOT NULL COMMENT 'createProject/donate/recordExpense/reverseExpense',
    from_address  CHAR(42)        NOT NULL,
    nonce         BIGINT                   DEFAULT NULL,
    status        VARCHAR(16)     NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/SUCCESS/FAILED',
    block_number  BIGINT                   DEFAULT NULL,
    block_hash    CHAR(66)                 DEFAULT NULL,
    gas_used      BIGINT                   DEFAULT NULL,
    gas_price     BIGINT                   DEFAULT NULL COMMENT 'effectiveGasPrice(wei)',
    revert_reason VARCHAR(500)             DEFAULT NULL,
    created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    confirmed_at  DATETIME(3)              DEFAULT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tx_hash (tx_hash),
    KEY idx_tx_biz (biz_type, biz_id),
    KEY idx_tx_status (status, created_at),
    KEY idx_tx_block (block_number)
) ENGINE = InnoDB COMMENT = '链上交易台账（每次发交易一行，含失败尝试）';

-- ============================================================
-- 8. 项目执行进度
-- ============================================================
CREATE TABLE project_progress (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    project_id       BIGINT UNSIGNED NOT NULL,
    title            VARCHAR(100)    NOT NULL,
    content          TEXT            NOT NULL,
    progress_percent TINYINT         NOT NULL DEFAULT 0 COMMENT '0-100',
    image_urls       JSON                     DEFAULT NULL COMMENT '图片地址数组',
    published_by     BIGINT UNSIGNED NOT NULL,
    published_at     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_progress_project (project_id, published_at),
    CONSTRAINT fk_progress_project FOREIGN KEY (project_id) REFERENCES charity_project (id),
    CONSTRAINT fk_progress_user FOREIGN KEY (published_by) REFERENCES sys_user (id),
    CONSTRAINT ck_progress_percent CHECK (progress_percent BETWEEN 0 AND 100)
) ENGINE = InnoDB COMMENT = '项目执行进度';

-- ============================================================
-- 9. 文件附件
-- ============================================================
CREATE TABLE file_attachment (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    biz_type      VARCHAR(16)     NOT NULL COMMENT 'PROJECT_COVER/EXPENSE_PROOF/PROGRESS_IMAGE/AVATAR',
    biz_id        BIGINT UNSIGNED          DEFAULT NULL COMMENT '业务主键，上传时可空，绑定后回填',
    original_name VARCHAR(255)    NOT NULL COMMENT '原始文件名（仅展示，不用于存储路径）',
    stored_path   VARCHAR(500)    NOT NULL COMMENT '相对存储根路径，禁止对外暴露',
    ext           VARCHAR(10)     NOT NULL,
    mime_type     VARCHAR(100)    NOT NULL,
    size_bytes    BIGINT          NOT NULL,
    sha256        CHAR(64)        NOT NULL COMMENT '文件内容摘要，参与业务摘要计算',
    uploaded_by   BIGINT UNSIGNED NOT NULL,
    created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_file_biz (biz_type, biz_id),
    KEY idx_file_sha (sha256),
    CONSTRAINT fk_file_user FOREIGN KEY (uploaded_by) REFERENCES sys_user (id),
    CONSTRAINT ck_file_size CHECK (size_bytes > 0 AND size_bytes <= 5242880)
) ENGINE = InnoDB COMMENT = '文件附件元数据（单文件上限 5MB）';

-- ============================================================
-- 10. 操作日志
-- ============================================================
CREATE TABLE operation_log (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id       BIGINT UNSIGNED          DEFAULT NULL,
    username      VARCHAR(50)              DEFAULT NULL COMMENT '冗余，用户删除后仍可追溯',
    role_code     VARCHAR(32)              DEFAULT NULL,
    action        VARCHAR(50)     NOT NULL COMMENT '如 PROJECT_REVIEW / DONATION_CREATE',
    resource_type VARCHAR(32)              DEFAULT NULL,
    resource_id   BIGINT UNSIGNED          DEFAULT NULL,
    http_method   VARCHAR(10)              DEFAULT NULL,
    path          VARCHAR(300)             DEFAULT NULL,
    request_id    VARCHAR(64)              DEFAULT NULL COMMENT '链路追踪 id',
    ip            VARCHAR(45)              DEFAULT NULL COMMENT '兼容 IPv6',
    user_agent    VARCHAR(300)             DEFAULT NULL,
    success       TINYINT         NOT NULL DEFAULT 1,
    error_code    VARCHAR(20)              DEFAULT NULL,
    detail        VARCHAR(2000)            DEFAULT NULL COMMENT '脱敏后的参数摘要',
    cost_ms       INT                      DEFAULT NULL,
    created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_log_user_time (user_id, created_at),
    KEY idx_log_action_time (action, created_at),
    KEY idx_log_time (created_at)
) ENGINE = InnoDB COMMENT = '操作日志（只追加，不修改）';

-- ============================================================
-- 11. 单号序列（v2.2 新增）
-- ============================================================
-- 业务单号格式「前缀+日期段+6位序号」，序号必须跨重启唯一。
-- 取号两步（同一事务同一连接内执行）：
--   1) INSERT INTO sys_sequence(scope) VALUES(?) ON DUPLICATE KEY UPDATE seq=seq+1, id=LAST_INSERT_ID(id)
--   2) SELECT seq FROM sys_sequence WHERE scope=?
-- 说明：不能用「SELECT LAST_INSERT_ID()」读回序号——首次插入（INSERT VALUES）不会
-- 设置 LAST_INSERT_ID 为业务序号，池化连接上会读到其他表的残留自增值甚至 0，
-- 表现为间歇性的「当日单号已用尽」。因此用自增 id 作锁载体，实际序号读 seq 列；
-- ON DUPLICATE KEY UPDATE 对同一行加排他锁，天然串行化并发取号。
CREATE TABLE sys_sequence (
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '锁载体（LAST_INSERT_ID 目标）',
    scope      VARCHAR(40)   NOT NULL COMMENT '计数作用域：类型前缀+日期段，如 DNT20261202',
    seq        BIGINT        NOT NULL DEFAULT 1 COMMENT '当前序号，首次插入即 1',
    updated_at DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_seq_scope (scope)
) ENGINE = InnoDB COMMENT = '业务单号序列（并发安全的原子取号）';
