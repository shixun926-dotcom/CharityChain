/**
 * 善链 CharityChain · 种子数据生成器
 *
 * 为什么用脚本生成而不是手写 SQL：
 *   1. 摘要必须严格按设计文档 5.5 规范计算，手写必然算错；
 *   2. 项目汇总字段（raised_amount / spent_amount）必须等于明细聚合，
 *      手写容易出现「列表页数字和流水加起来对不上」这种尴尬 bug；
 *   3. 数据要可复现：固定基准时间，重跑结果完全一致。
 *
 * 用法：
 *   cd db/tools && npm install && node gen-seed.js
 *   产物：db/seed.sql
 */
const crypto = require("node:crypto");
const fs = require("node:fs");
const path = require("node:path");
const { keccak256 } = require("js-sha3");
const bcrypt = require("bcryptjs");

/* ============================================================
 * 一、基础工具：摘要与派生地址
 * ============================================================ */

const sha256Hex = (s) => crypto.createHash("sha256").update(s, "utf8").digest("hex");

/** recordKey = keccak256(utf8(单号))，见文档附录 B */
const recordKey = (bizNo) => "0x" + keccak256(bizNo);

/** 派生捐赠人地址，见文档 5.2 */
const donorRef = (userId) => "0x" + keccak256("CC_DONOR_V1" + String(userId)).slice(-40);

/**
 * 数据摘要，严格实现文档 5.5：
 *   canonical = "CC|v1|type|bizNo|projectNo|amountCent|epochSecond|extra"
 *   digest    = lowercase(hex(SHA-256(utf8(canonical))))
 */
function digest(recordType, bizNo, projectNo, amountCent, epochSecond, extra) {
  const canonical = [
    "CC",
    "v1",
    recordType,
    bizNo,
    projectNo,
    String(amountCent),
    String(epochSecond),
    extra,
  ].join("|");
  return sha256Hex(canonical);
}

/* ============================================================
 * 二、时间基准
 * ============================================================ */

/** 基准时刻：2026-12-02 12:00:00 (UTC+8) = 2026-12-02T04:00:00Z */
const BASE_EPOCH = Math.floor(Date.UTC(2026, 11, 2, 4, 0, 0) / 1000);

/** 东八区时间 → UTC 秒 */
function cstEpoch(y, m, d, hh = 0, mm = 0) {
  return Math.floor(Date.UTC(y, m - 1, d, hh - 8, mm, 0) / 1000);
}

/** UTC 秒 → MySQL DATETIME 字面量 */
const dt = (epoch) => new Date(epoch * 1000).toISOString().slice(0, 19).replace("T", " ");

const esc = (s) => String(s).replace(/'/g, "''");
const q = (s) => (s === null || s === undefined ? "NULL" : `'${esc(s)}'`);

/* ============================================================
 * 三、账号
 * ============================================================ */

const PASSWORD = "Admin@123456";
// 一次性生成，全账号复用（演示环境；真实系统必须每账号独立加盐，bcrypt 本身已含盐）
const PWD_HASH = bcrypt.hashSync(PASSWORD, 10);

const users = [
  {
    id: 1,
    username: "sysadmin",
    nickname: "系统管理员",
    role: "SYS_ADMIN",
    email: "sysadmin@charitychain.local",
    org: [null, null, null],
  },
  {
    id: 2,
    username: "platform",
    nickname: "平台管理员",
    role: "PLATFORM_ADMIN",
    email: "platform@charitychain.local",
    org: [null, null, null],
  },
  {
    id: 3,
    username: "org_xinghuo",
    nickname: "星火助学",
    role: "ORG",
    email: "xinghuo@charitychain.local",
    org: [
      "星火助学基金会",
      "53110000MJY1234567",
      "成立于 2015 年，专注中西部山区基础教育帮扶，累计资助学生 3200 余名。",
    ],
  },
  {
    id: 4,
    username: "org_green",
    nickname: "绿芽环保",
    role: "ORG",
    email: "green@charitychain.local",
    org: [
      "绿芽环保公益中心",
      "52310000MJY7654321",
      "聚焦乡村饮水安全与生态环境保护，已为 46 所乡村学校改造净水设施。",
    ],
  },
  { id: 5, username: "user_xiaoming", nickname: "小明", role: "USER", email: "xiaoming@example.com", org: [null, null, null] },
  { id: 6, username: "user_ayi", nickname: "阿怡", role: "USER", email: "ayi@example.com", org: [null, null, null] },
  { id: 7, username: "user_laowang", nickname: "老王", role: "USER", email: "laowang@example.com", org: [null, null, null] },
];

const REGULAR_USER_IDS = [5, 6, 7];

/* ============================================================
 * 四、项目
 * ============================================================ */

const projects = [
  {
    id: 1,
    no: "PRJ20261120000001",
    title: "山区儿童助学计划",
    summary: "为云南、贵州 12 所村小的 860 名学生提供助学金、冬衣与文具包。",
    category: "EDU",
    orgUserId: 3,
    target: 10000000, // 10 万元
    status: "PUBLISHED",
    start: cstEpoch(2026, 11, 20, 9, 0),
    end: cstEpoch(2027, 2, 28, 23, 59),
    content: [
      "## 项目背景",
      "",
      "云南、贵州交界地带的 12 所村小，在校学生 860 名，其中留守儿童占比 63%。",
      "当地冬季湿冷，多数孩子缺少合身的冬衣；教辅与文具长期依赖外界零星捐赠，无法覆盖到每一个学生。",
      "",
      "## 资金用途",
      "",
      "| 用途 | 占比 | 说明 |",
      "| --- | --- | --- |",
      "| 助学金 | 55% | 每生每学期 300 元，按学期发放 |",
      "| 冬衣采购 | 30% | 每人一套，冬季前完成发放 |",
      "| 文具包 | 15% | 含书包、铅笔、练习本、尺规 |",
      "",
      "## 执行周期",
      "",
      "2026 年 11 月至 2027 年 2 月，分三批发放，每批完成后 7 日内提交支出凭证并公示。",
    ].join("\n"),
  },
  {
    id: 2,
    no: "PRJ20261125000002",
    title: "乡村小学净水设备改造",
    summary: "为 8 所乡村小学安装反渗透净水设备，解决师生饮水氟超标问题。",
    category: "MEDICAL",
    orgUserId: 4,
    target: 5000000, // 5 万元
    status: "PUBLISHED",
    start: cstEpoch(2026, 11, 25, 9, 0),
    end: cstEpoch(2027, 1, 31, 23, 59),
    content: [
      "## 项目背景",
      "",
      "前期水质检测显示，8 所目标学校中有 5 所地下水氟含量超过生活饮用水卫生标准。",
      "长期饮用高氟水会影响儿童牙齿与骨骼发育。",
      "",
      "## 解决方案",
      "",
      "每校安装一套 0.5 吨/小时反渗透净水设备，含滤芯一年用量与安装调试。",
      "设备由第三方厂商质保两年，每学期由志愿者回访检测出水水质并公示报告。",
      "",
      "## 资金用途",
      "",
      "设备采购 70%，安装与运输 20%，水质检测与耗材 10%。",
    ].join("\n"),
  },
  {
    id: 3,
    no: "PRJ20261128000003",
    title: "城市流浪动物冬季救助",
    summary: "为市区 3 个救助点的 210 只流浪猫狗提供过冬物资与绝育补贴。",
    category: "OTHER",
    orgUserId: 4,
    target: 3000000, // 3 万元
    status: "PUBLISHED",
    start: cstEpoch(2026, 11, 28, 9, 0),
    end: cstEpoch(2026, 12, 31, 23, 59),
    content: [
      "## 项目背景",
      "",
      "市区 3 个民间救助点共收容流浪猫狗 210 只，冬季取暖与口粮支出压力最大。",
      "",
      "## 资金用途",
      "",
      "过冬物资（棉垫、保温棚）50%，口粮 30%，绝育补贴 20%。",
      "每笔支出均附采购凭证与现场照片。",
    ].join("\n"),
  },
  {
    id: 4,
    no: "PRJ20261201000004",
    title: "乡村小学图书角建设",
    summary: "为 20 所村小建设班级图书角，每班配 100 册适龄读物。",
    category: "EDU",
    orgUserId: 4,
    target: 4000000,
    status: "DRAFT",
    start: cstEpoch(2026, 12, 10, 9, 0),
    end: cstEpoch(2027, 3, 10, 23, 59),
    content: "## 项目背景\n\n草稿中，待补充受助学校清单与书目。",
  },
  {
    id: 5,
    no: "PRJ20261201000005",
    title: "孤寡老人冬季物资包",
    summary: "为 150 户农村孤寡老人提供棉被、米面油与取暖补贴。",
    category: "POVERTY",
    orgUserId: 3,
    target: 3000000,
    status: "PENDING_REVIEW",
    start: cstEpoch(2026, 12, 5, 9, 0),
    end: cstEpoch(2027, 3, 5, 23, 59),
    content: [
      "## 项目背景",
      "",
      "目标村共 150 户孤寡老人，冬季取暖与基本生活物资短缺。",
      "",
      "## 物资清单",
      "",
      "棉被 1 床、米 20 斤、面 10 斤、食用油 5 升，另含取暖补贴 200 元/户。",
      "",
      "## 待审核说明",
      "",
      "本项目已提交审核，等待平台管理员核验物资采购报价单。",
    ].join("\n"),
  },
];

/* ============================================================
 * 五、捐赠
 * ============================================================ */

// 金额（分）。P1 合计恰好 5,000,000 = ¥50,000，与文档 4.4 的示例数字对齐
const P1_AMOUNTS = [
  500000, 200000, 100000, 50000, 1000000, 300000, 200000, 100000, 50000, 200000, 500000, 100000,
  300000, 50000, 200000, 100000, 50000, 300000, 200000, 100000, 150000, 50000, 200000,
];
const P2_AMOUNTS = [300000, 200000, 500000, 100000, 150000, 250000, 400000, 100000, 200000, 100000, 100000];
const P3_AMOUNTS = [100000, 200000, 150000, 50000, 200000, 100000];

/**
 * 把 n 笔捐赠均匀铺在 maxDays 天内：
 * i 越大越接近基准时刻（最近一笔在「刚刚」附近）
 */
function spreadEpoch(i, n, maxDays) {
  const daysAgo = maxDays - Math.floor((i * maxDays) / Math.max(1, n - 1));
  const secOffset = (i * 1867) % 40000;
  return BASE_EPOCH - daysAgo * 86400 - secOffset;
}

function buildDonations() {
  const specs = [
    { project: projects[0], amounts: P1_AMOUNTS, maxDays: 11 },
    { project: projects[1], amounts: P2_AMOUNTS, maxDays: 6 },
    { project: projects[2], amounts: P3_AMOUNTS, maxDays: 3 },
  ];

  const rows = [];
  let id = 1;

  for (const spec of specs) {
    const n = spec.amounts.length;
    for (let i = 0; i < n; i += 1) {
      const userId = REGULAR_USER_IDS[i % REGULAR_USER_IDS.length];
      const epoch = spreadEpoch(i, n, spec.maxDays);
      const bizNo = `DNT2026${String(1100 + id).slice(-4)}${String(id).padStart(6, "0")}`;
      // 单号形如 DNT20261202000001，保证唯一且可读
      const donationNo = `DNT${new Date(epoch * 1000).toISOString().slice(0, 10).replace(/-/g, "")}${String(id).padStart(6, "0")}`;
      const amount = spec.amounts[i];
      const ref = donorRef(userId);
      rows.push({
        id,
        donationNo,
        projectId: spec.project.id,
        projectNo: spec.project.no,
        userId,
        amount,
        epoch,
        status: "CONFIRMED",
        digest: digest("DONATION", donationNo, spec.project.no, amount, epoch, ref),
        donorRef: ref,
        chainRecordKey: recordKey(donationNo),
        chainConfirmedAt: epoch + 4,
        anonymous: i % 9 === 4 ? 1 : 0,
        remark: null,
        bizNo,
      });
      id += 1;
    }
  }

  // 额外两笔用于演示状态机：一笔上链中、一笔上链失败（不计入筹款）
  const p1 = projects[0];
  const pendingNo = "DNT20261202000090";
  const pendingEpoch = BASE_EPOCH - 300;
  rows.push({
    id,
    donationNo: pendingNo,
    projectId: p1.id,
    projectNo: p1.no,
    userId: 5,
    amount: 50000,
    epoch: pendingEpoch,
    status: "PENDING",
    digest: digest("DONATION", pendingNo, p1.no, 50000, pendingEpoch, donorRef(5)),
    donorRef: donorRef(5),
    chainRecordKey: null,
    chainConfirmedAt: null,
    anonymous: 0,
    remark: "演示：上链确认中",
    bizNo: "DNT-PENDING-DEMO",
  });
  id += 1;

  const failedNo = "DNT20261202000091";
  const failedEpoch = BASE_EPOCH - 7200;
  rows.push({
    id,
    donationNo: failedNo,
    projectId: p1.id,
    projectNo: p1.no,
    userId: 6,
    amount: 30000,
    epoch: failedEpoch,
    status: "FAILED",
    digest: digest("DONATION", failedNo, p1.no, 30000, failedEpoch, donorRef(6)),
    donorRef: donorRef(6),
    chainRecordKey: null,
    chainConfirmedAt: null,
    anonymous: 0,
    remark: "演示：链上交易失败",
    bizNo: "DNT-FAILED-DEMO",
  });

  return rows;
}

const donations = buildDonations();

/* ============================================================
 * 六、支出与冲销
 * ============================================================ */

const proofSha = (expenseNo) => sha256Hex("SEED-PROOF:" + expenseNo);
const ZERO_SHA = "0".repeat(64);

const expenseSpecs = [
  {
    id: 1,
    no: "EXP20261126000001",
    project: projects[0],
    orgUserId: 3,
    type: "EXPENSE",
    amount: 1800000, // ¥18,000，与文档示例一致
    category: "SUPPLIES",
    purpose: "首批助学金与冬衣采购（含 860 名学生冬衣 620 套）",
    epoch: BASE_EPOCH - 6 * 86400,
    status: "CONFIRMED",
    reversalOf: null,
    reviewedBy: 2,
    reviewRemark: "凭证齐全，采购单价与市场价一致，同意支出。",
  },
  {
    id: 2,
    no: "EXP20261127000002",
    project: projects[1],
    orgUserId: 4,
    type: "EXPENSE",
    amount: 1200000,
    category: "SUPPLIES",
    purpose: "3 所小学净水设备采购首付款",
    epoch: BASE_EPOCH - 5 * 86400,
    status: "CONFIRMED",
    reversalOf: null,
    reviewedBy: 2,
    reviewRemark: "合同与发票一致，同意支出。",
  },
  {
    id: 3,
    no: "EXP20261128000003",
    project: projects[1],
    orgUserId: 4,
    type: "EXPENSE",
    amount: 400000,
    category: "SERVICE",
    purpose: "设备安装服务费（重复申报，已冲销）",
    epoch: BASE_EPOCH - 4 * 86400,
    status: "REVERSED",
    reversalOf: null,
    reviewedBy: 2,
    reviewRemark: "审核通过后发现与第 2 笔重复申报。",
  },
  {
    id: 4,
    no: "REV20261130000004",
    project: projects[1],
    orgUserId: 4,
    type: "REVERSAL",
    amount: 400000,
    category: "SERVICE",
    purpose: "冲销 EXP20261128000003：安装服务费与设备首付款重复申报",
    epoch: BASE_EPOCH - 2 * 86400,
    status: "CONFIRMED",
    reversalOf: 3,
    reviewedBy: 2,
    reviewRemark: "确认重复申报，予以冲销。原记录保留，不删除。",
  },
  {
    id: 5,
    no: "EXP20261201000005",
    project: projects[0],
    orgUserId: 3,
    type: "EXPENSE",
    amount: 600000,
    category: "TRAVEL",
    purpose: "家访与物资发放差旅费（3 人 × 5 天）",
    epoch: BASE_EPOCH - 1 * 86400,
    status: "PENDING_REVIEW",
    reversalOf: null,
    reviewedBy: null,
    reviewRemark: null,
  },
  {
    id: 6,
    no: "EXP20261129000006",
    project: projects[1],
    orgUserId: 4,
    type: "EXPENSE",
    amount: 200000,
    category: "SERVICE",
    purpose: "水质检测服务费",
    epoch: BASE_EPOCH - 3 * 86400,
    status: "REJECTED",
    reversalOf: null,
    reviewedBy: 2,
    reviewRemark: "缺少检测机构资质证明与原始报告，请补充后重新提交。",
  },
];

const expenses = expenseSpecs.map((s) => {
  const proof = s.type === "REVERSAL" ? ZERO_SHA : proofSha(s.no);
  const extra =
    s.type === "REVERSAL" ? expenseSpecs.find((e) => e.id === s.reversalOf).no : `${s.category}:${proof}`;
  return {
    ...s,
    proof,
    digest: digest(s.type, s.no, s.project.no, s.amount, s.epoch, extra),
    chainRecordKey: s.status === "CONFIRMED" ? recordKey(s.no) : null,
    chainConfirmedAt: s.status === "CONFIRMED" ? s.epoch + 6 : null,
    reviewedAt: s.reviewedBy ? s.epoch + 3600 : null,
  };
});

/* ============================================================
 * 七、汇总校验（生成期就断言，避免产出不一致的数据）
 * ============================================================ */

function computeRaised(projectId) {
  return donations
    .filter((d) => d.projectId === projectId && d.status === "CONFIRMED")
    .reduce((sum, d) => sum + d.amount, 0);
}

function computeSpent(projectId) {
  // 唯一口径：只累加 record_type='EXPENSE' 且 status='CONFIRMED'
  return expenses
    .filter((e) => e.project.id === projectId && e.type === "EXPENSE" && e.status === "CONFIRMED")
    .reduce((sum, e) => sum + e.amount, 0);
}

for (const p of projects) {
  p.raised = computeRaised(p.id);
  p.spent = computeSpent(p.id);
  if (p.spent > p.raised) {
    throw new Error(`项目 ${p.no} 支出(${p.spent}) 超过已筹(${p.raised})，数据不合法`);
  }
}

/* ============================================================
 * 八、产出 SQL
 * ============================================================ */

const out = [];
const push = (line = "") => out.push(line);

push("-- ============================================================");
push("-- 善链 CharityChain · 种子数据（由 db/tools/gen-seed.js 自动生成，请勿手改）");
push("-- 重新生成：cd db/tools && npm install && node gen-seed.js");
push("-- 前置：先执行 db/schema.sql");
push("-- ============================================================");
push("--");
push("-- 数据说明：");
push(`--   账号   7 个（1 系统管理员 / 1 平台管理员 / 2 公益组织 / 3 普通用户）`);
push(`--   项目   5 个（3 个已发布 / 1 个待审核 / 1 个草稿）`);
push(`--   捐赠  ${donations.length} 笔（含 1 笔 PENDING、1 笔 FAILED 用于演示状态机）`);
push(`--   支出   6 笔（含 1 笔已冲销、1 笔冲销记录、1 笔待审核、1 笔已驳回）`);
push("--");
push(`-- 统一初始密码：${PASSWORD}（首次登录后请修改）`);
push("--");
push("-- ⚠️ 链上交易哈希为空是预期行为：种子数据代表「链下已有历史数据」，");
push("--    需执行重建脚本把这些记录补写到链上后，交易哈希才会回填。");
push("--    在此之前，验证接口对这些记录返回 NOT_ON_CHAIN（而非 MISMATCHED）。");
push("-- ============================================================");
push("");
push("USE charity_chain;");
push("");
push("-- 固定 UTC 会话时区：本库 DATETIME 存 UTC，若会话是 +08:00，");
push("-- NOW()/UNIX_TIMESTAMP() 会差 8 小时，导致摘要重算不一致。详见 db/schema.sql 顶部说明。");
push("SET time_zone = '+00:00';");
push("");
push("SET FOREIGN_KEY_CHECKS = 0;");
push("DELETE FROM operation_log;");
push("DELETE FROM project_progress;");
push("DELETE FROM blockchain_transaction;");
push("DELETE FROM chain_task;");
push("DELETE FROM expense_record;");
push("DELETE FROM donation_record;");
push("DELETE FROM charity_project;");
push("DELETE FROM file_attachment;");
push("DELETE FROM sys_user;");
push("SET FOREIGN_KEY_CHECKS = 1;");
push("");

// ---- 用户 ----
push("-- ---------------- 用户 ----------------");
for (const u of users) {
  const created = dt(cstEpoch(2026, 11, 15, 10, 0));
  push(
    "INSERT INTO sys_user (id, username, password_hash, nickname, email, role_code, " +
      "org_name, org_license, org_intro, status, created_at, updated_at) VALUES (" +
      [
        u.id,
        q(u.username),
        q(PWD_HASH),
        q(u.nickname),
        q(u.email),
        q(u.role),
        q(u.org[0]),
        q(u.org[1]),
        q(u.org[2]),
        1,
        q(created),
        q(created),
      ].join(", ") +
      ");"
  );
}
push("");

// ---- 项目 ----
push("-- ---------------- 公益项目 ----------------");
for (const p of projects) {
  const created = dt(p.start - 3 * 86400);
  const submitted = p.status === "DRAFT" ? null : dt(p.start - 2 * 86400);
  const published = p.status === "PUBLISHED" ? p.start : null;
  const chainKey = p.status === "PUBLISHED" ? recordKey(p.no) : null;
  const reviewedBy = p.status === "PUBLISHED" ? 2 : null;
  const reviewedAt = p.status === "PUBLISHED" ? p.start - 3600 : null;
  const remark =
    p.status === "PENDING_REVIEW" ? null : p.status === "PUBLISHED" ? "材料齐全，同意发布。" : null;

  push(
    "INSERT INTO charity_project (id, project_no, title, summary, content, cover_url, category_code, " +
      "org_user_id, target_amount, raised_amount, spent_amount, status, start_at, end_at, " +
      "submitted_at, published_at, review_remark, reviewed_by, reviewed_at, " +
      "chain_project_key, chain_tx_hash, version, created_at, updated_at) VALUES (" +
      [
        p.id,
        q(p.no),
        q(p.title),
        q(p.summary),
        q(p.content),
        "NULL",
        q(p.category),
        p.orgUserId,
        p.target,
        p.raised,
        p.spent,
        q(p.status),
        q(dt(p.start)),
        q(dt(p.end)),
        submitted ? q(submitted) : "NULL",
        published ? q(dt(published)) : "NULL",
        remark ? q(remark) : "NULL",
        reviewedBy ?? "NULL",
        reviewedAt ? q(dt(reviewedAt)) : "NULL",
        chainKey ? q(chainKey) : "NULL",
        "NULL",
        0,
        q(created),
        q(created),
      ].join(", ") +
      ");"
  );
}
push("");

// ---- 捐赠 ----
push("-- ---------------- 捐赠记录 ----------------");
for (const d of donations) {
  const created = dt(d.epoch);
  push(
    "INSERT INTO donation_record (id, donation_no, project_id, project_no, user_id, amount, donated_at, " +
      "status, digest, donor_ref, chain_record_key, chain_tx_hash, chain_block_number, " +
      "chain_confirmed_at, client_request_id, is_anonymous, remark, created_at, updated_at) VALUES (" +
      [
        d.id,
        q(d.donationNo),
        d.projectId,
        q(d.projectNo),
        d.userId,
        d.amount,
        q(created),
        q(d.status),
        q(d.digest),
        q(d.donorRef),
        d.chainRecordKey ? q(d.chainRecordKey) : "NULL",
        "NULL",
        "NULL",
        d.chainConfirmedAt ? q(dt(d.chainConfirmedAt)) : "NULL",
        q("seed-" + d.donationNo),
        d.anonymous,
        d.remark ? q(d.remark) : "NULL",
        q(created),
        q(created),
      ].join(", ") +
      ");"
  );
}
push("");

// ---- 支出 ----
push("-- ---------------- 支出与冲销 ----------------");
for (const e of expenses) {
  const created = dt(e.epoch - 1800);
  push(
    "INSERT INTO expense_record (id, expense_no, project_id, project_no, org_user_id, record_type, " +
      "reversal_of_id, amount, category_code, purpose, occurred_at, proof_file_id, proof_sha256, " +
      "digest, status, review_remark, reviewed_by, reviewed_at, chain_record_key, chain_tx_hash, " +
      "chain_block_number, chain_confirmed_at, created_at, updated_at) VALUES (" +
      [
        e.id,
        q(e.no),
        e.project.id,
        q(e.project.no),
        e.orgUserId,
        q(e.type),
        e.reversalOf ?? "NULL",
        e.amount,
        q(e.category),
        q(e.purpose),
        q(dt(e.epoch)),
        "NULL",
        q(e.proof),
        q(e.digest),
        q(e.status),
        e.reviewRemark ? q(e.reviewRemark) : "NULL",
        e.reviewedBy ?? "NULL",
        e.reviewedAt ? q(dt(e.reviewedAt)) : "NULL",
        e.chainRecordKey ? q(e.chainRecordKey) : "NULL",
        "NULL",
        "NULL",
        e.chainConfirmedAt ? q(dt(e.chainConfirmedAt)) : "NULL",
        q(created),
        q(created),
      ].join(", ") +
      ");"
  );
}
push("");

// ---- 项目进度 ----
push("-- ---------------- 项目执行进度 ----------------");
const progresses = [
  {
    id: 1,
    projectId: 1,
    title: "首批 620 套冬衣已发放至 6 所学校",
    content:
      "11 月 28 日至 12 月 1 日，志愿者分两组完成 6 所学校冬衣发放，共 620 名学生领取。现场照片与签收单已归档。",
    percent: 35,
    epoch: BASE_EPOCH - 3 * 86400,
    by: 3,
  },
  {
    id: 2,
    projectId: 1,
    title: "助学金第一批已拨付",
    content: "第一批助学金覆盖 3 所学校 320 名学生，每人 300 元，已于 12 月 1 日完成拨付并公示名单。",
    percent: 50,
    epoch: BASE_EPOCH - 1 * 86400,
    by: 3,
  },
  {
    id: 3,
    projectId: 2,
    title: "3 所小学净水设备已完成安装",
    content: "设备安装完毕并通水试运行，出水水质检测报告将于下周公示。",
    percent: 40,
    epoch: BASE_EPOCH - 2 * 86400,
    by: 4,
  },
];
for (const g of progresses) {
  push(
    "INSERT INTO project_progress (id, project_id, title, content, progress_percent, image_urls, " +
      "published_by, published_at, created_at) VALUES (" +
      [g.id, g.projectId, q(g.title), q(g.content), g.percent, "NULL", g.by, q(dt(g.epoch)), q(dt(g.epoch))].join(", ") +
      ");"
  );
}
push("");
push("-- ============================================================");
push("-- 一致性自查：以下三列必须相等，否则说明汇总字段与明细打架");
push("-- ============================================================");
push("SELECT p.project_no,");
push("       p.raised_amount                                   AS 存储_已筹,");
push("       (SELECT COALESCE(SUM(d.amount), 0) FROM donation_record d");
push("         WHERE d.project_id = p.id AND d.status = 'CONFIRMED')  AS 明细_已筹,");
push("       p.spent_amount                                    AS 存储_支出,");
push("       (SELECT COALESCE(SUM(e.amount), 0) FROM expense_record e");
push("         WHERE e.project_id = p.id AND e.record_type = 'EXPENSE'");
push("           AND e.status = 'CONFIRMED')                  AS 明细_支出,");
push("       p.available_amount                                AS 可用余额");
push("  FROM charity_project p ORDER BY p.id;");
push("");

const target = path.resolve(__dirname, "../seed.sql");
fs.writeFileSync(target, out.join("\n"), "utf8");

/* ============================================================
 * 九、控制台报告
 * ============================================================ */
console.log("已生成:", target);
console.log("账号:", users.length, "个，统一密码:", PASSWORD);
console.log("项目:", projects.length, "个");
console.log("捐赠:", donations.length, "笔");
console.log("支出:", expenses.length, "笔");
console.log("");
console.log("各项目资金概览（单位：分）:");
for (const p of projects) {
  console.log(
    `  ${p.no}  ${p.status.padEnd(14)} 已筹 ${String(p.raised).padStart(9)}  支出 ${String(p.spent).padStart(9)}  余额 ${String(p.raised - p.spent).padStart(9)}`
  );
}
console.log("");
console.log("摘要样例（DONATION / 第一笔）:");
const d0 = donations[0];
console.log("  canonical =", ["CC", "v1", "DONATION", d0.donationNo, d0.projectNo, d0.amount, d0.epoch, d0.donorRef].join("|"));
console.log("  digest    =", d0.digest);
