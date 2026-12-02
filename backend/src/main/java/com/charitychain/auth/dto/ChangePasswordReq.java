package com.charitychain.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * API-04 修改密码请求。
 */
public record ChangePasswordReq(

        @NotBlank(message = "原密码不能为空")
        String oldPassword,

        @NotBlank(message = "新密码不能为空")
        @Size(min = 8, max = 64, message = "密码长度必须在 8~64 之间")
        String newPassword
) {
}
