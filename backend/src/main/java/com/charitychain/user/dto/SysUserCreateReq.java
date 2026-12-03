package com.charitychain.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * API-08 系统管理员创建组织账号请求（文档 2.1：组织账号不可自助注册）。
 *
 * <p>本接口只允许创建 ORG 角色，不接受 roleCode 字段——管理员账号不得通过
 * 创建接口开通，提权路径在 {@code UserRole.creatable} 处被封死。</p>
 */
public record SysUserCreateReq(

        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = "[a-zA-Z0-9_]{4,50}", message = "用户名只能包含字母/数字/下划线，长度 4~50")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 8, max = 64, message = "密码长度必须在 8~64 之间")
        String password,

        @NotBlank(message = "昵称不能为空")
        @Size(max = 50, message = "昵称最长 50 字")
        String nickname,

        @Email(message = "邮箱格式不正确")
        @Size(max = 100, message = "邮箱最长 100 字")
        String email,

        @NotBlank(message = "组织名称不能为空")
        @Size(max = 100, message = "组织名称最长 100 字")
        String orgName,

        @Size(max = 50, message = "统一社会信用代码最长 50 字")
        String orgLicense,

        @Size(max = 1000, message = "组织简介最长 1000 字")
        String orgIntro
) {
}
