package com.charitychain.expense.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.chain.service.ChainTaskService;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.api.PageResult;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.exception.BizException;
import com.charitychain.common.util.BizNoGenerator;
import com.charitychain.common.util.BizNoType;
import com.charitychain.common.util.DigestService;
import com.charitychain.expense.dto.ExpenseCreateReq;
import com.charitychain.expense.dto.ExpenseVO;
import com.charitychain.expense.entity.ExpenseRecord;
import com.charitychain.expense.mapper.ExpenseRecordMapper;
import com.charitychain.file.entity.FileAttachment;
import com.charitychain.file.service.FileStorageService;
import com.charitychain.project.entity.CharityProject;
import com.charitychain.project.mapper.CharityProjectMapper;
import com.charitychain.user.entity.SysUser;
import com.charitychain.user.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 支出与冲销服务（API-50~55）。文档 4.3/4.4 是本类的业务依据。
 *
 * <p><b>双重余额校验</b>（文档 4.3 关键设计）：</p>
 * <ul>
 *   <li>提交申请时：{@code 可用余额 − 在途支出 ≥ amount}，给用户即时反馈；</li>
 *   <li>审核通过时：重新计算，防止期间余额被其他支出占用；</li>
 *   <li>（第三道防线在合约层，阶段三接入——绕过链下校验的路径最终会被 revert）。</li>
 * </ul>
 *
 * <p>冲销三条硬约束（BIZ-21~23）：只有 CONFIRMED 可冲销、一笔只冲销一次、冲销不可再冲销。</p>
 */
@Service
public class ExpenseService {

    private static final Logger log = LoggerFactory.getLogger(ExpenseService.class);

    /** 可提交支出申请的项目状态（文档 4.3：募捐中、已结束）。 */
    private static final List<String> SUBMITTABLE_PROJECT_STATUS = List.of("PUBLISHED", "CLOSED");

    private final ExpenseRecordMapper expenseMapper;

    private final CharityProjectMapper projectMapper;

    private final ChainTaskService chainTaskService;

    private final BizNoGenerator bizNoGenerator;

    private final DigestService digestService;

    private final FileStorageService fileStorageService;

    private final SysUserMapper userMapper;

    private final Clock clock;

    public ExpenseService(ExpenseRecordMapper expenseMapper, CharityProjectMapper projectMapper,
                          ChainTaskService chainTaskService, BizNoGenerator bizNoGenerator,
                          DigestService digestService, FileStorageService fileStorageService,
                          SysUserMapper userMapper, Clock clock) {
        this.expenseMapper = expenseMapper;
        this.projectMapper = projectMapper;
        this.chainTaskService = chainTaskService;
        this.bizNoGenerator = bizNoGenerator;
        this.digestService = digestService;
        this.fileStorageService = fileStorageService;
        this.userMapper = userMapper;
        this.clock = clock;
    }

    // ------------------------------------------------------------------
    // API-50 提交支出申请
    // ------------------------------------------------------------------

    @Transactional
    public ExpenseVO create(long orgUserId, ExpenseCreateReq req) {
        CharityProject project = requireProject(req.projectNo());
        if (!Long.valueOf(orgUserId).equals(project.getOrgUserId())) {
            throw new BizException(ErrorCode.EXPENSE_FORBIDDEN);
        }
        if (!SUBMITTABLE_PROJECT_STATUS.contains(project.getStatus())) {
            throw new BizException(ErrorCode.PROJECT_STATUS_CONFLICT,
                    "当前状态 " + project.getStatus() + " 不允许提交支出");
        }
        // 链下余额校验第一道：可用 − 在途 ≥ 本次申请
        long available = project.getAvailableAmount() == null ? 0 : project.getAvailableAmount();
        long inFlight = expenseMapper.sumInFlight(project.getId());
        if (req.amount() > available - inFlight) {
            throw new BizException(ErrorCode.BALANCE_NOT_ENOUGH,
                    String.format("可用余额不足：可用 %d 分，在途 %d 分，本次申请 %d 分",
                            available, inFlight, req.amount()));
        }

        LocalDateTime occurredAt = ProjectUtc.toUtc(req.occurredAt());
        long occurredEpoch = occurredAt.toEpochSecond(java.time.ZoneOffset.UTC);

        // 凭证：优先用上传后的文件，摘要以服务端读到的文件内容为准（防客户端伪造）
        FileAttachment proofFile = null;
        String proofSha = req.proofSha256();
        if (req.proofFileId() != null) {
            proofFile = fileStorageService.requireUnbound(req.proofFileId(), orgUserId, "EXPENSE_PROOF");
            proofSha = proofFile.getSha256();
        }

        ExpenseRecord record = new ExpenseRecord();
        record.setExpenseNo(bizNoGenerator.next(BizNoType.EXPENSE));
        record.setProjectId(project.getId());
        record.setProjectNo(project.getProjectNo());
        record.setOrgUserId(orgUserId);
        record.setRecordType("EXPENSE");
        record.setAmount(req.amount());
        record.setCategoryCode(req.categoryCode());
        record.setPurpose(req.purpose());
        record.setOccurredAt(occurredAt);
        // proof_sha256 列 NOT NULL：无文件时存全零占位（与 gen-seed 种子口径一致）
        record.setProofSha256(proofSha == null || proofSha.isBlank()
                ? DigestService.ZERO_SHA256 : proofSha.toLowerCase(java.util.Locale.ROOT));
        record.setStatus("PENDING_REVIEW");
        record.setDigest(digestService.digestExpense(record.getExpenseNo(),
                project.getProjectNo(), req.amount(), occurredEpoch,
                req.categoryCode(), proofSha));
        expenseMapper.insert(record);

        if (proofFile != null) {
            // 绑定放在插入之后：文件需要一个真实的 bizId；同事务内失败会一起回滚
            fileStorageService.bind(orgUserId, "ORG", proofFile.getId(),
                    "EXPENSE_PROOF", record.getId());
        }
        return ExpenseVO.of(record, project, orgNameOf(orgUserId), proofFile);
    }

    // ------------------------------------------------------------------
    // API-51/52/53 列表与详情
    // ------------------------------------------------------------------

    public PageResult<ExpenseVO> orgPage(long orgUserId, int page, int size, String projectNo) {
        Page<ExpenseRecord> result = expenseMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<ExpenseRecord>()
                        .eq(ExpenseRecord::getOrgUserId, orgUserId)
                        .eq(projectNo != null && !projectNo.isBlank(),
                                ExpenseRecord::getProjectNo, projectNo)
                        .orderByDesc(ExpenseRecord::getId));
        return toPage(result, page, size);
    }

    public ExpenseVO orgDetail(long orgUserId, String expenseNo) {
        ExpenseRecord record = requireExpense(expenseNo);
        if (!Long.valueOf(orgUserId).equals(record.getOrgUserId())) {
            throw new BizException(ErrorCode.EXPENSE_FORBIDDEN);
        }
        return toVOs(List.of(record)).get(0);
    }

    public PageResult<ExpenseVO> adminPage(int page, int size, String status) {
        Page<ExpenseRecord> result = expenseMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<ExpenseRecord>()
                        .eq(status != null && !status.isBlank(), ExpenseRecord::getStatus, status)
                        .orderByAsc(ExpenseRecord::getId));
        return toPage(result, page, size);
    }

    // ------------------------------------------------------------------
    // API-54 审核支出（通过 → APPROVED + 上链任务；驳回 → REJECTED）
    // ------------------------------------------------------------------

    @Transactional
    public Map<String, Object> review(long adminId, String expenseNo, boolean approved, String remark) {
        ExpenseRecord record = requireExpense(expenseNo);
        if (!"PENDING_REVIEW".equals(record.getStatus())) {
            throw new BizException(ErrorCode.PROJECT_STATUS_CONFLICT,
                    "当前状态 " + record.getStatus() + " 不允许审核");
        }
        if (!approved && (remark == null || remark.isBlank())) {
            throw BizException.param("remark", "驳回时必须填写审核意见");
        }
        CharityProject project = projectMapper.selectById(record.getProjectId());
        Map<String, Object> data = new HashMap<>();
        data.put("expenseNo", record.getExpenseNo());

        if (!approved) {
            expenseMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ExpenseRecord>()
                    .eq(ExpenseRecord::getId, record.getId())
                    .eq(ExpenseRecord::getStatus, "PENDING_REVIEW")
                    .set(ExpenseRecord::getStatus, "REJECTED")
                    .set(ExpenseRecord::getReviewRemark, remark)
                    .set(ExpenseRecord::getReviewedBy, adminId)
                    .set(ExpenseRecord::getReviewedAt, ProjectUtc.now(clock)));
            data.put("status", "REJECTED");
            return data;
        }

        // 链下余额校验第二道：重新计算（文档 4.3）
        long available = project.getAvailableAmount() == null ? 0 : project.getAvailableAmount();
        long inFlight = expenseMapper.sumInFlight(project.getId());
        if (record.getAmount() > available - inFlight) {
            throw new BizException(ErrorCode.BALANCE_NOT_ENOUGH,
                    String.format("可用余额不足：可用 %d 分，在途 %d 分，本次申请 %d 分",
                            available, inFlight, record.getAmount()));
        }
        if (project.getChainProjectKey() == null) {
            // 项目未上链不能记账：合约 createProject 必须先于 recordExpense（文档 4.5.7）
            throw new BizException(ErrorCode.PROJECT_STATUS_CONFLICT,
                    "项目尚未完成链上存证，无法审核支出");
        }

        int rows = expenseMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ExpenseRecord>()
                .eq(ExpenseRecord::getId, record.getId())
                .eq(ExpenseRecord::getStatus, "PENDING_REVIEW")
                .set(ExpenseRecord::getStatus, "APPROVED")
                .set(ExpenseRecord::getReviewRemark, remark)
                .set(ExpenseRecord::getReviewedBy, adminId)
                .set(ExpenseRecord::getReviewedAt, ProjectUtc.now(clock)));
        if (rows == 0) {
            throw new BizException(ErrorCode.PROJECT_STATUS_CONFLICT);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectKey", project.getChainProjectKey());
        payload.put("expenseKey", "0x" + com.charitychain.common.util.Keccak256.hashHex(record.getExpenseNo()));
        payload.put("amount", record.getAmount());
        payload.put("occurredAtEpoch", record.getOccurredAt().toEpochSecond(java.time.ZoneOffset.UTC));
        payload.put("category", record.getCategoryCode());
        payload.put("digest", "0x" + record.getDigest());
        var task = chainTaskService.createPending(RecordType.EXPENSE, record.getId(),
                record.getExpenseNo(), payload);
        data.put("status", "APPROVED");
        data.put("chainTaskNo", task.getTaskNo());
        data.put("hint", "支出已通过审核，等待链上记账确认");
        return data;
    }

    // ------------------------------------------------------------------
    // API-55 发起冲销（文档 4.4）
    // ------------------------------------------------------------------

    @Transactional
    public Map<String, Object> reverse(long adminId, String expenseNo, String reason) {
        if (reason == null || reason.isBlank()) {
            throw BizException.param("reason", "冲销必须填写原因");
        }
        ExpenseRecord original = requireExpense(expenseNo);
        if ("REVERSAL".equals(original.getRecordType())) {
            // BIZ-23：冲销记录不可再被冲销
            throw new BizException(ErrorCode.REVERSAL_NOT_ALLOWED);
        }
        if (!"CONFIRMED".equals(original.getStatus())) {
            // BIZ-21：只有 CONFIRMED 可冲销
            throw new BizException(ErrorCode.REVERSAL_NOT_ALLOWED,
                    "仅已确认（CONFIRMED）的支出可冲销，当前状态 " + original.getStatus());
        }
        CharityProject project = projectMapper.selectById(original.getProjectId());

        ExpenseRecord reversal = new ExpenseRecord();
        reversal.setExpenseNo(bizNoGenerator.next(BizNoType.REVERSAL));
        reversal.setProjectId(original.getProjectId());
        reversal.setProjectNo(original.getProjectNo());
        reversal.setOrgUserId(original.getOrgUserId());
        reversal.setRecordType("REVERSAL");
        reversal.setReversalOfId(original.getId());
        reversal.setAmount(original.getAmount());
        reversal.setCategoryCode(original.getCategoryCode());
        reversal.setPurpose("冲销 " + original.getExpenseNo() + ": " + reason.trim());
        LocalDateTime now = ProjectUtc.nowTruncated(clock);
        reversal.setOccurredAt(now);
        reversal.setProofSha256(DigestService.ZERO_SHA256); // 冲销不带证明材料，按全零占位（列 NOT NULL）
        reversal.setStatus("APPROVED");
        reversal.setReviewedBy(adminId);
        reversal.setReviewedAt(now);
        reversal.setDigest(digestService.digestReversal(reversal.getExpenseNo(),
                original.getProjectNo(), original.getAmount(),
                now.toEpochSecond(java.time.ZoneOffset.UTC), original.getExpenseNo()));
        try {
            expenseMapper.insert(reversal);
        } catch (DuplicateKeyException ex) {
            // BIZ-22：uk_expense_reversal 唯一索引兜底——并发双击冲销
            throw new BizException(ErrorCode.EXPENSE_ALREADY_REVERSED);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectKey", project.getChainProjectKey());
        payload.put("reversalKey", "0x" + com.charitychain.common.util.Keccak256.hashHex(reversal.getExpenseNo()));
        payload.put("originalKey", "0x" + com.charitychain.common.util.Keccak256.hashHex(original.getExpenseNo()));
        payload.put("amount", original.getAmount());
        payload.put("occurredAtEpoch", now.toEpochSecond(java.time.ZoneOffset.UTC));
        payload.put("digest", "0x" + reversal.getDigest());
        var task = chainTaskService.createPending(RecordType.REVERSAL, reversal.getId(),
                reversal.getExpenseNo(), payload);

        log.info("reversal {} created for {} by admin {}", reversal.getExpenseNo(),
                original.getExpenseNo(), adminId);
        Map<String, Object> data = new HashMap<>();
        data.put("reversalNo", reversal.getExpenseNo());
        data.put("status", "APPROVED");
        data.put("chainTaskNo", task.getTaskNo());
        data.put("hint", "冲销记录已创建，链上确认后原支出将被置为已冲销");
        return data;
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private PageResult<ExpenseVO> toPage(Page<ExpenseRecord> result, int page, int size) {
        return PageResult.of(toVOs(result.getRecords()), page, size, result.getTotal());
    }

    /**
     * 批量装配支出视图：项目、组织名、凭证各查一次，不用逐行查库。
     *
     * <p>审核页一屏 20 条，逐行查三张表就是 60 次往返；这里固定 3 次。</p>
     */
    private List<ExpenseVO> toVOs(List<ExpenseRecord> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> projectIds = new HashSet<>();
        Set<Long> expenseIds = new HashSet<>();
        for (ExpenseRecord r : records) {
            if (r.getProjectId() != null) {
                projectIds.add(r.getProjectId());
            }
            expenseIds.add(r.getId());
        }
        Map<Long, CharityProject> projects = new HashMap<>();
        for (CharityProject p : projectMapper.selectBatchIds(projectIds)) {
            projects.put(p.getId(), p);
        }
        Set<Long> orgIds = new HashSet<>();
        for (CharityProject p : projects.values()) {
            if (p.getOrgUserId() != null) {
                orgIds.add(p.getOrgUserId());
            }
        }
        Map<Long, String> orgNames = new HashMap<>();
        if (!orgIds.isEmpty()) {
            for (SysUser u : userMapper.selectBatchIds(orgIds)) {
                orgNames.put(u.getId(), u.getOrgName() != null ? u.getOrgName() : u.getNickname());
            }
        }
        Map<Long, FileAttachment> proofs = fileStorageService.findBound("EXPENSE_PROOF", expenseIds);
        return records.stream()
                .map(r -> ExpenseVO.of(r, projects.get(r.getProjectId()),
                        r.getOrgUserId() == null ? null : orgNames.get(r.getOrgUserId()),
                        proofs.get(r.getId())))
                .toList();
    }

    private String orgNameOf(Long orgUserId) {
        if (orgUserId == null) {
            return null;
        }
        SysUser user = userMapper.selectById(orgUserId);
        return user == null ? null : (user.getOrgName() != null ? user.getOrgName() : user.getNickname());
    }

    private CharityProject requireProject(String projectNo) {
        CharityProject project = projectMapper.selectByNo(projectNo == null ? "" : projectNo.trim());
        if (project == null) {
            throw new BizException(ErrorCode.PROJECT_NOT_FOUND);
        }
        return project;
    }

    private ExpenseRecord requireExpense(String expenseNo) {
        ExpenseRecord record = expenseMapper.selectByNo(expenseNo == null ? "" : expenseNo.trim());
        if (record == null) {
            throw new BizException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        return record;
    }

    /** UTC 时间工具集中放在一个静态类，避免每个服务重复 import。 */
    static final class ProjectUtc {

        private ProjectUtc() {
        }

        static LocalDateTime now(Clock clock) {
            return LocalDateTime.ofInstant(clock.instant(), java.time.ZoneOffset.UTC);
        }

        static LocalDateTime nowTruncated(Clock clock) {
            return now(clock).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        }

        static LocalDateTime toUtc(java.time.OffsetDateTime time) {
            return time.atZoneSameInstant(java.time.ZoneOffset.UTC).toLocalDateTime();
        }
    }
}
