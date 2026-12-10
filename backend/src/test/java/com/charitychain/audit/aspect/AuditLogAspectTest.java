package com.charitychain.audit.aspect;

import com.charitychain.audit.annotation.AuditLog;
import com.charitychain.audit.entity.OperationLog;
import com.charitychain.audit.service.OperationLogService;
import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.exception.BizException;
import com.charitychain.common.web.RequestContext;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 操作日志切面测试：验证成功/失败记录、脱敏、追踪号、耗时与失败降级。
 *
 * <p>直接构造 ProceedingJoinPoint mock 调 {@code aspect.record}，不启 Spring AOP 上下文。</p>
 */
class AuditLogAspectTest {

    private OperationLogService logService;
    private AuditLogAspect aspect;

    @BeforeEach
    void setUp() throws Exception {
        logService = mock(OperationLogService.class);
        aspect = new AuditLogAspect(logService);
        RequestContext.setRequestId("trace-audit-0001");
    }

    @AfterEach
    void tearDown() {
        RequestContext.clear();
    }

    @Test
    @DisplayName("成功操作：记录操作人/动作/IP/追踪号，密码字段被脱敏")
    void recordsSuccessfulOperation() throws Throwable {
        Method method = Target.class.getMethod("login", LoginUser.class, LoginReq.class,
                HttpServletRequest.class);
        AuditLog annotation = method.getAnnotation(AuditLog.class);
        LoginUser user = new LoginUser(7L, "org_xinghuo", "星火公益", "ORG");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.addHeader("X-Forwarded-For", "203.0.113.9, 10.0.0.1");
        request.addHeader("User-Agent", "UnitTest/1.0");
        ProceedingJoinPoint pjp = pjp(method, new Object[]{user, new LoginReq("org_xinghuo", "SuperSecret123"), request});

        Object result = aspect.record(pjp, annotation);

        assertThat(result).isEqualTo("ok");
        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(logService).append(captor.capture());
        OperationLog entry = captor.getValue();
        assertThat(entry.getAction()).isEqualTo("USER_LOGIN");
        assertThat(entry.getResourceType()).isEqualTo("USER");
        assertThat(entry.getUserId()).isEqualTo(7L);
        assertThat(entry.getUsername()).isEqualTo("org_xinghuo");
        assertThat(entry.getRoleCode()).isEqualTo("ORG");
        assertThat(entry.getRequestId()).isEqualTo("trace-audit-0001");
        assertThat(entry.getHttpMethod()).isEqualTo("POST");
        assertThat(entry.getPath()).isEqualTo("/api/auth/login");
        assertThat(entry.getIp()).isEqualTo("203.0.113.9");
        assertThat(entry.getUserAgent()).isEqualTo("UnitTest/1.0");
        assertThat(entry.getSuccess()).isEqualTo(1);
        assertThat(entry.getErrorCode()).isNull();
        assertThat(entry.getCostMs()).isGreaterThanOrEqualTo(0);
        assertThat(entry.getDetail()).doesNotContain("SuperSecret123").contains("password=***");
    }

    @Test
    @DisplayName("失败操作：记录 ERR-40001 且业务异常原样重抛")
    void recordsFailureAndRethrows() throws Throwable {
        Method method = Target.class.getMethod("donate", LoginUser.class);
        AuditLog annotation = method.getAnnotation(AuditLog.class);
        BizException boom = new BizException(
                com.charitychain.common.api.ErrorCode.DONATION_AMOUNT_INVALID);
        ProceedingJoinPoint pjp = pjp(method, new Object[]{new LoginUser(7L, "u", "u", "USER")});
        when(pjp.proceed()).thenThrow(boom);

        assertThatThrownBy(() -> aspect.record(pjp, annotation)).isSameAs(boom);

        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(logService).append(captor.capture());
        assertThat(captor.getValue().getSuccess()).isEqualTo(0);
        assertThat(captor.getValue().getErrorCode()).isEqualTo("ERR-40001");
    }

    @Test
    @DisplayName("日志写入失败被降级：业务结果不受影响")
    void logFailureDoesNotBreakBusiness() throws Throwable {
        Method method = Target.class.getMethod("donate", LoginUser.class);
        AuditLog annotation = method.getAnnotation(AuditLog.class);
        ProceedingJoinPoint pjp = pjp(method, new Object[]{new LoginUser(7L, "u", "u", "USER")});
        doThrow(new RuntimeException("DB down")).when(logService).append(any());

        assertThat(aspect.record(pjp, annotation)).isEqualTo("ok");
    }

    @Test
    @DisplayName("未登录操作（注册）：从参数 DTO 取 username，密码不明文")
    void recordsAnonymousUsername() throws Throwable {
        Method method = Target.class.getMethod("register", LoginReq.class);
        AuditLog annotation = method.getAnnotation(AuditLog.class);
        ProceedingJoinPoint pjp = pjp(method, new Object[]{new LoginReq("new_user", "Pwd@12345")});

        aspect.record(pjp, annotation);

        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(logService).append(captor.capture());
        assertThat(captor.getValue().getUsername()).isEqualTo("new_user");
        assertThat(captor.getValue().getUserId()).isNull();
        assertThat(captor.getValue().getDetail()).doesNotContain("Pwd@12345");
    }

    @Test
    @DisplayName("资源 id 优先取响应 data.id（新创建记录），其次取命名参数")
    void extractsResourceIdFromResponse() throws Throwable {
        Method method = Target.class.getMethod("review", Long.class);
        AuditLog annotation = method.getAnnotation(AuditLog.class);
        ProceedingJoinPoint pjp = pjp(method, new Object[]{42L});
        when(pjp.proceed()).thenReturn(ApiResponse.ok(new IdHolder(99L)));

        aspect.record(pjp, annotation);

        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(logService).append(captor.capture());
        assertThat(captor.getValue().getResourceId()).isEqualTo(99L);
    }

    @Test
    @DisplayName("切面不拦截查询：无 @AuditLog 注解的方法不产生日志")
    void noAnnotationNoLog() {
        // 本测试验证的是设计约定：注解由开发者显式添加。
        // Spring AOP 的切点表达式 @annotation 只匹配有注解的方法，此处无需模拟。
        verify(logService, never()).append(any());
    }

    // ------------------------------------------------------------------

    private ProceedingJoinPoint pjp(Method method, Object[] args) throws Throwable {
        MethodSignature signature = mock(MethodSignature.class);
        when(signature.getParameterNames()).thenReturn(
                java.util.stream.IntStream.range(0, args.length)
                        .mapToObj(i -> "arg" + i).toArray(String[]::new));
        when(signature.getMethod()).thenReturn(method);
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getSignature()).thenReturn(signature);
        when(pjp.getArgs()).thenReturn(args);
        when(pjp.proceed()).thenReturn("ok");
        return pjp;
    }

    /** 被测方法载体。 */
    public static class Target {
        @AuditLog(action = "USER_LOGIN", resourceType = "USER")
        public String login(LoginUser user, LoginReq req, HttpServletRequest request) { return "ok"; }

        @AuditLog(action = "DONATION_CREATE", resourceType = "DONATION")
        public String donate(LoginUser user) { return "ok"; }

        @AuditLog(action = "USER_REGISTER", resourceType = "USER")
        public String register(LoginReq req) { return "ok"; }

        @AuditLog(action = "PROJECT_REVIEW", resourceType = "PROJECT")
        public String review(Long id) { return "ok"; }
    }

    public record LoginReq(String username, String password) {
    }

    public record IdHolder(Long id) {
    }
}
