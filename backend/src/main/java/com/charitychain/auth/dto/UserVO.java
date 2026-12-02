package com.charitychain.auth.dto;

import com.charitychain.user.entity.SysUser;

import java.util.List;

/**
 * 用户信息视图。字段命名与前端 Mock 对齐（{@code roleCode/orgName/...}），
 * 切换真实后端时前端用户信息渲染零改动。
 *
 * <p>绝不包含 {@code passwordHash / loginFailCnt / lockedUntil} 等敏感字段。</p>
 */
public record UserVO(
        Long id,
        String username,
        String nickname,
        String email,
        String roleCode,
        String orgName,
        String orgLicense,
        String orgIntro,
        Integer status,
        List<String> permissions
) {

    public static UserVO of(SysUser user, List<String> permissions) {
        return new UserVO(user.getId(), user.getUsername(), user.getNickname(), user.getEmail(),
                user.getRoleCode(), user.getOrgName(), user.getOrgLicense(), user.getOrgIntro(),
                user.getStatus(), permissions == null ? List.of() : permissions);
    }
}
