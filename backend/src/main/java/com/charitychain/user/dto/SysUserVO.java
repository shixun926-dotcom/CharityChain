package com.charitychain.user.dto;

import com.charitychain.user.entity.SysUser;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * 系统管理用户视图（API-07/08/09/10）。
 *
 * <p>与 {@code UserVO} 的区别：管理端需要看到状态、角色、登录失败次数等治理信息，
 * 但<b>绝不</b>暴露 {@code passwordHash}。时间以 UTC 字符串输出，与数据库存储口径一致。</p>
 */
public record SysUserVO(
        Long id,
        String username,
        String nickname,
        String email,
        String roleCode,
        String orgName,
        String orgLicense,
        String orgIntro,
        Integer status,
        Integer loginFailCnt,
        String lastLoginAt,
        String lockedUntil
) {

    public static SysUserVO of(SysUser user) {
        return new SysUserVO(
                user.getId(), user.getUsername(), user.getNickname(), user.getEmail(),
                user.getRoleCode(), user.getOrgName(), user.getOrgLicense(), user.getOrgIntro(),
                user.getStatus(), user.getLoginFailCnt(),
                iso(user.getLastLoginAt()), iso(user.getLockedUntil()));
    }

    private static String iso(LocalDateTime time) {
        // 固定秒位，避免 Java 省略 :00 造成的前端解析歧义（与链模块 VO 口径一致）
        return time == null ? null : time.atOffset(ZoneOffset.UTC)
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'"));
    }
}
