package com.charitychain.chain.ledger;

import com.charitychain.chain.entity.BlockchainTransaction;
import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.common.constant.RecordType;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Mock 账本测试：验证从不可变 payload 还原链上存证。 */
class DbChainLedgerTest {

    private ChainTaskMapper taskMapper;
    private BlockchainTxMapper txMapper;
    private DbChainLedger ledger;

    @BeforeEach
    void setUp() {
        taskMapper = mock(ChainTaskMapper.class);
        txMapper = mock(BlockchainTxMapper.class);
        ledger = new DbChainLedger(taskMapper, txMapper, new ObjectMapper());
    }

    @Test
    @DisplayName("成功任务的 payload 作为链上存证快照，含 digest 与关键字段")
    void readSuccessTask() {
        ChainTask task = new ChainTask();
        task.setTaskNo("TASK20261202000001");
        task.setStatus("SUCCESS");
        task.setPayload("""
                {"bizType":"DONATION","bizNo":"DNT20261202000137","amount":500000,
                 "donatedAtEpoch":1764661872,"donor":"0xc4bdfde87c8f417303d3377d004a4e1028306c10",
                 "digest":"0xabcdef"}
                """);
        when(taskMapper.selectSuccessByBiz("DONATION", "DNT20261202000137")).thenReturn(task);

        BlockchainTransaction tx = new BlockchainTransaction();
        tx.setTxHash("0xtx123");
        tx.setConfirmedAt(LocalDateTime.of(2026, 12, 2, 4, 31, 14));
        when(txMapper.selectSuccessByBiz("DONATION", "DNT20261202000137")).thenReturn(tx);

        OnChainRecord result = ledger.read(RecordType.DONATION, "DNT20261202000137");

        assertThat(result).isNotNull();
        assertThat(result.digest()).isEqualTo("0xabcdef");
        assertThat(result.txHash()).isEqualTo("0xtx123");
        assertThat(result.fields()).containsEntry("amount", 500000)
                .containsEntry("digest", "0xabcdef");
    }

    @Test
    @DisplayName("无成功任务返回 null，驱动 NOT_ON_CHAIN 而非误报篡改")
    void absent() {
        when(taskMapper.selectSuccessByBiz("DONATION", "DNT00000000000000")).thenReturn(null);

        assertThat(ledger.read(RecordType.DONATION, "DNT00000000000000")).isNull();
    }
}
