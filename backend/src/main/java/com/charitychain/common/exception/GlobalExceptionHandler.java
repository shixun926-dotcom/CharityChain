package com.charitychain.common.exception;

import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.api.ValidationErrorData;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.List;

/**
 * 全局异常处理：把所有失败收敛成统一响应体（文档 7.2），并保证 HTTP 状态码正确（文档 7.3）。
 *
 * <p>三条纪律：
 * <ol>
 *   <li><b>不返回堆栈</b>：未预期异常一律 {@link ErrorCode#SYSTEM_BUSY}，细节只进日志。</li>
 *   <li><b>业务异常记 WARN，系统异常记 ERROR</b>：告警只看 ERROR，不被正常拒绝淹没。</li>
 *   <li><b>参数错误必须给出字段明细</b>：前端据此高亮表单，用户不用猜哪个字段错了。</li>
 * </ol>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 业务异常：可预期失败，按错误码映射状态与文案。 */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Object>> handleBizException(BizException ex, HttpServletRequest request) {
        ErrorCode errorCode = ex.getErrorCode();
        if (errorCode.getHttpStatus().is5xxServerError()) {
            log.error("业务异常(5xx) code={} path={} message={}",
                    errorCode.getCode(), request.getRequestURI(), ex.getMessage(), ex);
        } else {
            log.warn("业务异常 code={} path={} message={}",
                    errorCode.getCode(), request.getRequestURI(), ex.getMessage());
        }
        Object data = ex.hasFieldErrors() ? new ValidationErrorData(ex.getFieldErrors()) : null;
        return build(errorCode, ex.getMessage(), data);
    }

    /** {@code @RequestBody @Valid} 校验失败。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Object>> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        return validationFailure(ex.getBindingResult().getFieldErrors(),
                ex.getBindingResult().getGlobalErrors(), request);
    }

    /** 表单/查询对象绑定校验失败。 */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiResponse<Object>> handleBindException(BindException ex, HttpServletRequest request) {
        return validationFailure(ex.getBindingResult().getFieldErrors(),
                ex.getBindingResult().getGlobalErrors(), request);
    }

    /** 方法参数上的约束（{@code @RequestParam @Min(1)} 等）校验失败。 */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Object>> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        List<FieldErrorItem> items = new ArrayList<>();
        if (ex.getConstraintViolations() != null) {
            for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
                items.add(new FieldErrorItem(String.valueOf(violation.getPropertyPath()), violation.getMessage()));
            }
        }
        return validationFailure(items, request);
    }

    /** Spring 6.1+ 控制器方法参数校验失败（替代部分 ConstraintViolationException 场景）。 */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Object>> handleHandlerMethodValidation(
            HandlerMethodValidationException ex, HttpServletRequest request) {
        List<FieldErrorItem> items = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String field = result.getMethodParameter().getParameterName();
            result.getResolvableErrors().forEach(error ->
                    items.add(new FieldErrorItem(field == null ? "parameter" : field, error.getDefaultMessage())));
        });
        return validationFailure(items, request);
    }

    /** 缺少必填查询参数。 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Object>> handleMissingParameter(
            MissingServletRequestParameterException ex, HttpServletRequest request) {
        return validationFailure(List.of(new FieldErrorItem(ex.getParameterName(), "缺少必填参数")), request);
    }

    /** 缺少必填请求头（如捐赠接口的 {@code Idempotency-Key}）。 */
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiResponse<Object>> handleMissingHeader(
            MissingRequestHeaderException ex, HttpServletRequest request) {
        return validationFailure(List.of(new FieldErrorItem(ex.getHeaderName(), "缺少必填请求头")), request);
    }

    /** 缺少路径变量。 */
    @ExceptionHandler(MissingPathVariableException.class)
    public ResponseEntity<ApiResponse<Object>> handleMissingPathVariable(
            MissingPathVariableException ex, HttpServletRequest request) {
        return validationFailure(List.of(new FieldErrorItem(ex.getVariableName(), "缺少路径参数")), request);
    }

    /** 参数类型不匹配，如路径变量应为数字却传了字母。 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Object>> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String expected = ex.getRequiredType() == null ? "正确类型" : ex.getRequiredType().getSimpleName();
        log.warn("参数类型不匹配 path={} name={} value={} expected={}",
                request.getRequestURI(), ex.getName(), ex.getValue(), expected);
        return validationFailure(List.of(new FieldErrorItem(ex.getName(), "参数类型不正确，期望 " + expected)),
                request);
    }

    /** 请求体无法解析（JSON 语法错误、字段类型不符、时间格式错误）。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Object>> handleNotReadable(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        log.warn("请求体解析失败 path={} message={}", request.getRequestURI(), ex.getMessage());
        return build(ErrorCode.INVALID_REQUEST, ErrorCode.INVALID_REQUEST.getMessage(), null);
    }

    /** 请求方法不支持。 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Object>> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        log.warn("请求方法不支持 path={} method={}", request.getRequestURI(), ex.getMethod());
        return build(ErrorCode.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED.getMessage(), null);
    }

    /** 静态资源/路径不存在（Boot 3.2+ 默认抛此异常）。 */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Object>> handleNoResource(
            NoResourceFoundException ex, HttpServletRequest request) {
        log.warn("资源不存在 path={}", request.getRequestURI());
        return build(ErrorCode.RESOURCE_NOT_FOUND, ErrorCode.RESOURCE_NOT_FOUND.getMessage(), null);
    }

    /** 无匹配处理器（需开启 throw-exception-if-no-handler-found）。 */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ApiResponse<Object>> handleNoHandler(
            NoHandlerFoundException ex, HttpServletRequest request) {
        log.warn("无匹配处理器 path={}", request.getRequestURI());
        return build(ErrorCode.RESOURCE_NOT_FOUND, ErrorCode.RESOURCE_NOT_FOUND.getMessage(), null);
    }

    /** 上传文件超限。 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Object>> handleUploadTooLarge(
            MaxUploadSizeExceededException ex, HttpServletRequest request) {
        log.warn("上传文件超限 path={} message={}", request.getRequestURI(), ex.getMessage());
        return build(ErrorCode.FILE_TOO_LARGE, ErrorCode.FILE_TOO_LARGE.getMessage(), null);
    }

    /** 兜底：未预期异常。绝不把堆栈或原始异常信息返回给调用方。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("未预期异常 path={} type={}", request.getRequestURI(), ex.getClass().getName(), ex);
        return build(ErrorCode.SYSTEM_BUSY, ErrorCode.SYSTEM_BUSY.getMessage(), null);
    }

    // ------------------------------------------------------------------

    private ResponseEntity<ApiResponse<Object>> validationFailure(List<FieldError> fieldErrors,
                                                                  List<ObjectError> globalErrors,
                                                                  HttpServletRequest request) {
        List<FieldErrorItem> items = new ArrayList<>();
        for (FieldError error : fieldErrors) {
            items.add(new FieldErrorItem(error.getField(), error.getDefaultMessage()));
        }
        for (ObjectError error : globalErrors) {
            items.add(new FieldErrorItem("_global", error.getDefaultMessage()));
        }
        return validationFailure(items, request);
    }

    private ResponseEntity<ApiResponse<Object>> validationFailure(List<FieldErrorItem> items,
                                                                  HttpServletRequest request) {
        log.warn("参数校验失败 path={} fields={}", request.getRequestURI(),
                items.stream().map(FieldErrorItem::field).toList());
        ValidationErrorData data = new ValidationErrorData(items);
        return build(ErrorCode.PARAM_INVALID, ErrorCode.PARAM_INVALID.getMessage(), data);
    }

    private ResponseEntity<ApiResponse<Object>> build(ErrorCode errorCode, String message, Object data) {
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiResponse.of(errorCode, message, data));
    }
}
