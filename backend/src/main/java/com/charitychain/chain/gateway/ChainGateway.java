package com.charitychain.chain.gateway;

import com.charitychain.chain.entity.ChainTask;

/**
 * 合约调用的<b>唯一出口</b>（文档 8.2 分层纪律）：任何模块都不得绕过网关直接发交易，
 * 否则 nonce 管理、gas 配置、错误解码就会分散到各处，出问题无从排查。
 *
 * <p>当前实现：</p>
 * <ul>
 *   <li>{@link MockChainGateway}：本地模拟出块，用于阶段二业务主线联调，
 *       状态机 / Outbox / 回写逻辑全部真实；</li>
 *   <li>阶段三补充 {@code Web3jChainGateway}（读 {@code deployment.json} + ABI），
 *       切换只改 {@code app.chain.gateway-mode}，调度器与业务回写零改动。</li>
 * </ul>
 */
public interface ChainGateway {

    /**
     * 发送交易并等待回执（阻塞，内部轮询 receipt，超时 30 秒）。
     *
     * @param task 上链任务（payload 自包含，可直接重放）
     * @return 回执（交易哈希 + 区块高度）
     * @throws ChainCallException TRANSIENT=可重试 / PERMANENT=重试无意义
     */
    ChainCallResult send(ChainTask task);
}
