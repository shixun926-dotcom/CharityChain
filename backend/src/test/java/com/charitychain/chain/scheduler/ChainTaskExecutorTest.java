package com.charitychain.chain.scheduler;

import com.charitychain.chain.entity.BlockchainTransaction;
import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.gateway.ChainCallException;
import com.charitychain.chain.gateway.ChainCallResult;
import com.charitychain.chain.gateway.ChainGateway;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.chain.properties.ChainProperties;
import com.charitychain.donation.entity.DonationRecord;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 上链调度执行器测试：成功回写、错误分类、退避与 DEAD（文档 4.5.4/4.5.5）。
 */
class ChainTaskExecutorTest {

    private ChainGateway gateway;

    private ChainTaskMapper chainTaskMapper;

    private BlockchainTxMapper txMapper;

    private CharityProjectMapper projectMapper;

    private DonationRecordMapper donationMapper;

    private ExpenseRecordMapper expenseMapper;

    private ChainTaskExecutor executor;

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-02T04:00:00Z"), ZoneId.of("UTC"));

    private static final ChainProperties PROPS = new ChainProperties(true, "mock", 3, 300, 50);

    private static final String TX = "0x" + "a".repeat(64);

    @BeforeEach
    void setUp() {
        gateway = mock(ChainGateway.class);
        chainTaskMapper = mock(ChainTaskMapper.class);
        txMapper = mock(BlockchainTxMapper.class);
        projectMapper = mock(CharityProjectMapper.class);
        donationMapper = mock(DonationRecordMapper.class);
        expenseMapper = mock(ExpenseRecordMapper.class);
        executor = new ChainTaskExecutor(gateway, PROPS, chainTaskMapper, txMapper,
                projectMapper, donationMapper, expenseMapper, CLOCK);
    }

    private static ChainTask task(String bizType, long bizId, String bizNo, int retryCount) {
        ChainTask t = new ChainTask();
        t.setId(77L);
        t.setTaskNo("TASK20261202120000000001");
        t.setBizType(bizType);
        t.setBizId(bizId);
        t.setBizNo(bizNo);
        t.setRecordKey("0x" + "b".repeat(64));
        t.setPayload("{\"bizType\":\"" + bizType + "\",\"method\":\"donate\"}");
        t.setStatus("SENDING");
        t.setRetryCount(retryCount);
        return t;
    }

    @Test
    @DisplayName("成功：回执入台账、任务 SUCCESS、捐赠 CONFIRMED、raised_amount 累加")
    void donationConfirmSideEffects() {
        ChainTask t = task("DONATION", 5L, "DNT20261202000001", 0);
        DonationRecord donation = new DonationRecord();
        donation.setId(5L);
        donation.setProjectId(1L);
        donation.setProjectNo("PRJ20261201000008");
        donation.setAmount(500_000L);
        when(donationMapper.selectById(5L)).thenReturn(donation);
        when(donationMapper.markConfirmed(eq(5L), anyString(), anyString(), anyLong(), any()))
                .thenReturn(1);
        when(gateway.send(t)).thenReturn(new ChainCallResult(TX, 128L));

        boolean ok = executor.execute(t);

        assertThat(ok).isTrue();
        verify(chainTaskMapper).finishSuccess(77L, TX);
        ArgumentCaptor<BlockchainTransaction> tx = ArgumentCaptor.forClass(BlockchainTransaction.class);
        verify(txMapper).insert(tx.capture());
        assertThat(tx.getValue().getTxHash()).isEqualTo(TX);
        assertThat(tx.getValue().getBlockNumber()).isEqualTo(128L);
        // 只有 CONFIRMED 才计入筹款（文档 3.3 红线）
        verify(projectMapper).incrementRaised(1L, 500_000L);
    }

    @Test
    @DisplayName("PERMANENT 错误：不重试，任务 DEAD + 捐赠 FAILED（文档 4.5.5）")
    void permanentFailureGoesDead() {
        ChainTask t = task("DONATION", 5L, "DNT20261202000001", 0);
        when(gateway.send(t)).thenThrow(
                new ChainCallException(ChainCallException.Type.PERMANENT, "NotOperator"));

        assertThat(executor.execute(t)).isFalse();
        verify(chainTaskMapper).finishDead(eq(77L), anyString());
        verify(donationMapper).markFailed(5L);
        verify(chainTaskMapper, never()).retryLater(anyLong(), eq(1), any(), any());
    }

    @Test
    @DisplayName("TRANSIENT 错误：指数退避 5s（第 1 次重试）")
    void transientFailureSchedulesBackoff() {
        ChainTask t = task("DONATION", 5L, "DNT20261202000001", 0);
        when(gateway.send(t)).thenThrow(
                new ChainCallException(ChainCallException.Type.TRANSIENT, "connection reset"));

        assertThat(executor.execute(t)).isFalse();
        ArgumentCaptor<LocalDateTime> next = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(chainTaskMapper).retryLater(eq(77L), eq(1), next.capture(), anyString());
        assertThat(next.getValue()).isEqualTo(LocalDateTime.of(2026, 12, 2, 4, 0, 5));
        verify(donationMapper, never()).markFailed(anyLong());
    }

    @Test
    @DisplayName("重试耗尽：任务 DEAD + 业务置 FAILED")
    void retriesExhaustedGoesDead() {
        ChainTask t = task("DONATION", 5L, "DNT20261202000001", 3);
        when(gateway.send(t)).thenThrow(
                new ChainCallException(ChainCallException.Type.TRANSIENT, "timeout"));

        assertThat(executor.execute(t)).isFalse();
        verify(chainTaskMapper).finishDead(eq(77L), anyString());
        verify(donationMapper).markFailed(5L);
    }

    @Test
    @DisplayName("退避序列：5/15/45/135/405 秒，上限 600")
    void backoffSequence() {
        assertThat(ChainTaskExecutor.backoffSeconds(1)).isEqualTo(5);
        assertThat(ChainTaskExecutor.backoffSeconds(2)).isEqualTo(15);
        assertThat(ChainTaskExecutor.backoffSeconds(3)).isEqualTo(45);
        assertThat(ChainTaskExecutor.backoffSeconds(4)).isEqualTo(135);
        assertThat(ChainTaskExecutor.backoffSeconds(5)).isEqualTo(405);
        assertThat(ChainTaskExecutor.backoffSeconds(6)).isEqualTo(600);
    }

    @Test
    @DisplayName("冲销确认：原支出置 REVERSED + spent_amount 回补（文档 4.4 口径）")
    void reversalConfirmReversesOriginal() {
        ChainTask t = task("REVERSAL", 9L, "REV20261202000004", 0);
        com.charitychain.expense.entity.ExpenseRecord reversal =
                new com.charitychain.expense.entity.ExpenseRecord();
        reversal.setId(9L);
        reversal.setReversalOfId(8L);
        reversal.setAmount(400_000L);
        com.charitychain.expense.entity.ExpenseRecord original =
                new com.charitychain.expense.entity.ExpenseRecord();
        original.setId(8L);
        original.setProjectId(2L);
        original.setAmount(400_000L);
        when(expenseMapper.selectById(9L)).thenReturn(reversal);
        when(expenseMapper.selectById(8L)).thenReturn(original);
        when(expenseMapper.markConfirmed(eq(9L), anyString(), anyString(), anyLong(), any()))
                .thenReturn(1);
        when(expenseMapper.markReversed(8L)).thenReturn(1);
        when(gateway.send(t)).thenReturn(new ChainCallResult(TX, 130L));

        assertThat(executor.execute(t)).isTrue();
        verify(expenseMapper).markReversed(8L);
        verify(projectMapper).decrementSpent(2L, 400_000L);
    }

    @Test
    @DisplayName("调度器：schedulerEnabled=false 时整轮跳过")
    void schedulerSkipsWhenDisabled() {
        ChainTaskMapper mapper = mock(ChainTaskMapper.class);
        ChainTaskScheduler scheduler = new ChainTaskScheduler(
                new ChainProperties(false, "mock", 5, 300, 50), mapper,
                new ChainTaskExecutor(gateway, PROPS, mapper, txMapper, projectMapper,
                        donationMapper, expenseMapper, CLOCK));

        scheduler.dispatch();

        verify(mapper, never()).selectDispatchable(50);
        verify(mapper, never()).recycleStaleSending(300);
    }
}
