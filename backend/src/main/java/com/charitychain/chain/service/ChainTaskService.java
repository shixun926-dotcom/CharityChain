package com.charitychain.chain.service;

import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.util.BizNoGenerator;
import com.charitychain.common.util.BizNoType;
import com.charitychain.common.util.Keccak256;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 上链任务创建服务（Outbox 写入侧，文档 4.5）。
 *
 * <p>核心纪律：{@link #createPending} 标注 {@code MANDATORY} 事务传播——
 * 它<b>必须</b>在业务记录写入的同一个事务里被调用。若业务方法没有事务，
 * 这里会直接抛异常，而不是悄悄生成一张「有捐赠单没任务」的孤儿记录
 * （文档 4.2 分步说明第 4 步）。</p>
 */
@Service
public class ChainTaskService {

    private final ChainTaskMapper chainTaskMapper;

    private final BizNoGenerator bizNoGenerator;

    private final ObjectMapper objectMapper;

    public ChainTaskService(ChainTaskMapper chainTaskMapper,
                            BizNoGenerator bizNoGenerator, ObjectMapper objectMapper) {
        this.chainTaskMapper = chainTaskMapper;
        this.bizNoGenerator = bizNoGenerator;
        this.objectMapper = objectMapper;
    }

    /**
     * 在当前事务内创建一条 PENDING 上链任务。
     *
     * @param bizType 业务记录类型（PROJECT/DONATION/EXPENSE/REVERSAL）
     * @param bizId   业务表主键
     * @param bizNo   业务单号（recordKey 由它派生，改单号等于换钥匙）
     * @param payload 合约调用参数（自包含 JSON，重放时无需回查业务表）
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public ChainTask createPending(RecordType bizType, Long bizId, String bizNo, Map<String, Object> payload) {
        ChainTask task = new ChainTask();
        task.setTaskNo(bizNoGenerator.next(BizNoType.CHAIN_TASK));
        task.setBizType(bizType.name());
        task.setBizId(bizId);
        task.setBizNo(bizNo);
        task.setRecordKey("0x" + Keccak256.hashHex(bizNo));
        task.setPayload(toJson(withCommonPayloadFields(bizType, bizId, bizNo, payload)));
        task.setStatus("PENDING");
        task.setRetryCount(0);
        chainTaskMapper.insert(task);
        return task;
    }

    /** 公共字段放进 payload，网关实现不必再拼装。 */
    private Map<String, Object> withCommonPayloadFields(RecordType bizType, Long bizId,
                                                        String bizNo, Map<String, Object> payload) {
        Map<String, Object> full = new LinkedHashMap<>();
        full.put("bizType", bizType.name());
        full.put("bizId", bizId);
        full.put("bizNo", bizNo);
        full.put("method", switch (bizType) {
            case PROJECT -> "createProject";
            case DONATION -> "donate";
            case EXPENSE -> "recordExpense";
            case REVERSAL -> "reverseExpense";
        });
        if (payload != null) {
            full.putAll(payload);
        }
        return full;
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("上链任务 payload 序列化失败", ex);
        }
    }
}
