/**
 * 善链 CharityChain · 种子数据完整性校验
 *
 * 校验两件事：
 *   1. 每条已上链业务的 digest，能否从数据库现有字段按 5.5 规范重算出来（必须一致）；
 *   2. 项目汇总字段（raised_amount / spent_amount）是否等于明细聚合。
 *
 * 这两条一旦不成立，意味着「验证功能」会对正常数据显示 MISMATCHED，
 * 看起来像被篡改，实际是数据或计算口径错了。
 *
 * 用法：
 *   MYSQL_PWD=你的密码 node db/tools/verify-digest.js
 * 可选环境变量：
 *   MYSQL_BIN    mysql 客户端完整路径（默认自动探测）
 *   MYSQL_HOST   默认 127.0.0.1
 *   MYSQL_PORT   默认 3306
 *   MYSQL_USER   默认 root
 *   DB_NAME      默认 charity_chain
 */
const crypto = require("node:crypto");
const fs = require("node:fs");
const { execFileSync } = require("node:child_process");

const sha256Hex = (s) => crypto.createHash("sha256").update(s, "utf8").digest("hex");

function resolveMysql() {
  if (process.env.MYSQL_BIN) return process.env.MYSQL_BIN;
  const candidates = [
    "C:/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe",
    "C:/Program Files/MySQL/MySQL Server 8.4/bin/mysql.exe",
    "/usr/bin/mysql",
    "/usr/local/bin/mysql",
    "/opt/homebrew/bin/mysql",
  ];
  for (const c of candidates) {
    if (fs.existsSync(c)) return c;
  }
  return "mysql"; // 交给 PATH
}

const MYSQL = resolveMysql();
const HOST = process.env.MYSQL_HOST || "127.0.0.1";
const PORT = process.env.MYSQL_PORT || "3306";
const USER = process.env.MYSQL_USER || "root";
const DB = process.env.DB_NAME || "charity_chain";

/** 执行查询，返回二维数组（TAB 分隔，-N 无表头） */
function query(sql) {
  const out = execFileSync(
    MYSQL,
    [
      "-h", HOST,
      "-P", PORT,
      "-u", USER,
      "--default-character-set=utf8mb4",
      // 关键：固定 UTC 会话时区，否则 UNIX_TIMESTAMP 会把 UTC 值当本地时间，凭空少 8 小时
      "--init-command=SET time_zone='+00:00'",
      "-N", "-B", DB,
      "-e", sql,
    ],
    { encoding: "utf8", maxBuffer: 32 * 1024 * 1024, env: process.env }
  );
  // Windows 下 mysql 客户端输出 CRLF，必须按 \r?\n 切分并对单元格 trim，
  // 否则最后一列会带上 \r，导致「明明相同却判不相等」。
  return out
    .split(/\r?\n/)
    .filter((line) => line.trim() !== "")
    .map((line) => line.split("\t").map((cell) => cell.trim()));
}

function buildCanonical(type, bizNo, projectNo, amountCent, epochSecond, extra) {
  return ["CC", "v1", type, bizNo, projectNo, String(amountCent), String(epochSecond), extra].join("|");
}

let checked = 0;
let failed = 0;

function check(rows, type) {
  for (const row of rows) {
    const [bizNo, projectNo, amount, epoch, extra, storedDigest] = row;
    const canonical = buildCanonical(type, bizNo, projectNo, amount, epoch, extra);
    const computed = sha256Hex(canonical);
    checked += 1;
    if (computed !== storedDigest) {
      failed += 1;
      console.error(`  ✗ ${type} ${bizNo}`);
      console.error(`    canonical: ${canonical}`);
      console.error(`    计算值:    ${computed}`);
      console.error(`    存储值:    ${storedDigest}`);
    }
  }
}

console.log("== 摘要重算校验 ==");

const donations = query(`
  SELECT donation_no, project_no, amount, UNIX_TIMESTAMP(donated_at), donor_ref, digest
    FROM donation_record WHERE status = 'CONFIRMED' ORDER BY id`);
check(donations, "DONATION");
console.log(`  捐赠  ${donations.length} 条`);

const expenses = query(`
  SELECT expense_no, project_no, amount, UNIX_TIMESTAMP(occurred_at),
         CONCAT(category_code, ':', proof_sha256), digest
    FROM expense_record
   WHERE record_type = 'EXPENSE' AND status IN ('CONFIRMED', 'REVERSED') ORDER BY id`);
check(expenses, "EXPENSE");
console.log(`  支出  ${expenses.length} 条`);

const reversals = query(`
  SELECT r.expense_no, r.project_no, r.amount, UNIX_TIMESTAMP(r.occurred_at), o.expense_no, r.digest
    FROM expense_record r JOIN expense_record o ON r.reversal_of_id = o.id
   WHERE r.record_type = 'REVERSAL' ORDER BY r.id`);
check(reversals, "REVERSAL");
console.log(`  冲销  ${reversals.length} 条`);

console.log("\n== 汇总字段与明细一致性 ==");
const projects = query(`
  SELECT p.project_no, p.raised_amount, p.spent_amount, p.available_amount,
         (SELECT COALESCE(SUM(d.amount), 0) FROM donation_record d
           WHERE d.project_id = p.id AND d.status = 'CONFIRMED') AS calc_raised,
         (SELECT COALESCE(SUM(e.amount), 0) FROM expense_record e
           WHERE e.project_id = p.id AND e.record_type = 'EXPENSE'
             AND e.status = 'CONFIRMED') AS calc_spent
    FROM charity_project p ORDER BY p.id`);

for (const [no, raised, spent, available, calcRaised, calcSpent] of projects) {
  const okRaised = String(raised) === String(calcRaised);
  const okSpent = String(spent) === String(calcSpent);
  const okBalance = Number(available) === Number(calcRaised) - Number(calcSpent);
  checked += 1;
  if (!okRaised || !okSpent || !okBalance) {
    failed += 1;
    console.error(
      `  ✗ ${no}  已筹 ${raised}/${calcRaised}  支出 ${spent}/${calcSpent}  余额 ${available}`
    );
  } else {
    console.log(`  ✓ ${no}  已筹 ${raised}  支出 ${spent}  余额 ${available}`);
  }
}

console.log("");
if (failed === 0) {
  console.log(`校验通过：共 ${checked} 项，全部一致。`);
  process.exit(0);
} else {
  console.error(`校验失败：共 ${checked} 项，${failed} 项不一致。`);
  process.exit(1);
}
