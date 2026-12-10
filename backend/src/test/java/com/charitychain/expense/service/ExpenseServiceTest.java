package com.charitychain.expense.service;

import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.service.ChainTaskService;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.exception.BizException;
import com.charitychain.common.util.BizNoGenerator;
import com.charitychain.common.util.DigestService;
import com.charitychain.expense.dto.ExpenseCreateReq;
import com.charitychain.expense.dto.ExpenseVO;
import com.charitychain.expense.entity.ExpenseRecord;
import com.charitychain.expense.mapper.ExpenseRecordMapper;
import com.charitychain.file.entity.FileAttachment;
import com.charitychain.file.service.FileStorageService;
import com.charitychain.user.mapper.SysUserMapper;
import com.charitychain.project.entity.CharityProject;
import com.charitychain.project.mapper.CharityProjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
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
 * 支出与冲销测试：双重余额校验、BIZ-21~23（Mockito 单元测试）。
 */
class ExpenseServiceTest {

    private ExpenseRecordMapper expenseMapper;

    private CharityProjectMapper projectMapper;

    private ChainTaskService chainTaskService;

    private FileStorageService fileStorageService;

    private SysUserMapper userMapper;

    private ExpenseService service;

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-02T04:00:00Z"), ZoneId.of("UTC"));

    private static final long ORG_ID = 3L;
    private static final long ADMIN_ID = 2L;
    private static final long PROJECT_ID = 1L;

    @BeforeEach
    void setUp() {
        expenseMapper = mock(ExpenseRecordMapper.class);
        projectMapper = mock(CharityProjectMapper.class);
        chainTaskService = mock(ChainTaskService.class);
        fileStorageService = mock(FileStorageService.class);
        userMapper = mock(SysUserMapper.class);
        // 单号 mock：next() 默认返回 null 会破坏摘要计算，必须打桩
        BizNoGenerator generator = mock(BizNoGenerator.class);
        when(generator.next(com.charitychain.common.util.BizNoType.EXPENSE))
                .thenReturn("EXP20261202000002");
        when(generator.next(com.charitychain.common.util.BizNoType.REVERSAL))
                .thenReturn("REV20261202000004");
        service = new ExpenseService(expenseMapper, projectMapper, chainTaskService,
                generator, new DigestService(), fileStorageService, userMapper, CLOCK);
        // LambdaUpdateWrapper 依赖 MP 的 TableInfo 缓存，单元测试手动注册
        var assistant = new org.apache.ibatis.builder.MapperBuilderAssistant(
                new com.baomidou.mybatisplus.core.MybatisConfiguration(), "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant,
                ExpenseRecord.class);
    }

    private static CharityProject project(long raised, long spent, String chainKey) {
        CharityProject p = new CharityProject();
        p.setId(PROJECT_ID);
        p.setProjectNo("PRJ20261201000008");
        p.setOrgUserId(ORG_ID);
        p.setStatus("PUBLISHED");
        p.setTargetAmount(1_000_000L);
        p.setRaisedAmount(raised);
        p.setSpentAmount(spent);
        // availableAmount 是生成列；测试直接模拟数据库返回值
        p.setAvailableAmount(raised - spent);
        p.setChainProjectKey(chainKey);
        return p;
    }

    private static ExpenseCreateReq req(long amount) {
        return new ExpenseCreateReq("PRJ20261201000008", amount, "SUPPLIES", "采购冬衣",
                OffsetDateTime.parse("2026-12-02T12:00:00+08:00"), null, null);
    }

    @Test
    @DisplayName("提交支出：可用 − 在途 ≥ 金额（第一道余额校验，ERR-40102）")
    void createRejectsWhenBalanceInsufficient() {
        // 可用 320000，在途 100000，申请 250000 → 拒绝
        when(projectMapper.selectByNo("PRJ20261201000008"))
                .thenReturn(project(500_000L, 180_000L, "0xabc"));
        when(expenseMapper.sumInFlight(PROJECT_ID)).thenReturn(100_000L);

        assertThatThrownBy(() -> service.create(ORG_ID, req(250_000L)))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-40102");
    }

    @Test
    @DisplayName("提交支出：非本人项目返回 ERR-40301（数据归属校验）")
    void createRejectsOtherOrg() {
        when(projectMapper.selectByNo("PRJ20261201000008"))
                .thenReturn(project(500_000L, 0L, "0xabc"));

        assertThatThrownBy(() -> service.create(99L, req(100L)))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-40301");
    }

    @Test
    @DisplayName("提交支出成功：PENDING_REVIEW + 摘要按 5.5 规范（无证明材料按全零）")
    void createWritesDigest() {
        when(projectMapper.selectByNo("PRJ20261201000008"))
                .thenReturn(project(500_000L, 180_000L, "0xabc"));
        when(expenseMapper.sumInFlight(PROJECT_ID)).thenReturn(0L);

        ExpenseVO vo = service.create(ORG_ID, req(180_000L));

        assertThat(vo.status()).isEqualTo("PENDING_REVIEW");
        ArgumentCaptor<ExpenseRecord> captor = ArgumentCaptor.forClass(ExpenseRecord.class);
        verify(expenseMapper).insert(captor.capture());
        ExpenseRecord saved = captor.getValue();
        String expect = new DigestService().digestExpense(saved.getExpenseNo(),
                "PRJ20261201000008", 180_000L,
                LocalDateTime.of(2026, 12, 2, 4, 0, 0).toEpochSecond(java.time.ZoneOffset.UTC),
                "SUPPLIES", null);
        assertThat(saved.getDigest()).isEqualTo(expect);
        // 支出申请阶段不建上链任务（审核通过才建）
        verify(chainTaskService, never()).createPending(any(), anyLong(), anyString(), any());
    }

    @Test
    @DisplayName("审核通过：第二道余额校验（防止期间余额被占用）")
    void reviewRechecksBalance() {
        ExpenseRecord record = record("PENDING_REVIEW");
        when(expenseMapper.selectByNo("EXP20261202000001")).thenReturn(record);
        CharityProject p = project(500_000L, 180_000L, "0xabc");
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(p);
        // 期间被其他支出占用了在途额度
        when(expenseMapper.sumInFlight(PROJECT_ID)).thenReturn(400_000L);

        assertThatThrownBy(() -> service.review(ADMIN_ID, "EXP20261202000001", true, "ok"))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-40102");
        verify(chainTaskService, never()).createPending(any(), anyLong(), anyString(), any());
    }

    @Test
    @DisplayName("审核通过：项目未上链（chainProjectKey 为空）直接拒绝")
    void reviewRejectsUnpublishedProject() {
        ExpenseRecord record = record("PENDING_REVIEW");
        when(expenseMapper.selectByNo("EXP20261202000001")).thenReturn(record);
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(project(500_000L, 0L, null));
        when(expenseMapper.sumInFlight(PROJECT_ID)).thenReturn(0L);

        assertThatThrownBy(() -> service.review(ADMIN_ID, "EXP20261202000001", true, "ok"))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-30003");
    }

    @Test
    @DisplayName("审核通过：APPROVED + recordExpense 上链任务")
    void reviewApproveCreatesChainTask() {
        ExpenseRecord record = record("PENDING_REVIEW");
        when(expenseMapper.selectByNo("EXP20261202000001")).thenReturn(record);
        CharityProject p = project(500_000L, 180_000L, "0xabc");
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(p);
        when(expenseMapper.sumInFlight(PROJECT_ID)).thenReturn(0L);
        when(expenseMapper.update(any(), any())).thenReturn(1);
        ChainTask task = new ChainTask();
        task.setTaskNo("TASK20261202120000000002");
        when(chainTaskService.createPending(eq(RecordType.EXPENSE), anyLong(), anyString(), any()))
                .thenReturn(task);

        Map<String, Object> data = service.review(ADMIN_ID, "EXP20261202000001", true, "ok");

        assertThat(data.get("status")).isEqualTo("APPROVED");
        assertThat(data.get("chainTaskNo")).isEqualTo("TASK20261202120000000002");
    }

    @Test
    @DisplayName("审核驳回：remark 必填")
    void rejectRequiresRemark() {
        ExpenseRecord record = record("PENDING_REVIEW");
        when(expenseMapper.selectByNo("EXP20261202000001")).thenReturn(record);

        assertThatThrownBy(() -> service.review(ADMIN_ID, "EXP20261202000001", false, " "))
                .isInstanceOf(BizException.class);
    }

    @Test
    @DisplayName("BIZ-23：冲销记录不可再被冲销")
    void reversalCannotBeReversed() {
        ExpenseRecord reversal = record("CONFIRMED");
        reversal.setRecordType("REVERSAL");
        when(expenseMapper.selectByNo("REV20261202000001")).thenReturn(reversal);

        assertThatThrownBy(() -> service.reverse(ADMIN_ID, "REV20261202000001", "错"))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-40105");
    }

    @Test
    @DisplayName("BIZ-21：仅 CONFIRMED 的支出可冲销")
    void onlyConfirmedCanBeReversed() {
        ExpenseRecord pending = record("PENDING_REVIEW");
        when(expenseMapper.selectByNo("EXP20261202000001")).thenReturn(pending);

        assertThatThrownBy(() -> service.reverse(ADMIN_ID, "EXP20261202000001", "错"))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-40105");
    }

    @Test
    @DisplayName("冲销成功：插入 REVERSAL 记录 + reverseExpense 上链任务")
    void reverseCreatesReversalRecordAndTask() {
        ExpenseRecord original = record("CONFIRMED");
        when(expenseMapper.selectByNo("EXP20261202000001")).thenReturn(original);
        when(expenseMapper.selectByNo("REV20261202000004")).thenReturn(null);
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(project(500_000L, 180_000L, "0xabc"));
        ChainTask task = new ChainTask();
        task.setTaskNo("TASK20261202120000000003");
        when(chainTaskService.createPending(eq(RecordType.REVERSAL), any(), anyString(), any()))
                .thenReturn(task);

        Map<String, Object> data = service.reverse(ADMIN_ID, "EXP20261202000001", "重复申报");

        assertThat(data.get("status")).isEqualTo("APPROVED");
        ArgumentCaptor<ExpenseRecord> captor = ArgumentCaptor.forClass(ExpenseRecord.class);
        verify(expenseMapper).insert(captor.capture());
        ExpenseRecord saved = captor.getValue();
        assertThat(saved.getRecordType()).isEqualTo("REVERSAL");
        assertThat(saved.getReversalOfId()).isEqualTo(original.getId());
        assertThat(saved.getAmount()).isEqualTo(original.getAmount());
        // 冲销摘要：extra = 被冲销支出单号（文档 5.5）
        String expect = new DigestService().digestReversal(saved.getExpenseNo(),
                "PRJ20261201000008", original.getAmount(),
                saved.getOccurredAt().toEpochSecond(java.time.ZoneOffset.UTC),
                original.getExpenseNo());
        assertThat(saved.getDigest()).isEqualTo(expect);
        verify(chainTaskService).createPending(eq(RecordType.REVERSAL), eq(saved.getId()),
                eq(saved.getExpenseNo()), any());
    }

    @Test
    @DisplayName("凭证文件：摘要用服务端算的 SHA-256，提交后把文件绑定到支出记录")
    void createUsesProofFileDigestAndBinds() {
        when(projectMapper.selectByNo("PRJ20261201000008"))
                .thenReturn(project(500_000L, 180_000L, "0xabc"));
        when(expenseMapper.sumInFlight(PROJECT_ID)).thenReturn(0L);

        String fileSha = "a".repeat(64);
        FileAttachment proof = new FileAttachment();
        proof.setId(77L);
        proof.setBizType("EXPENSE_PROOF");
        proof.setOriginalName("发票.pdf");
        proof.setMimeType("application/pdf");
        proof.setSizeBytes(2048L);
        proof.setSha256(fileSha);
        when(fileStorageService.requireUnbound(77L, ORG_ID, "EXPENSE_PROOF")).thenReturn(proof);
        // 真实 MP 会在 insert 后回填主键，单测里手动补上，否则绑定拿不到 bizId
        org.mockito.Mockito.doAnswer(inv -> {
            ((ExpenseRecord) inv.getArgument(0)).setId(9527L);
            return 1;
        }).when(expenseMapper).insert(any(ExpenseRecord.class));

        ExpenseVO vo = service.create(ORG_ID, new ExpenseCreateReq("PRJ20261201000008",
                180_000L, "SUPPLIES", "采购冬衣",
                OffsetDateTime.parse("2026-12-02T12:00:00+08:00"), 77L,
                // 客户端给一个假摘要，必须被文件摘要覆盖
                "b".repeat(64)));

        ArgumentCaptor<ExpenseRecord> captor = ArgumentCaptor.forClass(ExpenseRecord.class);
        verify(expenseMapper).insert(captor.capture());
        ExpenseRecord saved = captor.getValue();
        assertThat(saved.getProofSha256()).isEqualTo(fileSha);
        assertThat(saved.getDigest()).isEqualTo(new DigestService().digestExpense(
                saved.getExpenseNo(), "PRJ20261201000008", 180_000L,
                LocalDateTime.of(2026, 12, 2, 4, 0, 0).toEpochSecond(java.time.ZoneOffset.UTC),
                "SUPPLIES", fileSha));
        assertThat(vo.proof()).isNotNull();
        assertThat(vo.proof().fileId()).isEqualTo(77L);
        assertThat(vo.proof().originalName()).isEqualTo("发票.pdf");
        verify(fileStorageService).bind(ORG_ID, "ORG", 77L, "EXPENSE_PROOF", 9527L);
    }

    @Test
    @DisplayName("凭证文件：别人的文件不能挂到自己的支出上（ERR-50004），且不落库")
    void createRejectsForeignProofFile() {
        when(projectMapper.selectByNo("PRJ20261201000008"))
                .thenReturn(project(500_000L, 180_000L, "0xabc"));
        when(expenseMapper.sumInFlight(PROJECT_ID)).thenReturn(0L);
        when(fileStorageService.requireUnbound(88L, ORG_ID, "EXPENSE_PROOF"))
                .thenThrow(new BizException(
                        com.charitychain.common.api.ErrorCode.FILE_FORBIDDEN, "只能使用本人上传的凭证文件"));

        assertThatThrownBy(() -> service.create(ORG_ID, new ExpenseCreateReq("PRJ20261201000008",
                180_000L, "SUPPLIES", "采购冬衣",
                OffsetDateTime.parse("2026-12-02T12:00:00+08:00"), 88L, null)))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-50004");

        verify(expenseMapper, never()).insert(any(ExpenseRecord.class));
    }

    private static ExpenseRecord record(String status) {
        ExpenseRecord e = new ExpenseRecord();
        e.setId(30L);
        e.setExpenseNo("EXP20261202000001");
        e.setProjectId(PROJECT_ID);
        e.setProjectNo("PRJ20261201000008");
        e.setOrgUserId(ORG_ID);
        e.setRecordType("EXPENSE");
        e.setAmount(180_000L);
        e.setCategoryCode("SUPPLIES");
        e.setPurpose("采购冬衣");
        e.setOccurredAt(LocalDateTime.of(2026, 12, 2, 4, 0, 0));
        e.setProofSha256(null);
        e.setStatus(status);
        e.setDigest("0".repeat(64));
        return e;
    }
}
