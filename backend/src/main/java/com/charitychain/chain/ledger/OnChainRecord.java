package com.charitychain.chain.ledger;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 链上存证快照：验证时对「当时写入合约的那份数据」的只读视图。
 *
 * <p>阶段二（Mock 网关）由 {@code DbChainLedger} 从成功上链任务的不可变 payload
 * 还原——payload 在建任务时一次写入、 thereafter 不再修改，因此它精确记录了
 * 当时提交给合约的字段值；阶段三换 Web3j 网关后，可由读链实现直接从合约取值，
 * 上层验证服务无需改动。</p>
 *
 * @param digest      链上摘要，{@code 0x} + 64 位 hex
 * @param recordedAt  链上确认时间（UTC）
 * @param txHash      交易哈希
 * @param fields      参与摘要的字段快照（金额/时间/分类等），用于逐字段比对
 */
public record OnChainRecord(String digest, LocalDateTime recordedAt, String txHash,
                            Map<String, Object> fields) {

    /** 链上确实不存在该记录时用 Singleton，避免上层到处判 null 又要区分原因。 */
    public static final OnChainRecord ABSENT = null;
}
