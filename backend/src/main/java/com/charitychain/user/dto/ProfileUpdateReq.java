package com.charitychain.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * API-05 修改个人资料请求。
 *
 * <p>刻意只暴露「本人可改」的字段：{@code username/roleCode/status/passwordHash}
 * 均不接受修改——资料修改走本接口，改角色走 API-10，改密码走 API-04/11，
 * 职责分离，避免一个接口既是数据出口又是提权入口。</p>
 *
 * <p>组织字段（orgName/orgLicense/orgIntro）仅 ORG 角色可提交，非组织用户提交
 * 由 Service 拒绝。</p>
 */
public record ProfileUpdateReq(

        @Size(max = 50, message = "昵称最长 50 字")
        String nickname,

        @Email(message = "邮箱格式不正确")
        @Size(max = 100, message = "邮箱最长 100 字")
        String email,

        @Size(max = 100, message = "组织名称最长 100 字")
        String orgName,

        @Size(max = 50, message = "统一社会信用代码最长 50 字")
        String orgLicense,

        @Size(max = 1000, message = "组织简介最长 1000 字")
        String orgIntro
) {
}
