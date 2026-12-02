package com.charitychain.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * API-01 注册请求。只允许自注册普通用户（USER）；ORG/管理员账号由系统管理员创建（文档 2.1）。
 */
public record RegisterReq(

        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = "[a-zA-Z0-9_]{4,50}", message = "用户名只能包含字母/数字/下划线，长度 4~50")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 8, max = 64, message = "密码长度必须在 8~64 之间")
        String password,

        @Size(max = 50, message = "昵称最长 50 字")
        String nickname,

        @Email(message = "邮箱格式不正确")
        @Size(max = 100, message = "邮箱最长 100 字")
        String email
) {
}
