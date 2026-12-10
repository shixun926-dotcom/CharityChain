package com.charitychain.audit.aspect;

import com.charitychain.audit.annotation.AuditLog;
import com.charitychain.audit.entity.OperationLog;
import com.charitychain.audit.service.OperationLogService;
import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.constant.CommonConstants;
import com.charitychain.common.exception.BizException;
import com.charitychain.common.web.RequestContext;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 操作日志切面（F-SY-03，文档 10.3）。
 *
 * <p>四条纪律：</p>
 * <ol>
 *   <li><b>只拦 {@link AuditLog} 标注的写操作</b>——查询接口一律不记；</li>
 *   <li><b>参数摘要脱敏</b>——密码/令牌/私钥字段永不明文入库，复杂对象只取简单字段；</li>
 *   <li><b>业务异常原样重抛</b>——切面绝不能吞掉业务失败；</li>
 *   <li><b>日志写入失败不影响业务</b>——审计降级记 ERROR，但用户操作照常完成。</li>
 * </ol>
 */
@Aspect
@Component
public class AuditLogAspect {

    private static final Logger log = LoggerFactory.getLogger(AuditLogAspect.class);

    /** 内置敏感词：大小写不敏感、子串匹配。 */
    private static final Set<String> SENSITIVE_WORDS = Set.of(
            "password", "passwd", "pwd", "secret", "token", "credential",
            "privatekey", "authorization", "cookie", "idcard", "phone", "mobile");

    private static final int MAX_DETAIL_LENGTH = 2000;
    private static final int MAX_FIELD_LENGTH = 120;

    private final OperationLogService logService;

    public AuditLogAspect(OperationLogService logService) {
        this.logService = logService;
    }

    @Around("@annotation(auditLog)")
    public Object record(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        long start = System.currentTimeMillis();
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Object[] args = joinPoint.getArgs();

        OperationLog entry = new OperationLog();
        entry.setAction(auditLog.action());
        entry.setResourceType(auditLog.resourceType());
        entry.setRequestId(RequestContext.getRequestId());
        entry.setSuccess(1);
        fillPrincipal(entry, args);
        fillRequest(entry, args);
        entry.setDetail(describeParams(signature.getParameterNames(), args,
                new HashSet<>(Arrays.asList(auditLog.sensitiveParams()))));

        Object result = null;
        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable ex) {
            entry.setSuccess(0);
            entry.setErrorCode(ex instanceof BizException biz
                    ? biz.getErrorCode().getCode() : ErrorCode.SYSTEM_BUSY.getCode());
            throw ex;                      // 业务异常必须原样抛给全局处理器
        } finally {
            entry.setCostMs((int) Math.min(System.currentTimeMillis() - start, Integer.MAX_VALUE));
            if (entry.getResourceId() == null) {
                entry.setResourceId(extractResourceId(result, signature.getParameterNames(), args));
            }
            // 审计失败绝不能影响业务：日志写不进去只告警，不改变调用结果
            try {
                logService.append(entry);
            } catch (Exception ex) {
                log.error("操作日志写入失败 action={} requestId={} error={}",
                        entry.getAction(), entry.getRequestId(), ex.getMessage(), ex);
            }
        }
    }

    // ------------------------------------------------------------------

    /** 从方法参数里的 LoginUser 取身份；登录接口没有 principal，从参数 DTO 的 username 取。 */
    private void fillPrincipal(OperationLog entry, Object[] args) {
        for (Object arg : args) {
            if (arg instanceof LoginUser user) {
                entry.setUserId(user.userId());
                entry.setUsername(user.username());
                entry.setRoleCode(user.roleCode());
                return;
            }
        }
        for (Object arg : args) {
            if (arg != null && !isSimple(arg) && !(arg instanceof MultipartFile)) {
                Object username = readField(arg, "username");
                if (username != null) {
                    entry.setUsername(truncate(String.valueOf(username), 50));
                    return;
                }
            }
        }
    }

    private void fillRequest(OperationLog entry, Object[] args) {
        HttpServletRequest request = null;
        for (Object arg : args) {
            if (arg instanceof HttpServletRequest http) {
                request = http;
                break;
            }
        }
        if (request == null) {
            return;
        }
        entry.setHttpMethod(truncate(request.getMethod(), 10));
        entry.setPath(truncate(request.getRequestURI(), 300));
        entry.setIp(truncate(clientIp(request), 45));
        String ua = request.getHeader("User-Agent");
        if (ua != null) {
            entry.setUserAgent(truncate(ua, 300));
        }
    }

    /**
     * 客户端 IP：优先 X-Forwarded-For 首段，其次 X-Real-IP，最后 remoteAddr。
     *
     * <p>注意 XFF 是客户端可伪造的；这里如实记录请求声明值（伪造本身也是审计线索）。
     * 若生产部署在可信反向代理后，应配置只接受来自代理的 XFF。</p>
     */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String real = request.getHeader("X-Real-IP");
        return real != null && !real.isBlank() ? real.trim() : request.getRemoteAddr();
    }

    /**
     * 参数摘要：只对简单类型与 DTO 的简单字段取值，敏感字段打码。
     * 文件、Request/Response 等复杂对象跳过——既不入库大对象，也不泄露路径。
     */
    private String describeParams(String[] names, Object[] args, Set<String> extraSensitive) {
        StringBuilder sb = new StringBuilder(256);
        for (int i = 0; i < args.length && i < names.length; i++) {
            String name = names[i];
            Object arg = args[i];
            if (arg == null || arg instanceof HttpServletRequest || arg instanceof jakarta.servlet.http.HttpServletResponse) {
                continue;
            }
            if (isSensitive(name, extraSensitive)) {
                append(sb, name + "=***");
                continue;
            }
            if (arg instanceof LoginUser user) {
                append(sb, "userId=" + user.userId());
                continue;
            }
            if (arg instanceof MultipartFile file) {
                append(sb, name + "=<file:" + file.getSize() + "B>");
                continue;
            }
            if (isSimple(arg)) {
                append(sb, name + "=" + truncate(String.valueOf(arg), MAX_FIELD_LENGTH));
                continue;
            }
            append(sb, name + "={" + describeBean(arg, extraSensitive) + "}");
        }
        return truncate(sb.toString(), MAX_DETAIL_LENGTH);
    }

    private String describeBean(Object bean, Set<String> extraSensitive) {
        StringBuilder sb = new StringBuilder(200);
        for (Field field : bean.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || Modifier.isTransient(field.getModifiers())) {
                continue;
            }
            String name = field.getName();
            if (isSensitive(name, extraSensitive)) {
                append(sb, name + "=***");
                continue;
            }
            try {
                field.setAccessible(true);
                Object value = field.get(bean);
                if (value != null && isSimple(value)) {
                    append(sb, name + "=" + truncate(String.valueOf(value), MAX_FIELD_LENGTH));
                }
            } catch (IllegalAccessException ex) {
                // 反射失败不影响审计主流程，跳过该字段
                log.debug("读取日志字段失败 field={}", name);
            }
        }
        return sb.toString();
    }

    /**
     * 资源 id 优先取参数中明确命名为 id / *Id 的正数 Long，其次取响应 data 里的 id。
     *
     * <p>不能见 Long 就当资源 id——{@code userId}、{@code bizId} 都是 Long 但语义不同，
     * 记错会让审计按资源检索时串号。</p>
     */
    private Long extractResourceId(Object result, String[] names, Object[] args) {
        for (int i = 0; i < args.length && i < names.length; i++) {
            String name = names[i] == null ? "" : names[i].toLowerCase(Locale.ROOT);
            Object arg = args[i];
            if (arg instanceof Long value && value > 0 && isResourceIdParam(name)) {
                return value;
            }
        }
        if (result instanceof com.charitychain.common.api.ApiResponse<?> response) {
            Object data = response.getData();
            if (data != null) {
                Object id = readField(data, "id");
                if (id instanceof Number number) {
                    return number.longValue();
                }
            }
        }
        return null;
    }

    private boolean isResourceIdParam(String name) {
        return name.equals("id") || (name.endsWith("id")
                && !name.equals("userid") && !name.equals("bizid") && !name.equals("operatorid"));
    }

    private Object readField(Object bean, String fieldName) {
        try {
            Field field = bean.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return field.get(bean);
        } catch (NoSuchFieldException | IllegalAccessException ex) {
            return null;
        }
    }

    private boolean isSensitive(String name, Set<String> extraSensitive) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (extraSensitive.stream().anyMatch(s -> lower.contains(s.toLowerCase(Locale.ROOT)))) {
            return true;
        }
        return SENSITIVE_WORDS.stream().anyMatch(lower::contains);
    }

    private boolean isSimple(Object value) {
        return value instanceof CharSequence || value instanceof Number
                || value instanceof Boolean || value instanceof Character
                || value instanceof Enum<?> || value instanceof java.time.temporal.Temporal;
    }

    private void append(StringBuilder sb, String part) {
        if (sb.length() > 0) {
            sb.append(", ");
        }
        sb.append(part);
    }

    private String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max) + "...";
    }
}
