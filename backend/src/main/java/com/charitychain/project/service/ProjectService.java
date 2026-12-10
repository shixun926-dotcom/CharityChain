package com.charitychain.project.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.chain.service.ChainTaskService;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.api.PageResult;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.exception.BizException;
import com.charitychain.common.exception.FieldErrorItem;
import com.charitychain.common.util.BizNoGenerator;
import com.charitychain.common.util.BizNoType;
import com.charitychain.common.util.DigestService;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.project.dto.FundFlowVO;
import com.charitychain.project.dto.ProjectQuery;
import com.charitychain.project.dto.ProjectUpsertReq;
import com.charitychain.project.dto.ProjectVO;
import com.charitychain.project.dto.ProgressCreateReq;
import com.charitychain.project.entity.CharityProject;
import com.charitychain.project.entity.ProjectProgress;
import com.charitychain.project.mapper.CharityProjectMapper;
import com.charitychain.project.mapper.ProjectProgressMapper;
import com.charitychain.user.entity.SysUser;
import com.charitychain.user.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 项目服务：公开查询、组织管理、管理员审核（API-20~32）。
 *
 * <p>状态机（文档 3.2 / 附录 A）：</p>
 * <pre>
 * DRAFT →(提交) PENDING_REVIEW →(通过) PUBLISHING →(链上确认) PUBLISHED
 *                             ↘(驳回) REJECTED →(再提交) PENDING_REVIEW
 * </pre>
 *
 * <p>两层权限都落在这里：Controller 传 {@code currentUserId}，本服务对每条写操作
 * 校验 {@code project.orgUserId == currentUserId}（文档 2.3 第二层）。</p>
 */
@Service
public class ProjectService {

    /** 可编辑的项目状态。 */
    private static final List<String> EDITABLE = List.of("DRAFT", "REJECTED");

    /** BIZ-04：同一组织同时最多存在 5 个待审核项目。 */
    private static final int MAX_PENDING_REVIEW = 5;

    private final CharityProjectMapper projectMapper;

    private final ProjectProgressMapper progressMapper;

    private final DonationRecordMapper donationMapper;

    private final SysUserMapper userMapper;

    private final BizNoGenerator bizNoGenerator;

    private final DigestService digestService;

    private final ChainTaskService chainTaskService;

    private final Clock clock;

    public ProjectService(CharityProjectMapper projectMapper, ProjectProgressMapper progressMapper,
                          DonationRecordMapper donationMapper, SysUserMapper userMapper,
                          BizNoGenerator bizNoGenerator, DigestService digestService,
                          ChainTaskService chainTaskService, Clock clock) {
        this.projectMapper = projectMapper;
        this.progressMapper = progressMapper;
        this.donationMapper = donationMapper;
        this.userMapper = userMapper;
        this.bizNoGenerator = bizNoGenerator;
        this.digestService = digestService;
        this.chainTaskService = chainTaskService;
        this.clock = clock;
    }

    static LocalDateTime utcNow(Clock clock) {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    // ------------------------------------------------------------------
    // 公开查询（API-20/21/22/23/24）
    // ------------------------------------------------------------------

    /** 公开列表：只暴露 PUBLISHED，按发布时间倒序。 */
    public PageResult<ProjectVO> pagePublic(ProjectQuery query) {
        Page<CharityProject> page = new Page<>(query.pageOr(1), query.sizeOr(10));
        LambdaQueryWrapper<CharityProject> wrapper = new LambdaQueryWrapper<CharityProject>()
                .eq(CharityProject::getStatus, "PUBLISHED")
                .like(query.keyword() != null && !query.keyword().isBlank(),
                        CharityProject::getTitle, query.keyword())
                .eq(query.categoryCode() != null && !query.categoryCode().isBlank(),
                        CharityProject::getCategoryCode, query.categoryCode())
                .orderByDesc(CharityProject::getPublishedAt);
        Page<CharityProject> result = projectMapper.selectPage(page, wrapper);
        List<ProjectVO> list = result.getRecords().stream()
                .map(p -> ProjectVO.of(p, orgNameOf(p.getOrgUserId()),
                        donationMapper.countConfirmedByProject(p.getId())))
                .toList();
        return PageResult.of(list, query.pageOr(1), query.sizeOr(10), result.getTotal());
    }

    /** 详情：未发布项目仅创建者与管理员可见（对外表现为「不存在」，不泄露内部信息）。 */
    public ProjectVO detail(String projectNo, Long viewerId, boolean viewerIsAdmin) {
        CharityProject project = requireProject(projectNo);
        boolean published = "PUBLISHED".equals(project.getStatus());
        if (!published && !viewerIsAdmin
                && (viewerId == null || !viewerId.equals(project.getOrgUserId()))) {
            throw new BizException(ErrorCode.PROJECT_NOT_FOUND);
        }
        List<ProjectVO.ProgressVO> progress = progressMapper.selectByProject(project.getId())
                .stream().map(p -> ProjectVO.ProgressVO.of(p, usernameOf(p.getPublishedBy())))
                .toList();
        return ProjectVO.of(project, orgNameOf(project.getOrgUserId()),
                donationMapper.countConfirmedByProject(project.getId()), progress);
    }

    /** 资金流水分页（API-23）。{@code direction} 为 IN/OUT 时按流向筛选，null 为全部。 */
    public PageResult<FundFlowVO> pageRecords(String projectNo, int page, int size, String direction) {
        CharityProject project = requireProject(projectNo);
        String normalized = normalizeDirection(direction);
        Page<FundFlowVO> result = projectMapper.selectFundFlow(
                new Page<>(page, size), project.getId(), normalized);
        return PageResult.of(result.getRecords(), page, size, result.getTotal());
    }

    /** 只接受 IN/OUT（大小写不敏感）；空值表示不过滤，其余取值按参数错误处理，避免前端静默拿到全量。 */
    private static String normalizeDirection(String direction) {
        if (direction == null || direction.isBlank()) {
            return null;
        }
        String upper = direction.trim().toUpperCase(java.util.Locale.ROOT);
        if (!"IN".equals(upper) && !"OUT".equals(upper)) {
            throw BizException.param("direction", "只支持 IN 或 OUT");
        }
        return upper;
    }

    /** 执行进度（API-24）。 */
    public List<ProjectVO.ProgressVO> progress(String projectNo) {
        CharityProject project = requireProject(projectNo);
        return progressMapper.selectByProject(project.getId()).stream()
                .map(p -> ProjectVO.ProgressVO.of(p, usernameOf(p.getPublishedBy())))
                .toList();
    }

    // ------------------------------------------------------------------
    // 组织端（API-25~30）
    // ------------------------------------------------------------------

    @Transactional
    public ProjectVO orgCreate(long orgUserId, ProjectUpsertReq req) {
        validateTimeWindow(req);
        CharityProject project = new CharityProject();
        project.setProjectNo(bizNoGenerator.next(BizNoType.PROJECT));
        applyUpsert(project, req);
        project.setOrgUserId(orgUserId);
        project.setStatus("DRAFT");
        project.setRaisedAmount(0L);
        project.setSpentAmount(0L);
        projectMapper.insert(project);
        return ProjectVO.of(project, orgNameOf(orgUserId), 0);
    }

    @Transactional
    public ProjectVO orgUpdate(long orgUserId, String projectNo, ProjectUpsertReq req) {
        CharityProject project = requireProject(projectNo);
        requireOwnership(project, orgUserId);
        if (!EDITABLE.contains(project.getStatus())) {
            throw new BizException(ErrorCode.PROJECT_STATUS_CONFLICT,
                    "当前状态 " + project.getStatus() + " 不允许编辑（仅草稿/被驳回可改）");
        }
        validateTimeWindow(req);
        applyUpsert(project, req);
        projectMapper.updateById(project);
        return ProjectVO.of(project, orgNameOf(orgUserId),
                donationMapper.countConfirmedByProject(project.getId()));
    }

    @Transactional
    public void orgSubmit(long orgUserId, String projectNo) {
        CharityProject project = requireProject(projectNo);
        requireOwnership(project, orgUserId);
        if (!EDITABLE.contains(project.getStatus())) {
            throw new BizException(ErrorCode.PROJECT_STATUS_CONFLICT,
                    "当前状态 " + project.getStatus() + " 不允许提交审核");
        }
        requirePendingReviewQuota(orgUserId);
        // DRAFT/REJECTED → PENDING_REVIEW（条件更新，防并发双提交）
        int rows = projectMapper.update(null, new LambdaUpdateWrapper<CharityProject>()
                .eq(CharityProject::getId, project.getId())
                .in(CharityProject::getStatus, EDITABLE)
                .set(CharityProject::getStatus, "PENDING_REVIEW")
                .set(CharityProject::getSubmittedAt, utcNow(clock)));
        if (rows == 0) {
            throw new BizException(ErrorCode.PROJECT_STATUS_CONFLICT);
        }
    }

    /**
     * BIZ-04：同组织待审核项目不超过 5 个。
     *
     * <p>先锁组织账号行再计数，而不是直接 COUNT：两个并发提交会同时读到 4 而双双放行，
     * 上限就形同虚设。锁定后第二个请求阻塞到前一个事务提交，读到的就是 5。</p>
     *
     * <p>锁的代价是同一组织的提交串行化——这个粒度可以接受：提交是低频人工操作，
     * 且串行的只是「同一组织」，不影响其他组织与捐赠等高频路径。</p>
     */
    private void requirePendingReviewQuota(long orgUserId) {
        userMapper.lockById(orgUserId);
        long pending = projectMapper.countByOrgAndStatus(orgUserId, "PENDING_REVIEW");
        if (pending >= MAX_PENDING_REVIEW) {
            throw new BizException(ErrorCode.PROJECT_PENDING_LIMIT,
                    "最多同时提交 " + MAX_PENDING_REVIEW + " 个待审核项目，请等已有项目审核完成后再提交");
        }
    }

    @Transactional
    public void orgDelete(long orgUserId, String projectNo) {
        CharityProject project = requireProject(projectNo);
        requireOwnership(project, orgUserId);
        if (!"DRAFT".equals(project.getStatus())) {
            throw new BizException(ErrorCode.PROJECT_DELETE_NOT_DRAFT);
        }
        projectMapper.deleteById(project.getId());
    }

    /** 组织自己的项目（全状态，API-25；status 为空表示全部）。 */
    public PageResult<ProjectVO> orgPage(long orgUserId, ProjectQuery query) {
        Page<CharityProject> page = new Page<>(query.pageOr(1), query.sizeOr(10));
        LambdaQueryWrapper<CharityProject> wrapper = new LambdaQueryWrapper<CharityProject>()
                .eq(CharityProject::getOrgUserId, orgUserId)
                .eq(query.status() != null && !query.status().isBlank(),
                        CharityProject::getStatus, query.status())
                .like(query.keyword() != null && !query.keyword().isBlank(),
                        CharityProject::getTitle, query.keyword())
                .orderByDesc(CharityProject::getId);
        Page<CharityProject> result = projectMapper.selectPage(page, wrapper);
        List<ProjectVO> list = result.getRecords().stream()
                .map(p -> ProjectVO.of(p, orgNameOf(orgUserId),
                        donationMapper.countConfirmedByProject(p.getId())))
                .toList();
        return PageResult.of(list, query.pageOr(1), query.sizeOr(10), result.getTotal());
    }

    @Transactional
    public void orgPublishProgress(long orgUserId, String projectNo, ProgressCreateReq req) {
        CharityProject project = requireProject(projectNo);
        requireOwnership(project, orgUserId);
        if (!"PUBLISHED".equals(project.getStatus()) && !"CLOSED".equals(project.getStatus())) {
            throw new BizException(ErrorCode.PROJECT_STATUS_CONFLICT, "项目未发布，不能发布进度");
        }
        ProjectProgress progress = new ProjectProgress();
        progress.setProjectId(project.getId());
        progress.setTitle(req.title());
        progress.setContent(req.content());
        progress.setProgressPercent(req.progressPercent() == null ? 0 : req.progressPercent());
        progress.setPublishedBy(orgUserId);
        progress.setPublishedAt(utcNow(clock));
        progressMapper.insert(progress);
    }

    // ------------------------------------------------------------------
    // 管理端（API-31/32）
    // ------------------------------------------------------------------

    /** 管理端列表：默认按提交时间倒序，可按状态过滤。 */
    public PageResult<ProjectVO> adminPage(ProjectQuery query) {
        Page<CharityProject> page = new Page<>(query.pageOr(1), query.sizeOr(10));
        LambdaQueryWrapper<CharityProject> wrapper = new LambdaQueryWrapper<CharityProject>()
                .eq(query.status() != null && !query.status().isBlank(),
                        CharityProject::getStatus, query.status())
                .like(query.keyword() != null && !query.keyword().isBlank(),
                        CharityProject::getTitle, query.keyword())
                .orderByDesc(CharityProject::getId);
        Page<CharityProject> result = projectMapper.selectPage(page, wrapper);
        List<ProjectVO> list = result.getRecords().stream()
                .map(p -> ProjectVO.of(p, orgNameOf(p.getOrgUserId()),
                        donationMapper.countConfirmedByProject(p.getId())))
                .toList();
        return PageResult.of(list, query.pageOr(1), query.sizeOr(10), result.getTotal());
    }

    /**
     * 审核项目（API-32）。通过 → PUBLISHING + 创建 createProject 上链任务；
     * 驳回 → REJECTED（remark 必填）。
     */
    @Transactional
    public Map<String, Object> adminReview(long adminId, String projectNo,
                                           boolean approved, String remark) {
        CharityProject project = requireProject(projectNo);
        if (!"PENDING_REVIEW".equals(project.getStatus())) {
            throw new BizException(ErrorCode.PROJECT_STATUS_CONFLICT,
                    "当前状态 " + project.getStatus() + " 不允许审核");
        }
        if (!approved && (remark == null || remark.isBlank())) {
            throw new BizException(ErrorCode.PROJECT_REJECT_REMARK_REQUIRED);
        }
        LocalDateTime now = utcNow(clock);
        SysUser admin = userMapper.selectById(adminId);
        int rows = projectMapper.update(null, new LambdaUpdateWrapper<CharityProject>()
                .eq(CharityProject::getId, project.getId())
                .eq(CharityProject::getStatus, "PENDING_REVIEW")
                .set(CharityProject::getStatus, approved ? "PUBLISHING" : "REJECTED")
                .set(CharityProject::getReviewRemark, remark)
                .set(CharityProject::getReviewedBy, adminId)
                .set(CharityProject::getReviewedAt, now));
        if (rows == 0) {
            throw new BizException(ErrorCode.PROJECT_STATUS_CONFLICT);
        }

        Map<String, Object> data = new HashMap<>();
        data.put("projectNo", project.getProjectNo());
        if (!approved) {
            data.put("status", "REJECTED");
            data.put("hint", "项目已驳回，可在完善材料后重新提交");
            return data;
        }

        // 通过：建 createProject 上链任务；链上确认后才转 PUBLISHED（文档 3.2）
        long targetCent = project.getTargetAmount();
        long startEpoch = project.getStartAt().toEpochSecond(ZoneOffset.UTC);
        String digest = digestService.digestProject(project.getProjectNo(), targetCent, startEpoch);
        Map<String, Object> payload = new HashMap<>();
        payload.put("targetAmount", targetCent);
        payload.put("startAtEpoch", startEpoch);
        payload.put("endAtEpoch", project.getEndAt().toEpochSecond(ZoneOffset.UTC));
        payload.put("digest", "0x" + digest);
        payload.put("operator", admin == null ? "system" : admin.getUsername());
        var task = chainTaskService.createPending(RecordType.PROJECT, project.getId(),
                project.getProjectNo(), payload);
        data.put("status", "PUBLISHING");
        data.put("chainTaskNo", task.getTaskNo());
        data.put("hint", "项目已通过审核，正在完成链上存证，完成后自动发布");
        return data;
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private void applyUpsert(CharityProject project, ProjectUpsertReq req) {
        project.setTitle(req.title().trim());
        project.setSummary(req.summary().trim());
        project.setContent(req.content());
        project.setCategoryCode(req.categoryOrOther());
        project.setTargetAmount(req.targetAmount());
        project.setCoverUrl(req.coverUrl());
        project.setStartAt(toUtc(req.startAt()));
        project.setEndAt(toUtc(req.endAt()));
    }

    /**
     * BIZ-02：{@code end_at > start_at}，且 {@code end_at > 当前时间}。
     *
     * <p>两条都用 {@link ErrorCode#PROJECT_TIME_INVALID}（ERR-30005），并带字段明细，
     * 前端可以把错误定位到「结束时间」输入框，而不是弹一个笼统的提示。</p>
     *
     * <p>后端必须自己校验「晚于当前时间」：前端表单也校验了，但接口是公开契约，
     * 直接调接口就能绕过——一条已过期的募捐项目会立刻被判定为「已结束」，
     * 却占着待审队列、还能被审核通过后上链，产生一笔永远无法募捐的存证。</p>
     */
    private void validateTimeWindow(ProjectUpsertReq req) {
        LocalDateTime start = toUtc(req.startAt());
        LocalDateTime end = toUtc(req.endAt());
        if (!end.isAfter(start)) {
            throw timeInvalid("endAt", "结束时间必须晚于开始时间");
        }
        if (!end.isAfter(utcNow(clock))) {
            throw timeInvalid("endAt", "结束时间必须晚于当前时间");
        }
    }

    private static BizException timeInvalid(String field, String message) {
        return new BizException(ErrorCode.PROJECT_TIME_INVALID, message,
                List.of(new FieldErrorItem(field, message)));
    }

    static LocalDateTime toUtc(java.time.OffsetDateTime time) {
        return time.atZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private CharityProject requireProject(String projectNo) {
        CharityProject project = projectMapper.selectByNo(projectNo == null ? "" : projectNo.trim());
        if (project == null) {
            throw new BizException(ErrorCode.PROJECT_NOT_FOUND);
        }
        return project;
    }

    private void requireOwnership(CharityProject project, long orgUserId) {
        if (!Long.valueOf(orgUserId).equals(project.getOrgUserId())) {
            throw new BizException(ErrorCode.PROJECT_FORBIDDEN);
        }
    }

    private String orgNameOf(Long orgUserId) {
        if (orgUserId == null) {
            return null;
        }
        SysUser user = userMapper.selectById(orgUserId);
        return user == null ? null : (user.getOrgName() != null ? user.getOrgName() : user.getNickname());
    }

    private String usernameOf(Long userId) {
        if (userId == null) {
            return null;
        }
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : user.getNickname();
    }
}
