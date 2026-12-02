package com.charitychain.common.api;

import com.charitychain.common.constant.CommonConstants;
import com.charitychain.common.web.RequestContext;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * 统一响应体，字段与设计文档 7.2 一致。
 *
 * <pre>
 * {
 *   "code": "0",
 *   "message": "ok",
 *   "data": {},
 *   "requestId": "9f3a7c21-...",
 *   "timestamp": "2026-12-02T12:31:12+08:00"
 * }
 * </pre>
 *
 * <p><b>为什么成功也用字符串 {@code "0"}</b>：前端用 {@code code === "0"} 判断时
 * 不会踩 {@code 0 == false} 的坑，也不会因 JSON 大整数精度出错（文档 7.2）。</p>
 *
 * <p>类的 {@code @JsonInclude(ALWAYS)} 是刻意的：即使 {@code data} 为 {@code null}
 * 也要输出该字段，保证成功/失败响应结构一致，前端不必写字段存在性判断。</p>
 *
 * @param <T> 业务数据类型
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public class ApiResponse<T> {

    /** 成功码。 */
    public static final String SUCCESS_CODE = "0";

    /** 成功提示。 */
    public static final String SUCCESS_MESSAGE = "ok";

    private final String code;

    private final String message;

    private final T data;

    private final String requestId;

    private final OffsetDateTime timestamp;

    public ApiResponse(String code, String message, T data, String requestId, OffsetDateTime timestamp) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.requestId = requestId;
        this.timestamp = timestamp;
    }

    /** 成功，无数据。 */
    public static <T> ApiResponse<T> ok() {
        return ok(null);
    }

    /** 成功，携带业务数据。 */
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(SUCCESS_CODE, SUCCESS_MESSAGE, data,
                RequestContext.getRequestId(), now());
    }

    /** 失败，使用错误码默认文案。 */
    public static <T> ApiResponse<T> of(ErrorCode errorCode) {
        return of(errorCode, errorCode.getMessage(), null);
    }

    /** 失败，覆盖文案（用于补充具体原因，如「可用余额不足，当前 ¥18,000.00」）。 */
    public static <T> ApiResponse<T> of(ErrorCode errorCode, String message) {
        return of(errorCode, message, null);
    }

    /** 失败，携带补充信息（如 {@code fieldErrors}）。 */
    public static <T> ApiResponse<T> of(ErrorCode errorCode, String message, T data) {
        Objects.requireNonNull(errorCode, "errorCode 不能为空");
        return new ApiResponse<>(errorCode.getCode(),
                message == null ? errorCode.getMessage() : message,
                data, RequestContext.getRequestId(), now());
    }

    /** 统一使用业务时区，避免部署在 UTC 机器上响应时间偏移。 */
    private static OffsetDateTime now() {
        return OffsetDateTime.now(CommonConstants.BIZ_ZONE);
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }

    public String getRequestId() {
        return requestId;
    }

    public OffsetDateTime getTimestamp() {
        return timestamp;
    }

    /** 是否成功。仅供服务端判断，不参与序列化（否则响应体会多出 success 字段）。 */
    @JsonIgnore
    public boolean isSuccess() {
        return SUCCESS_CODE.equals(code);
    }
}
