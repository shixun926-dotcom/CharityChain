// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

/**
 * @title 善链 CharityChain 存证合约
 * @notice 仅保存公益项目、捐赠、支出三类记录的关键字段与数据摘要。
 *         金额单位统一为「分」。所有写操作仅限 operator 白名单。
 *         记录一经写入不可修改、不可删除，更正通过冲销记录表达。
 */
contract CharityChain {
    /* ========================= 权限 ========================= */

    address public owner;
    mapping(address => bool) public operators;

    /* ========================= 数据结构 ========================= */

    struct Project {
        string  projectNo;      // 业务项目单号
        uint256 targetAmount;   // 目标金额（分）
        uint256 raisedAmount;   // 累计已筹（分），仅含已确认捐赠
        uint256 balance;        // 可用余额（分）= raised - spent
        uint64  startedAt;      // 立项/开始时间（UTC 秒）
        bytes32 digest;         // 项目信息摘要
        bool    exists;
    }

    struct Donation {
        bytes32 projectKey;
        uint256 amount;         // 分
        address donor;          // 派生地址，非真实钱包
        uint64  donatedAt;      // UTC 秒
        bytes32 digest;
        bool    exists;
    }

    struct Expense {
        bytes32 projectKey;
        uint256 amount;         // 分
        uint64  occurredAt;     // UTC 秒
        bytes32 proofDigest;    // 证明材料文件 SHA-256
        bytes32 reversalOf;     // 非零表示这是一条冲销记录，指向原支出 recordKey
        bytes32 digest;
        bool    exists;
        bool    reversed;       // 是否已被冲销
    }

    mapping(bytes32 => Project)  private _projects;
    mapping(bytes32 => Donation) private _donations;
    mapping(bytes32 => Expense)  private _expenses;

    bytes32[] private _projectKeys;

    /* ========================= 事件 ========================= */

    event OperatorSet(address indexed account, bool allowed);
    event OwnershipTransferred(address indexed from, address indexed to);

    event ProjectCreated(
        bytes32 indexed projectKey,
        string  projectNo,
        uint256 targetAmount,
        uint64  startedAt
    );

    event DonationRecorded(
        bytes32 indexed projectKey,
        bytes32 indexed donationKey,
        address indexed donor,
        uint256 amount,
        uint64  donatedAt
    );

    event ExpenseRecorded(
        bytes32 indexed projectKey,
        bytes32 indexed expenseKey,
        uint256 amount,
        uint64  occurredAt,
        bytes32 proofDigest
    );

    event ExpenseReversed(
        bytes32 indexed projectKey,
        bytes32 indexed reversalKey,
        bytes32 indexed originalKey,
        uint256 amount,
        uint64  occurredAt
    );

    /* ========================= 自定义错误 ========================= */

    error NotOwner();
    error NotOperator();
    error ZeroAddress();
    error EmptyValue();
    error InvalidAmount();
    error InvalidTimestamp();
    error RecordExists(bytes32 key);
    error RecordNotFound(bytes32 key);
    error ProjectNotFound(bytes32 key);
    error ProjectMismatch();
    error InsufficientBalance(uint256 balance, uint256 required);
    error AlreadyReversed(bytes32 key);
    error NestedReversal();

    /* ========================= 修饰器 ========================= */

    modifier onlyOwner() {
        if (msg.sender != owner) revert NotOwner();
        _;
    }

    modifier onlyOperator() {
        if (!operators[msg.sender]) revert NotOperator();
        _;
    }

    constructor() {
        owner = msg.sender;
        operators[msg.sender] = true;
        emit OperatorSet(msg.sender, true);
    }

    /* ========================= 权限管理 ========================= */

    /// @notice 增删运营方地址（后端服务账户）。仅 owner 可调用。
    function setOperator(address account, bool allowed) external onlyOwner {
        if (account == address(0)) revert ZeroAddress();
        operators[account] = allowed;
        emit OperatorSet(account, allowed);
    }

    /// @notice 移交合约所有权。仅 owner 可调用。
    function transferOwnership(address newOwner) external onlyOwner {
        if (newOwner == address(0)) revert ZeroAddress();
        emit OwnershipTransferred(owner, newOwner);
        owner = newOwner;
    }

    /* ========================= 写入 ========================= */

    /// @notice 创建公益项目存证。projectKey 由链下按 keccak256(projectNo) 计算。
    function createProject(
        bytes32 projectKey,
        string calldata projectNo,
        uint256 targetAmount,
        uint64  startedAt,
        bytes32 digest
    ) external onlyOperator {
        if (projectKey == bytes32(0)) revert EmptyValue();
        if (bytes(projectNo).length == 0) revert EmptyValue();
        if (_projects[projectKey].exists) revert RecordExists(projectKey);
        if (targetAmount == 0) revert InvalidAmount();
        if (startedAt == 0) revert InvalidTimestamp();

        _projects[projectKey] = Project({
            projectNo:    projectNo,
            targetAmount: targetAmount,
            raisedAmount: 0,
            balance:      0,
            startedAt:    startedAt,
            digest:       digest,
            exists:       true
        });
        _projectKeys.push(projectKey);

        emit ProjectCreated(projectKey, projectNo, targetAmount, startedAt);
    }

    /// @notice 记录一笔捐赠。金额累加到项目已筹与余额。
    function donate(
        bytes32 projectKey,
        bytes32 donationKey,
        address donor,
        uint256 amount,
        uint64  donatedAt,
        bytes32 digest
    ) external onlyOperator {
        Project storage p = _projects[projectKey];
        if (!p.exists) revert ProjectNotFound(projectKey);
        if (donationKey == bytes32(0)) revert EmptyValue();
        if (_donations[donationKey].exists) revert RecordExists(donationKey);
        if (amount == 0) revert InvalidAmount();
        if (donor == address(0)) revert ZeroAddress();
        if (donatedAt == 0) revert InvalidTimestamp();

        _donations[donationKey] = Donation({
            projectKey: projectKey,
            amount:     amount,
            donor:      donor,
            donatedAt:  donatedAt,
            digest:     digest,
            exists:     true
        });

        p.raisedAmount += amount;
        p.balance      += amount;

        emit DonationRecorded(projectKey, donationKey, donor, amount, donatedAt);
    }

    /// @notice 记录一笔资金支出。余额不足时 revert —— 这是防超支的最终防线。
    function recordExpense(
        bytes32 projectKey,
        bytes32 expenseKey,
        uint256 amount,
        uint64  occurredAt,
        bytes32 proofDigest,
        bytes32 digest
    ) external onlyOperator {
        Project storage p = _projects[projectKey];
        if (!p.exists) revert ProjectNotFound(projectKey);
        if (expenseKey == bytes32(0)) revert EmptyValue();
        if (_expenses[expenseKey].exists) revert RecordExists(expenseKey);
        if (amount == 0) revert InvalidAmount();
        if (occurredAt == 0) revert InvalidTimestamp();
        if (amount > p.balance) revert InsufficientBalance(p.balance, amount);

        _expenses[expenseKey] = Expense({
            projectKey:  projectKey,
            amount:      amount,
            occurredAt:  occurredAt,
            proofDigest: proofDigest,
            reversalOf:  bytes32(0),
            digest:      digest,
            exists:      true,
            reversed:    false
        });

        p.balance -= amount;

        emit ExpenseRecorded(projectKey, expenseKey, amount, occurredAt, proofDigest);
    }

    /// @notice 冲销一笔已记录的支出，回补项目余额。原记录被标记 reversed，数据不改。
    function reverseExpense(
        bytes32 projectKey,
        bytes32 reversalKey,
        bytes32 originalKey,
        uint64  occurredAt,
        bytes32 digest
    ) external onlyOperator {
        Expense storage orig = _expenses[originalKey];
        if (!orig.exists) revert RecordNotFound(originalKey);
        if (orig.projectKey != projectKey) revert ProjectMismatch();
        if (orig.reversalOf != bytes32(0)) revert NestedReversal();
        if (orig.reversed) revert AlreadyReversed(originalKey);

        Project storage p = _projects[projectKey];
        if (!p.exists) revert ProjectNotFound(projectKey);
        if (reversalKey == bytes32(0)) revert EmptyValue();
        if (_expenses[reversalKey].exists) revert RecordExists(reversalKey);

        orig.reversed = true;
        p.balance += orig.amount;

        _expenses[reversalKey] = Expense({
            projectKey:  projectKey,
            amount:      orig.amount,
            occurredAt:  occurredAt,
            proofDigest: bytes32(0),
            reversalOf:  originalKey,
            digest:      digest,
            exists:      true,
            reversed:    false
        });

        emit ExpenseReversed(projectKey, reversalKey, originalKey, orig.amount, occurredAt);
    }

    /* ========================= 查询 ========================= */

    function getProjectInfo(bytes32 projectKey)
        external
        view
        returns (
            string memory projectNo,
            uint256 targetAmount,
            uint256 raisedAmount,
            uint256 balance,
            uint64  startedAt,
            bytes32 digest
        )
    {
        Project storage p = _projects[projectKey];
        if (!p.exists) revert ProjectNotFound(projectKey);
        return (p.projectNo, p.targetAmount, p.raisedAmount, p.balance, p.startedAt, p.digest);
    }

    function getDonation(bytes32 donationKey)
        external
        view
        returns (
            bytes32 projectKey,
            uint256 amount,
            address donor,
            uint64  donatedAt,
            bytes32 digest
        )
    {
        Donation storage d = _donations[donationKey];
        if (!d.exists) revert RecordNotFound(donationKey);
        return (d.projectKey, d.amount, d.donor, d.donatedAt, d.digest);
    }

    function getExpense(bytes32 expenseKey)
        external
        view
        returns (
            bytes32 projectKey,
            uint256 amount,
            uint64  occurredAt,
            bytes32 proofDigest,
            bytes32 reversalOf,
            bytes32 digest,
            bool    reversed
        )
    {
        Expense storage e = _expenses[expenseKey];
        if (!e.exists) revert RecordNotFound(expenseKey);
        return (e.projectKey, e.amount, e.occurredAt, e.proofDigest, e.reversalOf, e.digest, e.reversed);
    }

    function getProjectBalance(bytes32 projectKey) external view returns (uint256) {
        if (!_projects[projectKey].exists) revert ProjectNotFound(projectKey);
        return _projects[projectKey].balance;
    }

    /// @notice 记录是否存在（用于上链前的幂等预检）
    function recordExists(uint8 recordType, bytes32 key) external view returns (bool) {
        if (recordType == 0) return _projects[key].exists;
        if (recordType == 1) return _donations[key].exists;
        if (recordType == 2) return _expenses[key].exists;
        return false;
    }

    /**
     * @notice 链上摘要比对
     * @param recordType 0=项目 1=捐赠 2=支出/冲销
     * @param key 记录键
     * @param expectedDigest 链下重算得到的摘要
     * @return matched 是否一致
     * @return recordedAt 链上记录的事件时间（UTC 秒）
     */
    function verifyRecord(uint8 recordType, bytes32 key, bytes32 expectedDigest)
        external
        view
        returns (bool matched, uint64 recordedAt)
    {
        if (recordType == 0) {
            Project storage p = _projects[key];
            if (!p.exists) revert RecordNotFound(key);
            return (p.digest == expectedDigest, p.startedAt);
        }
        if (recordType == 1) {
            Donation storage d = _donations[key];
            if (!d.exists) revert RecordNotFound(key);
            return (d.digest == expectedDigest, d.donatedAt);
        }
        if (recordType == 2) {
            Expense storage e = _expenses[key];
            if (!e.exists) revert RecordNotFound(key);
            return (e.digest == expectedDigest, e.occurredAt);
        }
        revert RecordNotFound(key);
    }

    function projectCount() external view returns (uint256) {
        return _projectKeys.length;
    }

    function projectKeyAt(uint256 index) external view returns (bytes32) {
        return _projectKeys[index];
    }
}
