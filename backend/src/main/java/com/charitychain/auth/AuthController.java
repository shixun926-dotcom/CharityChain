package com.charitychain.auth;

import com.charitychain.auth.dto.ChangePasswordReq;
import com.charitychain.auth.dto.LoginReq;
import com.charitychain.auth.dto.LoginVO;
import com.charitychain.auth.dto.RegisterReq;
import com.charitychain.auth.dto.UserVO;
import com.charitychain.audit.annotation.AuditLog;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.exception.BizException;
import com.charitychain.common.ratelimit.RateLimitProperties;
import com.charitychain.common.ratelimit.SlidingWindowRateLimiter;
import com.charitychain.common.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口（API-01~04）。Controller 只做参数绑定与响应组装，业务规则在 {@link AuthService}。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final AuthService authService;

    private final SlidingWindowRateLimiter rateLimiter;

    private final RateLimitProperties rateLimitProperties;

    public AuthController(AuthService authService, SlidingWindowRateLimiter rateLimiter,
                          RateLimitProperties rateLimitProperties) {
        this.authService = authService;
        this.rateLimiter = rateLimiter;
        this.rateLimitProperties = rateLimitProperties;
    }

    /**
     * API-01 注册（仅普通用户）。
     *
     * <p>限流在业务之前：同 IP 每小时最多 {@code app.rate-limit.register-per-hour} 次
     * （文档 3.1），防止脚本批量注册。放在 Controller 而不是过滤器里，
     * 是因为这里能拿到「注册」这个语义，便于按接口分别设阈值。</p>
     */
    @AuditLog(action = "USER_REGISTER", resourceType = "USER")
    @PostMapping("/register")
    public ApiResponse<UserVO> register(@Valid @RequestBody RegisterReq req,
                                        HttpServletRequest request) {
        String ip = ClientIpResolver.resolve(request, rateLimitProperties.isTrustForwardedFor());
        if (!rateLimiter.tryAcquire("register:" + ip)) {
            log.warn("register rate limited ip={} limit={}/{}min", ip,
                    rateLimitProperties.getRegisterPerHour(), rateLimitProperties.getWindowMinutes());
            throw new BizException(ErrorCode.TOO_MANY_REQUESTS,
                    "注册过于频繁，请稍后再试（同一 IP 每小时最多 "
                            + rateLimitProperties.getRegisterPerHour() + " 次）");
        }
        return ApiResponse.ok(authService.register(req));
    }

    /** API-02 登录，返回 JWT（2 小时有效）。 */
    @AuditLog(action = "USER_LOGIN", resourceType = "USER")
    @PostMapping("/login")
    public ApiResponse<LoginVO> login(@Valid @RequestBody LoginReq req) {
        return ApiResponse.ok(authService.login(req));
    }

    /** API-03 当前用户信息 + 权限点。 */
    @GetMapping("/me")
    public ApiResponse<UserVO> me(@AuthenticationPrincipal LoginUser principal) {
        return ApiResponse.ok(authService.me(principal));
    }

    /** API-04 修改密码。 */
    @AuditLog(action = "USER_PASSWORD_CHANGE", resourceType = "USER")
    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal LoginUser principal,
                                            @Valid @RequestBody ChangePasswordReq req) {
        authService.changePassword(principal, req);
        return ApiResponse.ok();
    }
}
