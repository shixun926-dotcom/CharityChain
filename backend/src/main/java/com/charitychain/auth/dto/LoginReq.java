package com.charitychain.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * API-02 登录请求。登录失败统一返回 ERR-20001，不区分「用户不存在」与「密码错误」，
 * 避免账号枚举（文档 10.1）。
 */
public record LoginReq(

        @NotBlank(message = "用户名不能为空")
        String username,

        @NotBlank(message = "密码不能为空")
        String password
) {
}
