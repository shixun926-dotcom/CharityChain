const { expect } = require("chai");
const { ethers } = require("hardhat");
const { loadFixture } = require("@nomicfoundation/hardhat-toolbox/network-helpers");

/**
 * CharityChain 合约单元测试
 * 用例编号与《项目设计文档 v2.0》11.2「合约层」逐条对应：
 *   TC-C01 ~ TC-C18
 */
describe("CharityChain 存证合约", function () {
  // ---- 固定测试数据（与文档附录 B 的单号规则一致）----
  const PROJECT_NO = "PRJ20261201000008";
  const DONATION_NO = "DNT20261202000137";
  const EXPENSE_NO = "EXP20261203000021";
  const REVERSAL_NO = "REV20261204000003";

  // recordKey = keccak256(utf8(单号))，见文档附录 B
  const key = (bizNo) => ethers.keccak256(ethers.toUtf8Bytes(bizNo));
  // 摘要：测试里只关心「存进去什么、取出来是否一致」，用固定串代替真实 SHA-256
  const digestOf = (label) => ethers.id(label);
  const STARTED_AT = 1796000000n;
  const DONATED_AT = 1796199072n;
  const OCCURRED_AT = 1796288000n;

  const PROJECT_KEY = key(PROJECT_NO);
  const DONATION_KEY = key(DONATION_NO);
  const EXPENSE_KEY = key(EXPENSE_NO);
  const REVERSAL_KEY = key(REVERSAL_NO);

  // 派生捐赠人地址：address(uint160(keccak256("CC_DONOR_V1" + userId)))，
  // 与设计文档 5.2「捐赠人标识的设计」一致。getAddress 负责补齐 EIP-55 校验和。
  const deriveDonorRef = (userId) =>
    ethers.getAddress(
      "0x" + ethers.keccak256(ethers.toUtf8Bytes("CC_DONOR_V1" + userId)).slice(-40)
    );
  const DONOR_REF = deriveDonorRef("12");

  /** 部署合约并创建一个目标 100 万元（100,000,000 分）的项目 */
  async function deployFixture() {
    const [owner, operator, stranger] = await ethers.getSigners();
    const Factory = await ethers.getContractFactory("CharityChain");
    const chain = await Factory.deploy();
    await chain.waitForDeployment();

    // owner 默认已是 operator，这里额外授权一个运营方账户
    await chain.connect(owner).setOperator(operator.address, true);

    await chain
      .connect(operator)
      .createProject(PROJECT_KEY, PROJECT_NO, 100000000n, STARTED_AT, digestOf("project-digest"));

    return { chain, owner, operator, stranger };
  }

  /** 在项目上记录一笔捐赠，使余额 = amount */
  async function withBalance(chain, operator, amount) {
    await chain
      .connect(operator)
      .donate(PROJECT_KEY, DONATION_KEY, DONOR_REF, amount, DONATED_AT, digestOf("donation-digest"));
  }

  // ==========================================================
  // 权限
  // ==========================================================

  // TC-C01
  it("TC-C01 部署后 owner 是部署者且已是 operator", async function () {
    const { chain, owner } = await loadFixture(deployFixture);
    expect(await chain.owner()).to.equal(owner.address);
    expect(await chain.operators(owner.address)).to.equal(true);
  });

  // TC-C02
  it("TC-C02 非 operator 调用 createProject 应 revert NotOperator", async function () {
    const { chain, stranger } = await deployFixture();
    await expect(
      chain
        .connect(stranger)
        .createProject(key("PRJ-HACK"), "PRJ-HACK", 1000n, STARTED_AT, digestOf("x"))
    ).to.be.revertedWithCustomError(chain, "NotOperator");
  });

  // TC-C17
  it("TC-C17 非 owner 调用 setOperator 应 revert NotOwner", async function () {
    const { chain, operator, stranger } = await loadFixture(deployFixture);
    await expect(
      chain.connect(stranger).setOperator(stranger.address, true)
    ).to.be.revertedWithCustomError(chain, "NotOwner");
    // operator 有写权限但不是 owner，同样不能授权他人
    await expect(
      chain.connect(operator).setOperator(stranger.address, true)
    ).to.be.revertedWithCustomError(chain, "NotOwner");
  });

  // ==========================================================
  // 项目
  // ==========================================================

  // TC-C03
  it("TC-C03 创建项目成功：发出事件且可查询", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    const newKey = key("PRJ20261205000009");

    await expect(
      chain
        .connect(operator)
        .createProject(newKey, "PRJ20261205000009", 5000000n, STARTED_AT, digestOf("p2"))
    )
      .to.emit(chain, "ProjectCreated")
      .withArgs(newKey, "PRJ20261205000009", 5000000n, STARTED_AT);

    const info = await chain.getProjectInfo(newKey);
    expect(info.projectNo).to.equal("PRJ20261205000009");
    expect(info.targetAmount).to.equal(5000000n);
    expect(info.raisedAmount).to.equal(0n);
    expect(info.balance).to.equal(0n);
    expect(info.startedAt).to.equal(STARTED_AT);
    expect(info.digest).to.equal(digestOf("p2"));
    expect(await chain.projectCount()).to.equal(2n);
  });

  // TC-C04
  it("TC-C04 重复 projectKey 创建应 revert RecordExists", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await expect(
      chain
        .connect(operator)
        .createProject(PROJECT_KEY, PROJECT_NO, 1000n, STARTED_AT, digestOf("dup"))
    )
      .to.be.revertedWithCustomError(chain, "RecordExists")
      .withArgs(PROJECT_KEY);
  });

  // TC-C05
  it("TC-C05 目标金额为 0 应 revert InvalidAmount", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await expect(
      chain
        .connect(operator)
        .createProject(key("PRJ-ZERO"), "PRJ-ZERO", 0n, STARTED_AT, digestOf("z"))
    ).to.be.revertedWithCustomError(chain, "InvalidAmount");
  });

  it("TC-C05b 空项目单号应 revert EmptyValue", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await expect(
      chain.connect(operator).createProject(key("PRJ-EMPTY"), "", 1000n, STARTED_AT, digestOf("e"))
    ).to.be.revertedWithCustomError(chain, "EmptyValue");
  });

  // ==========================================================
  // 捐赠
  // ==========================================================

  // TC-C06
  it("TC-C06 向不存在的项目捐赠应 revert ProjectNotFound", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    const ghostKey = key("PRJ-NOT-EXIST");
    await expect(
      chain
        .connect(operator)
        .donate(ghostKey, key("DNT-GHOST"), DONOR_REF, 100n, DONATED_AT, digestOf("g"))
    )
      .to.be.revertedWithCustomError(chain, "ProjectNotFound")
      .withArgs(ghostKey);
  });

  // TC-C07
  it("TC-C07 正常捐赠后余额与已筹同步增加，并发出事件", async function () {
    const { chain, operator } = await loadFixture(deployFixture);

    await expect(
      chain
        .connect(operator)
        .donate(PROJECT_KEY, DONATION_KEY, DONOR_REF, 500000n, DONATED_AT, digestOf("d"))
    )
      .to.emit(chain, "DonationRecorded")
      .withArgs(PROJECT_KEY, DONATION_KEY, DONOR_REF, 500000n, DONATED_AT);

    const info = await chain.getProjectInfo(PROJECT_KEY);
    expect(info.raisedAmount).to.equal(500000n);
    expect(info.balance).to.equal(500000n);
    expect(await chain.getProjectBalance(PROJECT_KEY)).to.equal(500000n);

    const donation = await chain.getDonation(DONATION_KEY);
    expect(donation.projectKey).to.equal(PROJECT_KEY);
    expect(donation.amount).to.equal(500000n);
    expect(donation.donor).to.equal(DONOR_REF);
    expect(donation.donatedAt).to.equal(DONATED_AT);
  });

  // TC-C08
  it("TC-C08 重复 donationKey 捐赠应 revert RecordExists", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await withBalance(chain, operator, 100n);
    await expect(
      chain
        .connect(operator)
        .donate(PROJECT_KEY, DONATION_KEY, DONOR_REF, 100n, DONATED_AT, digestOf("d"))
    )
      .to.be.revertedWithCustomError(chain, "RecordExists")
      .withArgs(DONATION_KEY);
  });

  it("TC-C08b 捐赠金额为 0 应 revert InvalidAmount", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await expect(
      chain
        .connect(operator)
        .donate(PROJECT_KEY, DONATION_KEY, DONOR_REF, 0n, DONATED_AT, digestOf("d"))
    ).to.be.revertedWithCustomError(chain, "InvalidAmount");
  });

  it("TC-C08c 捐赠人为零地址应 revert ZeroAddress", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await expect(
      chain
        .connect(operator)
        .donate(PROJECT_KEY, DONATION_KEY, ethers.ZeroAddress, 100n, DONATED_AT, digestOf("d"))
    ).to.be.revertedWithCustomError(chain, "ZeroAddress");
  });

  // ==========================================================
  // 支出与超支防护
  // ==========================================================

  // TC-C09
  it("TC-C09 支出超过余额应 revert InsufficientBalance(余额, 支出额)", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await withBalance(chain, operator, 100n);

    await expect(
      chain
        .connect(operator)
        .recordExpense(PROJECT_KEY, EXPENSE_KEY, 101n, OCCURRED_AT, digestOf("proof"), digestOf("e"))
    )
      .to.be.revertedWithCustomError(chain, "InsufficientBalance")
      .withArgs(100n, 101n);
  });

  // TC-C10
  it("TC-C10 支出等于余额应成功且余额归零", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await withBalance(chain, operator, 100n);

    await expect(
      chain
        .connect(operator)
        .recordExpense(PROJECT_KEY, EXPENSE_KEY, 100n, OCCURRED_AT, digestOf("proof"), digestOf("e"))
    )
      .to.emit(chain, "ExpenseRecorded")
      .withArgs(PROJECT_KEY, EXPENSE_KEY, 100n, OCCURRED_AT, digestOf("proof"));

    expect(await chain.getProjectBalance(PROJECT_KEY)).to.equal(0n);
    // 已筹不变，只有余额减少
    const info = await chain.getProjectInfo(PROJECT_KEY);
    expect(info.raisedAmount).to.equal(100n);
    expect(info.balance).to.equal(0n);
  });

  it("TC-C10b 支出后可继续支出直到余额为 0，再支出必失败", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await withBalance(chain, operator, 100n);
    const k1 = key("EXP-A");
    const k2 = key("EXP-B");
    await chain.connect(operator).recordExpense(PROJECT_KEY, k1, 60n, OCCURRED_AT, digestOf("p1"), digestOf("e1"));
    expect(await chain.getProjectBalance(PROJECT_KEY)).to.equal(40n);
    await chain.connect(operator).recordExpense(PROJECT_KEY, k2, 40n, OCCURRED_AT, digestOf("p2"), digestOf("e2"));
    expect(await chain.getProjectBalance(PROJECT_KEY)).to.equal(0n);

    await expect(
      chain
        .connect(operator)
        .recordExpense(PROJECT_KEY, key("EXP-C"), 1n, OCCURRED_AT, digestOf("p3"), digestOf("e3"))
    )
      .to.be.revertedWithCustomError(chain, "InsufficientBalance")
      .withArgs(0n, 1n);
  });

  // TC-C18
  it("TC-C18 支出金额接近 uint256 上限时因余额不足被拒，不发生溢出", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await withBalance(chain, operator, 1000n);

    await expect(
      chain
        .connect(operator)
        .recordExpense(
          PROJECT_KEY,
          EXPENSE_KEY,
          ethers.MaxUint256,
          OCCURRED_AT,
          digestOf("proof"),
          digestOf("e")
        )
    )
      .to.be.revertedWithCustomError(chain, "InsufficientBalance")
      .withArgs(1000n, ethers.MaxUint256);
  });

  // ==========================================================
  // 冲销
  // ==========================================================

  /** 建一个「余额 200，已支出 50」的场景 */
  async function reversedFixture() {
    const base = await deployFixture();
    const { chain, operator } = base;
    await withBalance(chain, operator, 200n);
    await chain
      .connect(operator)
      .recordExpense(PROJECT_KEY, EXPENSE_KEY, 50n, OCCURRED_AT, digestOf("proof"), digestOf("exp-digest"));
    return base;
  }

  // TC-C11
  it("TC-C11 冲销已记录支出：余额回补、原记录标记 reversed、发出事件", async function () {
    const { chain, operator } = await loadFixture(reversedFixture);
    expect(await chain.getProjectBalance(PROJECT_KEY)).to.equal(150n);

    await expect(
      chain
        .connect(operator)
        .reverseExpense(PROJECT_KEY, REVERSAL_KEY, EXPENSE_KEY, OCCURRED_AT, digestOf("rev-digest"))
    )
      .to.emit(chain, "ExpenseReversed")
      .withArgs(PROJECT_KEY, REVERSAL_KEY, EXPENSE_KEY, 50n, OCCURRED_AT);

    // 余额回补到 200
    expect(await chain.getProjectBalance(PROJECT_KEY)).to.equal(200n);

    // 原记录金额与摘要不变，只是被标记
    const original = await chain.getExpense(EXPENSE_KEY);
    expect(original.amount).to.equal(50n);
    expect(original.digest).to.equal(digestOf("exp-digest"));
    expect(original.reversed).to.equal(true);

    // 冲销记录指向原记录
    const reversal = await chain.getExpense(REVERSAL_KEY);
    expect(reversal.amount).to.equal(50n);
    expect(reversal.reversalOf).to.equal(EXPENSE_KEY);
    expect(reversal.reversed).to.equal(false);
  });

  // TC-C12
  it("TC-C12 重复冲销同一支出应 revert AlreadyReversed", async function () {
    const { chain, operator } = await loadFixture(reversedFixture);
    await chain
      .connect(operator)
      .reverseExpense(PROJECT_KEY, REVERSAL_KEY, EXPENSE_KEY, OCCURRED_AT, digestOf("rev-digest"));

    const secondReversalKey = key("REV20261204000099");
    await expect(
      chain
        .connect(operator)
        .reverseExpense(PROJECT_KEY, secondReversalKey, EXPENSE_KEY, OCCURRED_AT, digestOf("rev2"))
    )
      .to.be.revertedWithCustomError(chain, "AlreadyReversed")
      .withArgs(EXPENSE_KEY);
  });

  // TC-C13
  it("TC-C13 冲销一条冲销记录应 revert NestedReversal", async function () {
    const { chain, operator } = await loadFixture(reversedFixture);
    await chain
      .connect(operator)
      .reverseExpense(PROJECT_KEY, REVERSAL_KEY, EXPENSE_KEY, OCCURRED_AT, digestOf("rev-digest"));

    await expect(
      chain
        .connect(operator)
        .reverseExpense(
          PROJECT_KEY,
          key("REV-NESTED"),
          REVERSAL_KEY,
          OCCURRED_AT,
          digestOf("nested")
        )
    ).to.be.revertedWithCustomError(chain, "NestedReversal");
  });

  // TC-C14
  it("TC-C14 冲销时传入错误 projectKey 应 revert ProjectMismatch", async function () {
    const { chain, operator } = await loadFixture(reversedFixture);
    const wrongProjectKey = key("PRJ-OTHER");
    await expect(
      chain
        .connect(operator)
        .reverseExpense(wrongProjectKey, REVERSAL_KEY, EXPENSE_KEY, OCCURRED_AT, digestOf("rev"))
    ).to.be.revertedWithCustomError(chain, "ProjectMismatch");
  });

  it("TC-C14b 冲销不存在的支出应 revert RecordNotFound", async function () {
    const { chain, operator } = await loadFixture(reversedFixture);
    const ghost = key("EXP-GHOST");
    await expect(
      chain
        .connect(operator)
        .reverseExpense(PROJECT_KEY, REVERSAL_KEY, ghost, OCCURRED_AT, digestOf("rev"))
    )
      .to.be.revertedWithCustomError(chain, "RecordNotFound")
      .withArgs(ghost);
  });

  // ==========================================================
  // 摘要验证
  // ==========================================================

  // TC-C15
  it("TC-C15 verifyRecord 摘要正确时返回 true 与记录时间", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await chain
      .connect(operator)
      .donate(PROJECT_KEY, DONATION_KEY, DONOR_REF, 500000n, DONATED_AT, digestOf("right"));

    const [matched, recordedAt] = await chain.verifyRecord(1, DONATION_KEY, digestOf("right"));
    expect(matched).to.equal(true);
    expect(recordedAt).to.equal(DONATED_AT);

    // 项目与支出类型同样可验证
    const [projMatched] = await chain.verifyRecord(0, PROJECT_KEY, digestOf("project-digest"));
    expect(projMatched).to.equal(true);

    await chain
      .connect(operator)
      .recordExpense(PROJECT_KEY, EXPENSE_KEY, 100n, OCCURRED_AT, digestOf("proof"), digestOf("exp"));
    const [expMatched, expTime] = await chain.verifyRecord(2, EXPENSE_KEY, digestOf("exp"));
    expect(expMatched).to.equal(true);
    expect(expTime).to.equal(OCCURRED_AT);
  });

  // TC-C16
  it("TC-C16 verifyRecord 摘要错误时返回 false 而非 revert", async function () {
    const { chain, operator } = await loadFixture(deployFixture);
    await chain
      .connect(operator)
      .donate(PROJECT_KEY, DONATION_KEY, DONOR_REF, 500000n, DONATED_AT, digestOf("right"));

    const [matched, recordedAt] = await chain.verifyRecord(1, DONATION_KEY, digestOf("tampered"));
    expect(matched).to.equal(false);
    // 即便不匹配，仍返回链上记录时间，便于页面展示「链上原始时间」
    expect(recordedAt).to.equal(DONATED_AT);
  });

  it("TC-C16b verifyRecord 查询不存在的记录应 revert RecordNotFound", async function () {
    const { chain } = await loadFixture(deployFixture);
    const ghost = key("DNT-GHOST");
    await expect(chain.verifyRecord(1, ghost, digestOf("x")))
      .to.be.revertedWithCustomError(chain, "RecordNotFound")
      .withArgs(ghost);
  });

  // ==========================================================
  // 幂等预检
  // ==========================================================

  it("TC-C19 recordExists 可区分三类记录且对新键返回 false", async function () {
    const { chain } = await loadFixture(deployFixture);
    expect(await chain.recordExists(0, PROJECT_KEY)).to.equal(true);
    expect(await chain.recordExists(1, DONATION_KEY)).to.equal(false);
    expect(await chain.recordExists(2, EXPENSE_KEY)).to.equal(false);
    // 越界类型按约定返回 false，不 revert
    expect(await chain.recordExists(9, PROJECT_KEY)).to.equal(false);
  });

  // ==========================================================
  // 不可篡改性
  // ==========================================================

  it("TC-C20 ABI 中不存在任何可修改历史记录的写方法", async function () {
    const { chain } = await loadFixture(deployFixture);
    // interface.fragments 是数组，需按 fragment 类型筛选
    const writeFns = chain.interface.fragments
      .filter(
        (f) =>
          f.type === "function" &&
          (f.stateMutability === "nonpayable" || f.stateMutability === "payable")
      )
      .map((f) => f.name.toLowerCase());

    // 只允许这些写方法存在
    const allowed = [
      "setoperator",
      "transferownership",
      "createproject",
      "donate",
      "recordexpense",
      "reverseexpense",
    ];
    expect(writeFns.sort()).to.deep.equal(allowed.sort());

    // 明确断言不存在修改/删除类方法
    for (const forbidden of ["update", "edit", "delete", "remove", "setamount", "setdigest"]) {
      expect(writeFns.some((f) => f.includes(forbidden))).to.equal(false);
    }
  });
});
