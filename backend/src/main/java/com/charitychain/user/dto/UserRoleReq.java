package com.charitychain.user.dto;

import jakarta.validation.constraints.NotBlank;

/** API-10 调整角色请求。角色值在 Service 层按 UserRole 白名单校验。 */
public record UserRoleReq(

        @NotBlank(message = "角色不能为空")
        String roleCode
) {
}
