package com.charitychain.project.service;

import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.service.ChainTaskService;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.exception.BizException;
import com.charitychain.common.util.BizNoGenerator;
import com.charitychain.common.util.DigestService;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.project.dto.ProjectUpsertReq;
import com.charitychain.project.entity.CharityProject;
import com.charitychain.project.mapper.CharityProjectMapper;
import com.charitychain.project.mapper.ProjectProgressMapper;
import com.charitychain.user.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 项目状态机与权限测试（Mockito 单元测试，不连数据库）。
 */
class ProjectServiceTest {

    private CharityProjectMapper projectMapper;

    private ProjectProgressMapper progressMapper;

    private DonationRecordMapper donationMapper;

    private SysUserMapper userMapper;

    private ChainTaskService chainTaskService;

    private ProjectService service;

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-02T04:00:00Z"), ZoneId.of("UTC"));

    private static final long ORG_ID = 3L;
    private static final long ADMIN_ID = 2L;

    @BeforeEach
    void setUp() {
        projectMapper = mock(CharityProjectMapper.class);
        progressMapper = mock(ProjectProgressMapper.class);
        donationMapper = mock(DonationRecordMapper.class);
        userMapper = mock(SysUserMapper.class);
        chainTaskService = mock(ChainTaskService.class);
        service = new ProjectService(projectMapper, progressMapper, donationMapper, userMapper,
                mock(BizNoGenerator.class), new DigestService(), chainTaskService, CLOCK);
        initTableInfo();
    }

    /**
     * LambdaUpdateWrapper 的列名解析依赖 MP 的 TableInfo 缓存，
     * 纯单元测试没有 MyBatis-Plus 运行时，必须手动注册一次。
     */
    static void initTableInfo() {
        var assistant = new org.apache.ibatis.builder.MapperBuilderAssistant(
                new com.baomidou.mybatisplus.core.MybatisConfiguration(), "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant,
                CharityProject.class);
    }

    private static ProjectUpsertReq req() {
        return new ProjectUpsertReq("测试项目", "简介", "详情", "EDU",
                1_000_000L,
                OffsetDateTime.parse("2026-12-10T09:00:00+08:00"),
                OffsetDateTime.parse("2027-01-10T09:00:00+08:00"),
                null);
    }

    private static CharityProject project(String status) {
        CharityProject p = new CharityProject();
        p.setId(9L);
        p.setProjectNo("PRJ20261202000001");
        p.setOrgUserId(ORG_ID);
        p.setStatus(status);
        p.setTargetAmount(1_000_000L);
        p.setStartAt(LocalDateTime.of(2026, 12, 10, 1, 0));
        p.setEndAt(LocalDateTime.of(2027, 1, 10, 1, 0));
        p.setRaisedAmount(0L);
        p.setSpentAmount(0L);
        return p;
    }

    @Test
    @DisplayName("创建：结束时间早于开始时间被拒绝（BIZ-02 ERR-30005）")
    void createRejectsInvertedTimeWindow() {
        ProjectUpsertReq bad = new ProjectUpsertReq("t", "s", "c", "EDU", 1000L,
                OffsetDateTime.parse("2027-01-10T09:00:00+08:00"),
                OffsetDateTime.parse("2026-12-10T09:00:00+08:00"), null);
        assertThatThrownBy(() -> service.orgCreate(ORG_ID, bad))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-30005");
    }

    @Test
    @DisplayName("创建：结束时间早于当前时间被拒绝（BIZ-02，绕过前端直接调接口也拦得住）")
    void createRejectsExpiredWindow() {
        // 时钟固定为 2026-12-02T04:00Z；这里结束时间是 2026-12-01，已过期
        ProjectUpsertReq bad = new ProjectUpsertReq("t", "s", "c", "EDU", 1000L,
                OffsetDateTime.parse("2026-11-01T09:00:00+08:00"),
                OffsetDateTime.parse("2026-12-01T09:00:00+08:00"), null);

        assertThatThrownBy(() -> service.orgCreate(ORG_ID, bad))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-30005");

        verify(projectMapper, never()).insert(any(CharityProject.class));
    }

    @Test
    @DisplayName("编辑：结束时间已过期同样被拒绝（BIZ-02 对编辑生效，不只是创建）")
    void updateRejectsExpiredWindow() {
        when(projectMapper.selectByNo("PRJ20261202000001")).thenReturn(project("DRAFT"));
        ProjectUpsertReq bad = new ProjectUpsertReq("t", "s", "c", "EDU", 1000L,
                OffsetDateTime.parse("2026-11-01T09:00:00+08:00"),
                OffsetDateTime.parse("2026-12-01T09:00:00+08:00"), null);

        assertThatThrownBy(() -> service.orgUpdate(ORG_ID, "PRJ20261202000001", bad))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-30005");

        verify(projectMapper, never()).updateById(any(CharityProject.class));
    }

    @Test
    @DisplayName("提交审核：状态机 DRAFT→PENDING_REVIEW（条件更新防并发双提交）")
    void submitTransitionsState() {
        when(projectMapper.selectByNo("PRJ20261202000001")).thenReturn(project("DRAFT"));
        when(projectMapper.update(any(), any())).thenReturn(1);

        service.orgSubmit(ORG_ID, "PRJ20261202000001");

        verify(projectMapper).update(eq(null),
                any(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class));
    }

    @Test
    @DisplayName("提交审核：同组织待审达 5 个时拒绝（BIZ-04 ERR-30007），且不改状态")
    void submitRejectsWhenPendingQuotaReached() {
        when(projectMapper.selectByNo("PRJ20261202000001")).thenReturn(project("DRAFT"));
        when(projectMapper.countByOrgAndStatus(ORG_ID, "PENDING_REVIEW")).thenReturn(5L);

        assertThatThrownBy(() -> service.orgSubmit(ORG_ID, "PRJ20261202000001"))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-30007");

        // 先锁组织行再计数：并发提交必须在同一临界区内计数，否则上限会被突破
        verify(userMapper).lockById(ORG_ID);
        verify(projectMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("提交审核：待审 4 个时放行（上限是 5，边界不能写成 > 4）")
    void submitAllowsUnderPendingQuota() {
        when(projectMapper.selectByNo("PRJ20261202000001")).thenReturn(project("DRAFT"));
        when(projectMapper.countByOrgAndStatus(ORG_ID, "PENDING_REVIEW")).thenReturn(4L);
        when(projectMapper.update(any(), any())).thenReturn(1);

        service.orgSubmit(ORG_ID, "PRJ20261202000001");

        verify(projectMapper).update(eq(null),
                any(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class));
    }

    @Test
    @DisplayName("提交审核：非本人项目返回 ERR-30301（数据归属校验）")
    void submitRejectsOtherOrg() {
        when(projectMapper.selectByNo("PRJ20261202000001")).thenReturn(project("DRAFT"));

        assertThatThrownBy(() -> service.orgSubmit(99L, "PRJ20261202000001"))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-30301");
    }

    @Test
    @DisplayName("审核通过：置 PUBLISHING 并创建 createProject 上链任务（同一事务）")
    void reviewApproveCreatesChainTask() {
        when(projectMapper.selectByNo("PRJ20261202000001")).thenReturn(project("PENDING_REVIEW"));
        when(projectMapper.update(any(), any())).thenReturn(1);
        ChainTask task = new ChainTask();
        task.setTaskNo("TASK20261202120000000001");
        when(chainTaskService.createPending(eq(RecordType.PROJECT), anyLong(), anyString(), any()))
                .thenReturn(task);

        Map<String, Object> data = service.adminReview(ADMIN_ID, "PRJ20261202000001", true, "同意");

        assertThat(data.get("status")).isEqualTo("PUBLISHING");
        assertThat(data.get("chainTaskNo")).isEqualTo("TASK20261202120000000001");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payload =
                ArgumentCaptor.forClass((Class) Map.class);
        verify(chainTaskService).createPending(eq(RecordType.PROJECT), eq(9L),
                eq("PRJ20261202000001"), payload.capture());
        // payload 自包含：目标金额、起止时间与摘要（上链重放不回查业务表）
        assertThat(payload.getValue())
                .containsEntry("targetAmount", 1_000_000L)
                .containsKey("startAtEpoch")
                .containsKey("endAtEpoch")
                .containsKey("digest");
        // 摘要必须符合 5.5 规范（用 DigestService 独立复算比对）
        String expectDigest = new DigestService().digestProject("PRJ20261202000001", 1_000_000L,
                project("PENDING_REVIEW").getStartAt().toEpochSecond(ZoneOffset.UTC));
        assertThat(payload.getValue().get("digest")).isEqualTo("0x" + expectDigest);
    }

    @Test
    @DisplayName("审核驳回：remark 必填（ERR-30009）")
    void rejectRequiresRemark() {
        when(projectMapper.selectByNo("PRJ20261202000001")).thenReturn(project("PENDING_REVIEW"));

        assertThatThrownBy(() -> service.adminReview(ADMIN_ID, "PRJ20261202000001", false, "  "))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-30009");
        verify(chainTaskService, never()).createPending(any(), anyLong(), anyString(), any());
    }

    @Test
    @DisplayName("审核：仅 PENDING_REVIEW 可审（状态机拒绝）")
    void reviewRejectsWrongStatus() {
        when(projectMapper.selectByNo("PRJ20261202000001")).thenReturn(project("DRAFT"));

        assertThatThrownBy(() -> service.adminReview(ADMIN_ID, "PRJ20261202000001", true, null))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-30003");
    }

    @Test
    @DisplayName("删除：仅草稿可删")
    void deleteOnlyDraft() {
        when(projectMapper.selectByNo("PRJ20261202000001")).thenReturn(project("PUBLISHED"));

        assertThatThrownBy(() -> service.orgDelete(ORG_ID, "PRJ20261202000001"))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-30008");
    }
}
