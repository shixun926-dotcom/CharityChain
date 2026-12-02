package com.charitychain.common.constant;

import java.time.ZoneId;

/**
 * 全局常量。
 *
 * <p>这里的每个值都对应设计文档中的一条约定，改动前请先确认文档：
 * <ul>
 *   <li>{@link #BIZ_ZONE}：文档 8.4「序列化用东八区，数据库存 UTC」</li>
 *   <li>{@link #ISO_OFFSET_DATE_TIME}：文档 7.1 时间格式</li>
 *   <li>{@link #DEFAULT_PAGE_SIZE} / {@link #MAX_PAGE_SIZE}：文档 7.1 分页约定</li>
 *   <li>{@link #HEADER_REQUEST_ID}：文档 7.1 追踪约定</li>
 * </ul>
 */
public final class CommonConstants {

    /** 请求追踪号请求头，同时回写到响应头（文档 7.1）。 */
    public static final String HEADER_REQUEST_ID = "X-Request-Id";

    /** 幂等键请求头（文档 7.1，捐赠接口必带）。 */
    public static final String HEADER_IDEMPOTENCY_KEY = "Idempotency-Key";

    /** 日志 MDC 中存放 requestId 的键。 */
    public static final String MDC_REQUEST_ID = "requestId";

    /** 业务时区：展示与序列化统一使用东八区，数据库存 UTC。 */
    public static final ZoneId BIZ_ZONE = ZoneId.of("Asia/Shanghai");

    /** 响应时间格式，如 {@code 2026-12-02T12:31:12+08:00}。 */
    public static final String ISO_OFFSET_DATE_TIME = "yyyy-MM-dd'T'HH:mm:ssXXX";

    /** 分页默认页码（从 1 开始）。 */
    public static final int DEFAULT_PAGE = 1;

    /** 分页默认每页条数。 */
    public static final int DEFAULT_PAGE_SIZE = 10;

    /** 分页每页最大条数，超出由参数校验拒绝。 */
    public static final int MAX_PAGE_SIZE = 100;

    private CommonConstants() {
    }
}
