package com.charitychain.chain.dto;

/** 链上健康度（API-67）。字段对应设计文档 7.4.5 的运维视图。 */
public record ChainHealthVO(
        String gatewayMode,
        boolean schedulerEnabled,
        long pending,
        long sending,
        long retryWait,
        long success,
        long dead,
        long totalTasks,
        long successTxCount,
        double successRate
) {
}
