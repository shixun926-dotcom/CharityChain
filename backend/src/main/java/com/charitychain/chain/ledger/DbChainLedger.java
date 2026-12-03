package com.charitychain.chain.ledger;

import com.charitychain.chain.entity.BlockchainTransaction;
import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.common.constant.RecordType;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;

/**
 * Mock 阶段的链上存证读取（{@code app.chain.gateway-mode=mock}）。
 *
 * <p><b>为什么读 payload 而不是业务表</b>：验证要回答「链上当时写的是什么」。
 * 业务记录（donation_record / expense_record）的金额、时间可能被 DB 管理员直接改掉——
 * 这正是篡改演示要模拟的场景。而 chain_task.payload 在任务创建时一次写入、之后
 * 只更新状态列，其 digest 与关键字段就是当时交给 {@code MockChainGateway} 的入参，
 * 与合约中保存的值一致。用它作为链上快照，篡改演示才能被正确检出。</p>
 *
 * <p>阶段三接 Web3j 后，新增一个 {@code ChainLedger} 实现直接 eth_call 合约的
 * getDonation/getExpense/getProject 即可，{@code ChainVerifyService} 不用改。</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.chain", name = "gateway-mode", havingValue = "mock", matchIfMissing = true)
public class DbChainLedger implements ChainLedger {

    private final ChainTaskMapper taskMapper;
    private final BlockchainTxMapper txMapper;
    private final ObjectMapper objectMapper;

    public DbChainLedger(ChainTaskMapper taskMapper, BlockchainTxMapper txMapper, ObjectMapper objectMapper) {
        this.taskMapper = taskMapper;
        this.txMapper = txMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public OnChainRecord read(RecordType type, String bizNo) {
        ChainTask task = taskMapper.selectSuccessByBiz(type.name(), bizNo);
        if (task == null || task.getPayload() == null || task.getPayload().isBlank()) {
            return null;
        }
        Map<String, Object> fields = parsePayload(task.getPayload());
        Object digest = fields.get("digest");
        if (digest == null || digest.toString().isBlank()) {
            return null;
        }

        BlockchainTransaction tx = txMapper.selectSuccessByBiz(type.name(), bizNo);
        String txHash = tx == null ? task.getLastTxHash() : tx.getTxHash();
        java.time.LocalDateTime recordedAt = tx == null ? null : tx.getConfirmedAt();
        return new OnChainRecord(digest.toString(), recordedAt, txHash, fields);
    }

    private Map<String, Object> parsePayload(String payload) {
        try {
            Map<String, Object> parsed = objectMapper.readValue(payload, new TypeReference<>() { });
            return parsed == null ? Collections.emptyMap() : parsed;
        } catch (JsonProcessingException ex) {
            // payload 是本系统写入的合法 JSON；解析失败说明数据损坏，按「无存证」处理比误报篡改更安全
            return Collections.emptyMap();
        }
    }
}
