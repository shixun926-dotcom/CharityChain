package com.charitychain.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 配置（文档 2.4）：HS256、2 小时有效、密钥来自环境变量。
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, int expireMinutes) {

    /** 密钥最小长度（HS256 要求 >= 256 bit = 32 字符）。 */
    public static final int MIN_SECRET_LENGTH = 32;

    public JwtProperties {
        if (secret == null || secret.length() < MIN_SECRET_LENGTH) {
            // fail fast：宁可启动失败，也不能用弱密钥签发令牌
            throw new IllegalStateException(
                    "APP_JWT_SECRET 未配置或长度不足 " + MIN_SECRET_LENGTH
                            + " 字符。生成方式：openssl rand -base64 48（文档 2.4）");
        }
        if (expireMinutes <= 0) {
            expireMinutes = 120;
        }
    }
}
