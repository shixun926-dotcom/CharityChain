package com.charitychain.audit.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.OffsetDateTime;

/**
 * API-76 操作日志查询参数。
 *
 * <p>时间统一用带时区的 ISO-8601（文档 7.1），在 Service 内转 UTC 后与库里的
 * DATETIME 比较——不在 SQL 里做时区转换，避免依赖 MySQL 时区表。</p>
 */
public record OperationLogQuery(

        @Min(value = 1, message = "页码从 1 开始")
        Integer page,

        @Min(value = 1, message = "每页至少 1 条")
        @Max(value = 100, message = "每页最多 100 条")
        Integer size,

        /** 动作精确筛选，如 DONATION_CREATE。 */
        String action,

        /** 用户 id 精确筛选。 */
        Long userId,

        /** 用户名/操作人模糊搜索。 */
        String username,

        /** true=只看成功，false=只看失败，空=全部。 */
        Boolean success,

        /** 起始时间（含），ISO-8601 带时区。 */
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        OffsetDateTime startAt,

        /** 结束时间（含），ISO-8601 带时区。 */
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        OffsetDateTime endAt
) {

    public int pageOr(int def) {
        return page == null ? def : page;
    }

    public int sizeOr(int def) {
        return size == null ? def : size;
    }
}
