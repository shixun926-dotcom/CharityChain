package com.charitychain.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** API-11 管理员重置密码请求。重置后应同时清除登录失败计数与锁定状态。 */
public record ResetPasswordReq(

        @NotBlank(message = "新密码不能为空")
        @Size(min = 8, max = 64, message = "密码长度必须在 8~64 之间")
        String newPassword
) {
}
