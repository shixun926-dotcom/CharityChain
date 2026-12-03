package com.charitychain.chain.dto;

import com.charitychain.chain.entity.ChainTask;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** 上链任务视图（API-65 系统管理端任务列表）。 */
public record ChainTaskVO(
        String taskNo,
        String bizType,
        String bizNo,
        String recordKey,
        String status,
        Integer retryCount,
        String nextRetryAt,
        String lastError,
        String lastTxHash
) {

    public static ChainTaskVO of(ChainTask task) {
        return new ChainTaskVO(
                task.getTaskNo(), task.getBizType(), task.getBizNo(), task.getRecordKey(),
                task.getStatus(), task.getRetryCount(), iso(task.getNextRetryAt()),
                task.getLastError(), task.getLastTxHash());
    }

    private static String iso(LocalDateTime time) {
        return time == null ? null : time.atOffset(ZoneOffset.UTC)
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'"));
    }
}
