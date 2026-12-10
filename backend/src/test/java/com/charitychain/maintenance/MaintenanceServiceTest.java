package com.charitychain.maintenance;

import com.charitychain.chain.dto.VerifyVO;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.chain.service.ChainVerifyService;
import com.charitychain.common.constant.RecordType;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.expense.mapper.ExpenseRecordMapper;
import com.charitychain.project.mapper.CharityProjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 维护任务测试：全部用 Mockito，不连数据库、不发起 RPC。
 */
class MaintenanceServiceTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-10T02:00:00Z"), ZoneId.of("UTC"));

    private CharityProjectMapper projectMapper;

    private ChainTaskMapper chainTaskMapper;

    private DonationRecordMapper donationMapper;

    private ExpenseRecordMapper expenseMapper;

    private BlockchainTxMapper txMapper;

    private ChainVerifyService verifyService;

    private MaintenanceProperties properties;

    private MaintenanceService service;

    @BeforeEach
    void setUp() {
        projectMapper = mock(CharityProjectMapper.class);
        chainTaskMapper = mock(ChainTaskMapper.class);
        donationMapper = mock(DonationRecordMapper.class);
        expenseMapper = mock(ExpenseRecordMapper.class);
        txMapper = mock(BlockchainTxMapper.class);
        verifyService = mock(ChainVerifyService.class);
        properties = new MaintenanceProperties();
        service = new MaintenanceService(projectMapper, chainTaskMapper, donationMapper,
                expenseMapper, txMapper, verifyService, properties, CLOCK);
    }

    @Test
    @DisplayName("到期关闭：直接用 UTC 当前时间做条件更新，返回关闭条数")
    void closeExpiredProjects() {
        when(projectMapper.closeExpired(any())).thenReturn(3);

        assertThat(service.closeExpiredProjects()).isEqualTo(3);

        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(projectMapper).closeExpired(captor.capture());
        // 固定时钟 2026-12-10T02:00Z
        assertThat(captor.getValue()).isEqualTo(LocalDateTime.of(2026, 12, 10, 2, 0));
    }

    @Test
    @DisplayName("死任务清理：只删超过保留期（默认 30 天）的 DEAD 任务")
    void purgeDeadTasks() {
        when(chainTaskMapper.deleteDeadBefore(any())).thenReturn(2);

        assertThat(service.purgeDeadTasks()).isEqualTo(2);

        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(chainTaskMapper).deleteDeadBefore(captor.capture());
        assertThat(captor.getValue()).isEqualTo(LocalDateTime.of(2026, 11, 10, 2, 0));
    }

    @Test
    @DisplayName("状态对账：任务成功但捐赠停在 PENDING → 回填 CONFIRMED 并累加筹款")
    void reconcileDonation() {
        DonationRecordMapper.ReconcileRow row = new DonationRecordMapper.ReconcileRow();
        row.setId(11L);
        row.setProjectId(5L);
        row.setAmount(50_000L);
        row.setDonationNo("DNT20261201000001");
        row.setRecordKey("0xabc");
        row.setTxHash("0xdead");
        when(donationMapper.selectNeedReconcile(anyInt())).thenReturn(List.of(row));
        when(donationMapper.markConfirmedOnReconcile(eq(11L), eq("0xabc"), eq("0xdead"),
                anyLong(), any())).thenReturn(1);

        assertThat(service.reconcileBusinessStatus()).isEqualTo(1);

        // 金额必须补进项目汇总，否则「已筹」会少这一笔
        verify(projectMapper).incrementRaised(5L, 50_000L);
    }

    @Test
    @DisplayName("状态对账：冲销单回填后要同时置原支出 REVERSED 并回补 spent")
    void reconcileReversalCompensatesOriginal() {
        ExpenseRecordMapper.ReconcileRow row = new ExpenseRecordMapper.ReconcileRow();
        row.setId(21L);
        row.setProjectId(5L);
        row.setAmount(30_000L);
        row.setExpenseNo("REV20261201000001");
        row.setRecordType("REVERSAL");
        row.setReversalOfId(9L);
        row.setRecordKey("0xkey");
        row.setTxHash("0xtx");
        when(expenseMapper.selectNeedReconcile(anyInt())).thenReturn(List.of(row));
        when(expenseMapper.markConfirmedOnReconcile(eq(21L), eq("0xkey"), eq("0xtx"),
                anyLong(), any())).thenReturn(1);
        when(expenseMapper.markReversed(9L)).thenReturn(1);

        assertThat(service.reconcileBusinessStatus()).isEqualTo(1);

        verify(expenseMapper).markReversed(9L);
        verify(projectMapper).decrementSpent(5L, 30_000L);
        // 冲销不能被当成新增支出
        verify(projectMapper, never()).incrementSpent(any(), anyLong());
    }

    @Test
    @DisplayName("汇总校验：只收集偏差并告警，绝不自动改账面金额")
    void checkAggregatesOnlyReports() {
        CharityProjectMapper.AggregateMismatch raised = new CharityProjectMapper.AggregateMismatch();
        raised.setProjectNo("PRJ1");
        raised.setBookAmount(100L);
        raised.setActualAmount(90L);
        CharityProjectMapper.AggregateMismatch spent = new CharityProjectMapper.AggregateMismatch();
        spent.setProjectNo("PRJ2");
        spent.setBookAmount(50L);
        spent.setActualAmount(60L);
        when(projectMapper.checkRaisedMismatch(anyInt())).thenReturn(List.of(raised));
        when(projectMapper.checkSpentMismatch(anyInt())).thenReturn(List.of(spent));

        List<String> issues = service.checkAggregates();

        assertThat(issues).hasSize(2);
        assertThat(issues.get(0)).contains("PRJ1").contains("100").contains("90");
        // 关键：校验任务不得写库（自动重算会掩盖真实问题）
        verify(projectMapper, never()).incrementRaised(any(), anyLong());
        verify(projectMapper, never()).incrementSpent(any(), anyLong());
    }

    @Test
    @DisplayName("摘要巡检：MATCHED 不计入不一致，MISMATCHED 计入")
    void patrolDigests() {
        when(donationMapper.selectRecentConfirmedNos(anyInt())).thenReturn(List.of("DNT1"));
        when(expenseMapper.selectRecentConfirmedNos(anyInt())).thenReturn(List.of("EXP1"));
        when(verifyService.verify(RecordType.DONATION, "DNT1")).thenReturn(verifyResult("MATCHED", "DNT1"));
        when(verifyService.verify(RecordType.EXPENSE, "EXP1")).thenReturn(verifyResult("MISMATCHED", "EXP1"));

        MaintenanceService.PatrolResult result = service.patrolDigests();

        assertThat(result.checked()).isEqualTo(2);
        assertThat(result.mismatched()).isEqualTo(1);
    }

    @Test
    @DisplayName("全部任务可在关闭开关后空转（配置 enabled=false）")
    void disabledStillCallable() {
        properties.setEnabled(false);
        when(donationMapper.selectNeedReconcile(anyInt())).thenReturn(List.of());
        when(expenseMapper.selectNeedReconcile(anyInt())).thenReturn(List.of());
        when(projectMapper.selectNeedReconcile(anyInt())).thenReturn(List.of());
        // Service 层不管开关（开关在 Scheduler），直接调用仍应正常返回 0
        assertThat(service.reconcileBusinessStatus()).isZero();
        assertThat(service.checkAggregates()).isEmpty();
    }

    private static VerifyVO verifyResult(String result, String bizNo) {
        return new VerifyVO(result, "DONATION", bizNo, null, null, null, List.of(), "", null, null);
    }
}
