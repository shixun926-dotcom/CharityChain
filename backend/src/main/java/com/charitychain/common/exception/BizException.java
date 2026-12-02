package com.charitychain.common.exception;

import com.charitychain.common.api.ErrorCode;

import java.util.List;

/**
 * 业务异常：可预期的失败（余额不足、状态机拒绝、权限不足等）。
 *
 * <p>与「未预期异常」的区别决定了两者的处理方式：
 * 业务异常按 {@link ErrorCode} 映射 HTTP 状态并返回中文文案，日志只记 WARN；
 * 未预期异常统一收敛为 {@link ErrorCode#SYSTEM_BUSY}，日志记 ERROR 并保留堆栈。
 * 这样告警只看 ERROR 即可，不会被正常业务拒绝淹没。</p>
 *
 * <p>异常本身不序列化给前端，前端拿到的始终是 {@code ApiResponse}。</p>
 */
public class BizException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ErrorCode errorCode;

    private final transient List<FieldErrorItem> fieldErrors;

    public BizException(ErrorCode errorCode) {
        this(errorCode, errorCode == null ? null : errorCode.getMessage(), List.of(), null);
    }

    public BizException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of(), null);
    }

    public BizException(ErrorCode errorCode, String message, List<FieldErrorItem> fieldErrors) {
        this(errorCode, message, fieldErrors, null);
    }

    public BizException(ErrorCode errorCode, String message, Throwable cause) {
        this(errorCode, message, List.of(), cause);
    }

    private BizException(ErrorCode errorCode, String message, List<FieldErrorItem> fieldErrors, Throwable cause) {
        super(message, cause);
        if (errorCode == null) {
            throw new IllegalArgumentException("errorCode 不能为空");
        }
        this.errorCode = errorCode;
        this.fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    /**
     * 构造参数校验类异常（{@link ErrorCode#PARAM_INVALID}），携带单个字段明细。
     *
     * @param field   字段名
     * @param message 失败原因
     */
    public static BizException param(String field, String message) {
        return new BizException(ErrorCode.PARAM_INVALID, ErrorCode.PARAM_INVALID.getMessage(),
                List.of(new FieldErrorItem(field, message)));
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public List<FieldErrorItem> getFieldErrors() {
        return fieldErrors;
    }

    public boolean hasFieldErrors() {
        return !fieldErrors.isEmpty();
    }
}
