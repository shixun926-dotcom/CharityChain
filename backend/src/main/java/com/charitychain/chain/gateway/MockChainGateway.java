package com.charitychain.chain.gateway;

import com.charitychain.chain.entity.ChainTask;
import com.charitychain.common.util.Keccak256;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Mock 网关：本地模拟出块（{@code app.chain.gateway-mode=mock}，默认）。
 *
 * <p><b>边界必须说清楚</b>：它只模拟「发出交易 → 等回执 → 返回 txHash/区块号」这一步，
 * 调度器的扫描、抢占、退避、超时回收、业务回写全部是真实逻辑；阶段三换成 Web3j 网关时，
 * 只需实现同一个接口，其余代码不动。</p>
 *
 * <p>txHash 与区块号由 taskNo 确定性派生：同一任务重放会得到相同 txHash，
 * 便于在台账里识别重复投递。</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.chain", name = "gateway-mode", havingValue = "mock")
public class MockChainGateway implements ChainGateway {

    private static final Logger log = LoggerFactory.getLogger(MockChainGateway.class);

    /** 模拟区块高度基线，之后每笔交易 +1，保证单调。 */
    private static final long BASE_BLOCK = 1000;

    private final AtomicLong blockCounter = new AtomicLong(BASE_BLOCK);

    @Override
    public ChainCallResult send(ChainTask task) {
        if (task.getRecordKey() == null || task.getRecordKey().isBlank()) {
            throw new ChainCallException(ChainCallException.Type.PERMANENT, "recordKey 缺失，参数组装错误");
        }
        // 确定性 txHash：keccak256(taskNo + "|mock")
        String txHash = "0x" + Keccak256.hashHex(task.getTaskNo() + "|mock");
        long blockNumber = blockCounter.incrementAndGet();
        log.info("[mock-gateway] 任务 {} 已模拟上链 tx={} block={}", task.getTaskNo(), txHash, blockNumber);
        return new ChainCallResult(txHash, blockNumber);
    }
}
