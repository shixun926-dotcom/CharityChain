package com.charitychain.user.controller;

import com.charitychain.audit.annotation.AuditLog;
import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.PageResult;
import com.charitychain.user.dto.ResetPasswordReq;
import com.charitychain.user.dto.SysUserCreateReq;
import com.charitychain.user.dto.SysUserQuery;
import com.charitychain.user.dto.SysUserVO;
import com.charitychain.user.dto.UserRoleReq;
import com.charitychain.user.dto.UserStatusReq;
import com.charitychain.user.service.SysUserService;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 系统账号治理接口（API-07~11）。
 *
 * <p>URL 前缀 {@code /api/sys/**} 由 SecurityConfig 限定 SYS_ADMIN 角色；
 * 「这条数据能不能操作」的第二层校验在 {@link SysUserService} 入口完成。</p>
 */
@RestController
@Validated
@RequestMapping("/api/sys/users")
public class SysUserController {

    private final SysUserService sysUserService;

    public SysUserController(SysUserService sysUserService) {
        this.sysUserService = sysUserService;
    }

    /** API-07 用户列表（分页，按角色/状态/关键词筛选）。 */
    @GetMapping
    public ApiResponse<PageResult<SysUserVO>> list(@Valid SysUserQuery query) {
        return ApiResponse.ok(sysUserService.list(query));
    }

    /** API-08 创建组织账号（角色固定 ORG，禁止提权）。 */
    @AuditLog(action = "USER_CREATE", resourceType = "USER")
    @PostMapping
    public ApiResponse<SysUserVO> createOrg(@Valid @RequestBody SysUserCreateReq req) {
        return ApiResponse.ok(sysUserService.createOrg(req));
    }

    /** API-09 启用/禁用账号。 */
    @AuditLog(action = "USER_STATUS_CHANGE", resourceType = "USER")
    @PatchMapping("/{id}/status")
    public ApiResponse<SysUserVO> changeStatus(@AuthenticationPrincipal LoginUser principal,
                                               @PathVariable Long id,
                                               @Valid @RequestBody UserStatusReq req) {
        return ApiResponse.ok(sysUserService.changeStatus(principal.userId(), id, req));
    }

    /** API-10 调整角色。 */
    @AuditLog(action = "USER_ROLE_CHANGE", resourceType = "USER")
    @PatchMapping("/{id}/role")
    public ApiResponse<SysUserVO> changeRole(@AuthenticationPrincipal LoginUser principal,
                                             @PathVariable Long id,
                                             @Valid @RequestBody UserRoleReq req) {
        return ApiResponse.ok(sysUserService.changeRole(principal.userId(), id, req));
    }

    /** API-11 重置密码（同时解锁账号）。 */
    @AuditLog(action = "USER_PASSWORD_RESET", resourceType = "USER")
    @PostMapping("/{id}/reset-password")
    public ApiResponse<Void> resetPassword(@AuthenticationPrincipal LoginUser principal,
                                           @PathVariable Long id,
                                           @Valid @RequestBody ResetPasswordReq req) {
        sysUserService.resetPassword(principal.userId(), id, req);
        return ApiResponse.ok();
    }
}
