package com.charitychain.auth;

import com.charitychain.auth.dto.ChangePasswordReq;
import com.charitychain.auth.dto.LoginReq;
import com.charitychain.auth.dto.LoginVO;
import com.charitychain.auth.dto.RegisterReq;
import com.charitychain.auth.dto.UserVO;
import com.charitychain.common.api.ApiResponse;
import jakarta.validation.Valid;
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

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** API-01 注册（仅普通用户）。 */
    @PostMapping("/register")
    public ApiResponse<UserVO> register(@Valid @RequestBody RegisterReq req) {
        return ApiResponse.ok(authService.register(req));
    }

    /** API-02 登录，返回 JWT（2 小时有效）。 */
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
    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal LoginUser principal,
                                            @Valid @RequestBody ChangePasswordReq req) {
        authService.changePassword(principal, req);
        return ApiResponse.ok();
    }
}
