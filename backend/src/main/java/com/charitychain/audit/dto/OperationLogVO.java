package com.charitychain.audit.dto;

import com.charitychain.audit.entity.OperationLog;
import com.charitychain.common.constant.CommonConstants;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * 操作日志视图（API-76）。
 *
 * <p>时间输出为东八区带偏移的 ISO-8601；库里存的是 UTC（文档 0.2）。</p>
 */
public record OperationLogVO(
        Long id,
        Long userId,
        String username,
        String roleCode,
        String action,
        String resourceType,
        Long resourceId,
        String httpMethod,
        String path,
        String requestId,
        String ip,
        Boolean success,
        String errorCode,
        String detail,
        Integer costMs,
        String createdAt
) {

    public static OperationLogVO of(OperationLog log) {
        return new OperationLogVO(
                log.getId(), log.getUserId(), log.getUsername(), log.getRoleCode(),
                log.getAction(), log.getResourceType(), log.getResourceId(),
                log.getHttpMethod(), log.getPath(), log.getRequestId(), log.getIp(),
                log.getSuccess() != null && log.getSuccess() == 1,
                log.getErrorCode(), log.getDetail(), log.getCostMs(),
                iso(log.getCreatedAt()));
    }

    private static String iso(LocalDateTime time) {
        return time == null ? null
                : time.atOffset(ZoneOffset.UTC)
                        .withOffsetSameInstant(CommonConstants.BIZ_ZONE.getRules()
                                .getOffset(time.atOffset(ZoneOffset.UTC).toInstant()))
                        .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }
}
