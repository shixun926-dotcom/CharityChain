package com.charitychain.common.constant;

import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.exception.BizException;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 用户角色（文档 2.1 / sys_role 字典）。MVP 为单角色模型。
 *
 * <p>系统管理接口调整角色时必须校验白名单——直接把外部字符串写进
 * {@code role_code} 会破坏外键约束，或更糟：写入一个不存在于字典、却恰好
 * 能命中某段权限判断的角色。所有角色输入统一走 {@link #from(String)}。</p>
 */
public enum UserRole {

    USER,
    ORG,
    PLATFORM_ADMIN,
    SYS_ADMIN;

    /** 全部合法角色编码，供列表筛选的白名单校验使用。 */
    public static final Set<String> ALL_CODES = Arrays.stream(values())
            .map(Enum::name).collect(java.util.stream.Collectors.toUnmodifiableSet());

    /** 可用于「创建」的角色：仅普通用户与组织，管理员账号禁止通过接口创建。 */
    public static final List<String> CREATABLE_CODES = List.of(USER.name(), ORG.name());

    /**
     * 解析并校验角色输入：大小写不敏感，非法值按 {@code ERR-20010} 拒绝。
     */
    public static UserRole from(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BizException(ErrorCode.ROLE_INVALID, "角色不能为空");
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.ROLE_INVALID,
                    "角色必须是 USER/ORG/PLATFORM_ADMIN/SYS_ADMIN 之一");
        }
    }

    /**
     * 创建账号时的角色校验：拒绝一切管理员角色（防止提权）。
     */
    public static UserRole creatable(String raw) {
        UserRole role = from(raw);
        if (!CREATABLE_CODES.contains(role.name())) {
            throw new BizException(ErrorCode.ROLE_INVALID, "不能通过创建接口开通管理员账号");
        }
        return role;
    }
}
