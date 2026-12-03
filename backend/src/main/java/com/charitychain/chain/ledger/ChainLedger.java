package com.charitychain.chain.ledger;

import com.charitychain.common.constant.RecordType;

/**
 * 链上存证读取口（验证侧）。与写入侧的 {@code ChainGateway} 对称：
 *
 * <ul>
 *   <li>写入：{@code ChainGateway.send(task)} —— 阶段三换 Web3j；</li>
 *   <li>读取：{@code ChainLedger.read(type, bizNo)} —— 阶段三换「直接读合约 / 事件回放」。</li>
 * </ul>
 *
 * <p>这样验证服务只依赖本接口，不关心链上数据此刻来自 chain_task.payload 快照
 * 还是真实的 eth_call。返回 {@code null} 表示链上无此记录。</p>
 */
public interface ChainLedger {

    /**
     * 按业务类型与单号读取链上存证。
     *
     * @param type  记录类型
     * @param bizNo 业务单号
     * @return 存证快照；链上不存在返回 {@code null}
     */
    OnChainRecord read(RecordType type, String bizNo);
}
