package com.charitychain.donation.service;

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
import com.charitychain.common.util.DonorRefDeriver;
import com.charitychain.donation.dto.AdminDonationQuery;
import com.charitychain.donation.dto.AdminDonationVO;
import com.charitychain.donation.dto.DonationCreateReq;
import com.charitychain.donation.dto.DonationVO;
import com.charitychain.donation.entity.DonationRecord;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.project.entity.CharityProject;
import com.charitychain.project.mapper.CharityProjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 捐赠服务（API-40/41/06）。文档 4.2 是本类的完整时序图。
 *
 * <p>红线（BIZ-06~10，全部在写库前校验）：</p>
 * <ul>
 *   <li>项目必须 PUBLISHED 且在时间窗口内（PUBLISHING 也拒绝——链上存证未完成不可募捐）；</li>
 *   <li>单笔 1 分 ≤ amount ≤ 1,000,000 分；</li>
 *   <li>单用户单项目累计（CONFIRMED）≤ 500 万元；</li>
 *   <li>幂等键 (user_id, client_request_id) 唯一，重复提交返回<b>首次结果</b>，不是 409。</li>
 * </ul>
 */
@Service
public class DonationService {

    private static final Logger log = LoggerFactory.getLogger(DonationService.class);

    /** 单笔金额上限（分），BIZ-07。 */
    public static final long MAX_AMOUNT_CENT = 1_000_000L;

    /** 单用户单项目累计上限（分），BIZ-08。 */
    public static final long MAX_USER_PROJECT_CENT = 500_000_000L;

    /** 前端轮询间隔建议（毫秒），随 202 响应返回。 */
    public static final long POLL_AFTER_MS = 1500;

    private final DonationRecordMapper donationMapper;

    private final CharityProjectMapper projectMapper;

    private final ChainTaskService chainTaskService;

    private final BizNoGenerator bizNoGenerator;

    private final DigestService digestService;

    private final Clock clock;

    public DonationService(DonationRecordMapper donationMapper, CharityProjectMapper projectMapper,
                           ChainTaskService chainTaskService, BizNoGenerator bizNoGenerator,
                           DigestService digestService, Clock clock) {
        this.donationMapper = donationMapper;
        this.projectMapper = projectMapper;
        this.chainTaskService = chainTaskService;
        this.bizNoGenerator = bizNoGenerator;
        this.digestService = digestService;
        this.clock = clock;
    }

    // ------------------------------------------------------------------
    // API-40 创建捐赠（202 Accepted）
    // ------------------------------------------------------------------

    @Transactional
    public DonationVO create(long userId, String clientRequestId, DonationCreateReq req) {
        if (clientRequestId == null || clientRequestId.isBlank() || clientRequestId.length() > 64) {
            throw new BizException(ErrorCode.IDEMPOTENCY_KEY_MISSING);
        }
        CharityProject project = requireProject(req.projectNo());
        validateProjectDonatable(project);
        validateUserLimit(userId, project, req.amount());

        // 幂等重放：同 Key 已有记录 → 返回首次结果（不报错，文档 7.5）
        DonationRecord existing = donationMapper.selectByIdempotencyKey(userId, clientRequestId);
        if (existing != null) {
            log.debug("donation idempotent replay user={} key={}", userId, clientRequestId);
            return DonationVO.of(existing, project);
        }

        // 摘要此时算好（文档 4.2 分步第 3 步）；DATETIME 秒精度，时间戳必须截断秒
        LocalDateTime donatedAt = utcNowTruncated(clock);
        long donatedAtEpoch = donatedAt.toEpochSecond(java.time.ZoneOffset.UTC);
        String donorRef = DonorRefDeriver.derive(userId);
        String donationNo = bizNoGenerator.next(BizNoType.DONATION);
        String digest = digestService.digestDonation(donationNo, project.getProjectNo(),
                req.amount(), donatedAtEpoch, donorRef);

        DonationRecord record = new DonationRecord();
        record.setDonationNo(donationNo);
        record.setProjectId(project.getId());
        record.setProjectNo(project.getProjectNo());
        record.setUserId(userId);
        record.setAmount(req.amount());
        record.setDonatedAt(donatedAt);
        record.setStatus("PENDING");
        record.setDonorRef(donorRef);
        record.setClientRequestId(clientRequestId);
        record.setIsAnonymous(Boolean.TRUE.equals(req.isAnonymous()) ? 1 : 0);
        record.setRemark(req.remark());
        record.setDigest(digest);
        try {
            donationMapper.insert(record);
        } catch (DuplicateKeyException ex) {
            // 并发下同 Key 第二次插入：按幂等重放处理
            DonationRecord winner = donationMapper.selectByIdempotencyKey(userId, clientRequestId);
            if (winner != null) {
                return DonationVO.of(winner, project);
            }
            throw ex;
        }

        // 同一事务写入上链任务（MANDATORY 传播兜底：没有事务会直接抛异常）
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectKey", project.getChainProjectKey());
        payload.put("donationKey", "0x" + com.charitychain.common.util.Keccak256.hashHex(record.getDonationNo()));
        payload.put("donor", donorRef);
        payload.put("amount", req.amount());
        payload.put("donatedAtEpoch", donatedAtEpoch);
        payload.put("digest", "0x" + digest);
        chainTaskService.createPending(RecordType.DONATION, record.getId(),
                record.getDonationNo(), payload);

        return DonationVO.created(record, project);
    }

    // ------------------------------------------------------------------
    // API-41 单笔查询（轮询用，必须轻）
    // ------------------------------------------------------------------

    public DonationVO getByNo(long viewerId, boolean viewerIsAdmin, String donationNo) {
        DonationRecord record = donationMapper.selectByNo(donationNo == null ? "" : donationNo.trim());
        if (record == null) {
            throw new BizException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        if (!viewerIsAdmin
                && (record.getUserId() == null || viewerId != record.getUserId())) {
            // 数据归属校验（文档 2.3 第二层）：本人或管理员才能看
            throw new BizException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        return DonationVO.of(record, projectMapper.selectById(record.getProjectId()));
    }

    // ------------------------------------------------------------------
    // API-06 我的捐赠
    // ------------------------------------------------------------------

    public PageResult<DonationVO> myPage(long userId, int page, int size, String projectNo) {
        Page<DonationRecord> result = donationMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<DonationRecord>()
                        .eq(DonationRecord::getUserId, userId)
                        .eq(projectNo != null && !projectNo.isBlank(),
                                DonationRecord::getProjectNo, projectNo)
                        .orderByDesc(DonationRecord::getId));
        List<DonationVO> list = result.getRecords().stream()
                .map(r -> DonationVO.of(r, projectMapper.selectById(r.getProjectId())))
                .toList();
        return PageResult.of(list, page, size, result.getTotal());
    }

    // ------------------------------------------------------------------
    // API-42 管理端全量查询
    // ------------------------------------------------------------------

    /** 管理端捐赠明细：按项目/状态/关键词/时间区间检索（文档 F-DN-07）。 */
    public PageResult<AdminDonationVO> adminPage(AdminDonationQuery query) {
        int page = query.pageOr(1);
        int size = query.sizeOr(20);
        String status = trimToNull(query.status());
        if (status != null && !List.of("PENDING", "CONFIRMED", "FAILED").contains(status)) {
            throw BizException.param("status", "只支持 PENDING / CONFIRMED / FAILED");
        }
        Page<DonationRecordMapper.AdminDonationRow> result = donationMapper.selectAdminPage(
                new Page<>(page, size),
                trimToNull(query.projectNo()),
                status,
                trimToNull(query.keyword()),
                toUtcOrNull(query.from()),
                toUtcOrNull(query.to()));
        List<AdminDonationVO> list = result.getRecords().stream()
                .map(AdminDonationVO::of)
                .toList();
        return PageResult.of(list, page, size, result.getTotal());
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static LocalDateTime toUtcOrNull(java.time.OffsetDateTime time) {
        return time == null ? null : time.atZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private CharityProject requireProject(String projectNo) {
        CharityProject project = projectMapper.selectByNo(projectNo == null ? "" : projectNo.trim());
        if (project == null) {
            throw new BizException(ErrorCode.PROJECT_NOT_FOUND);
        }
        return project;
    }

    private void validateProjectDonatable(CharityProject project) {
        LocalDateTime now = utcNowTruncated(clock);
        // 已结束（状态或时间窗口过期）→ ERR-40002
        if ("CLOSED".equals(project.getStatus())
                || (project.getEndAt() != null && project.getEndAt().isBefore(now))) {
            throw new BizException(ErrorCode.PROJECT_CLOSED);
        }
        // 未发布 / 正在上链 / 时间未开始 → ERR-40003（BIZ-06：只有 PUBLISHED 可捐）
        if (!"PUBLISHED".equals(project.getStatus())) {
            throw new BizException(ErrorCode.PROJECT_NOT_OPEN);
        }
        if (project.getStartAt() != null && project.getStartAt().isAfter(now)) {
            throw new BizException(ErrorCode.PROJECT_NOT_OPEN);
        }
    }

    private void validateUserLimit(long userId, CharityProject project, Long amount) {
        if (amount == null || amount <= 0 || amount > MAX_AMOUNT_CENT) {
            throw new BizException(ErrorCode.DONATION_AMOUNT_INVALID,
                    "捐赠金额必须在 1 ~ " + MAX_AMOUNT_CENT + " 分之间");
        }
        long confirmed = donationMapper.sumConfirmedByUserAndProject(userId, project.getId());
        if (confirmed + amount > MAX_USER_PROJECT_CENT) {
            throw new BizException(ErrorCode.DONATION_USER_LIMIT,
                    "单用户单项目累计捐赠上限 " + MAX_USER_PROJECT_CENT + " 分");
        }
    }

    static LocalDateTime utcNowTruncated(Clock clock) {
        // DATETIME 无小数秒，摘要时间戳必须与库内一致：截断到秒
        return LocalDateTime.ofInstant(clock.instant(), java.time.ZoneOffset.UTC)
                .truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
    }
}
