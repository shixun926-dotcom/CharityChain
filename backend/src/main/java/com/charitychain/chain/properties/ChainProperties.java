package com.charitychain.chain.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 上链调度配置（application.yml → app.chain）。
 *
 * @param schedulerEnabled      调度器总开关；关闭时任务停在 PENDING，业务不阻塞
 * @param gatewayMode           mock（本地模拟出块，阶段二）/ web3j（真实合约调用，阶段三）
 * @param maxRetry              最大重试次数（文档 4.5.5，超过置 DEAD）
 * @param sendingTimeoutSeconds SENDING 状态超时回收阈值（文档 4.5.6）
 * @param dispatchBatchSize     每轮扫描最多取多少个任务
 */
@ConfigurationProperties(prefix = "app.chain")
public record ChainProperties(boolean schedulerEnabled, String gatewayMode,
                              int maxRetry, int sendingTimeoutSeconds, int dispatchBatchSize) {

    /** 网关模式：本地模拟出块。 */
    public static final String MODE_MOCK = "mock";

    /** 网关模式：真实 Web3j 调用（阶段三）。 */
    public static final String MODE_WEB3J = "web3j";

    public ChainProperties {
        if (maxRetry <= 0) {
            maxRetry = 5;
        }
        if (sendingTimeoutSeconds <= 0) {
            sendingTimeoutSeconds = 300;
        }
        if (dispatchBatchSize <= 0) {
            dispatchBatchSize = 50;
        }
    }
}
