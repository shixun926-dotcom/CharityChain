package com.charitychain.user.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/**
 * API-07 系统管理用户列表查询参数。
 */
public record SysUserQuery(

        @Min(value = 1, message = "页码从 1 开始")
        Integer page,

        @Min(value = 1, message = "每页至少 1 条")
        @Max(value = 100, message = "每页最多 100 条")
        Integer size,

        /** 用户名/昵称/组织名称模糊搜索。 */
        String keyword,

        /** 角色筛选：USER/ORG/PLATFORM_ADMIN/SYS_ADMIN，空表示全部。 */
        String roleCode,

        /** 状态筛选：0/1，空表示全部。 */
        @Pattern(regexp = "0|1", message = "状态只能是 0 或 1")
        String status
) {

    public int pageOr(int def) {
        return page == null ? def : page;
    }

    public int sizeOr(int def) {
        return size == null ? def : size;
    }
}
