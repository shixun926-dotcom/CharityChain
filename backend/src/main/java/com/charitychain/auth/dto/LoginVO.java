package com.charitychain.auth.dto;

/**
 * API-02 登录响应，字段与前端 Mock/契约一致：{@code accessToken/tokenType/expiresIn/user}。
 */
public record LoginVO(String accessToken, String tokenType, long expiresIn, UserVO user) {
}
