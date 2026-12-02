package com.charitychain.auth;

import java.util.List;

/**
 * 登录用户主体，作为 Authentication 的 principal 贯穿请求链路。
 *
 * <p>Controller 用 {@code @AuthenticationPrincipal LoginUser user} 获取当前用户，
 * 再把 {@code userId} 传给 Service 做数据归属校验（文档 2.3 第二层）。</p>
 *
 * @param userId   用户 id（JWT sub）
 * @param username 登录名
 * @param nickname 昵称（可空）
 * @param roleCode 角色编码，如 {@code ORG}
 */
public record LoginUser(Long userId, String username, String nickname, String roleCode) {

    /** Spring Security 的角色前缀。 */
    public static final String ROLE_PREFIX = "ROLE_";

    /** 转为 hasRole 可用的 authority，如 {@code ROLE_ORG}。 */
    public String authority() {
        return ROLE_PREFIX + roleCode;
    }

    /** JWT 中的 roles claim 值。 */
    public List<String> roles() {
        return List.of(roleCode);
    }
}
