package com.charitychain.auth;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class JwtTokenProviderTest {

    private static final String SECRET = "unit-test-secret-0123456789abcdef-unit-test";

    private JwtTokenProvider provider(Clock clock) {
        return new JwtTokenProvider(new JwtProperties(SECRET, 120), clock);
    }

    @Test
    @DisplayName("签发-解析往返：sub/username/roles 可还原")
    void roundTrip() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-02T04:00:00Z"), ZoneId.of("UTC"));
        JwtTokenProvider provider = provider(clock);

        String token = provider.create(new LoginUser(7L, "user_laowang", "老王", "USER"));
        Optional<Claims> claims = provider.parse(token);

        assertThat(claims).isPresent();
        assertThat(claims.get().getSubject()).isEqualTo("7");
        assertThat(claims.get().get("username", String.class)).isEqualTo("user_laowang");
        @SuppressWarnings("unchecked")
        java.util.List<Object> roles = (java.util.List<Object>) claims.get().get("roles");
        assertThat(roles).containsExactly("USER");
        assertThat(claims.get().getId()).isNotBlank();
        assertThat(provider.isExpired(token)).isFalse();
    }

    @Test
    @DisplayName("过期令牌：parse 为空且 isExpired=true（前端据此跳登录）")
    void expiredToken() {
        Instant now = Instant.parse("2026-12-02T04:00:00Z");
        JwtTokenProvider issuer = provider(Clock.fixed(now, ZoneId.of("UTC")));
        String token = issuer.create(new LoginUser(1L, "a", null, "USER"));

        Clock later = Clock.fixed(now.plus(Duration.ofMinutes(121)), ZoneId.of("UTC"));
        JwtTokenProvider verifier = provider(later);
        assertThat(verifier.parse(token)).isEmpty();
        assertThat(verifier.isExpired(token)).isTrue();
    }

    @Test
    @DisplayName("篡改签名/乱码：isExpired=false（走 ERR-20003 而非 ERR-20002）")
    void tamperedToken() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-02T04:00:00Z"), ZoneId.of("UTC"));
        JwtTokenProvider provider = provider(clock);
        String token = provider.create(new LoginUser(1L, "a", null, "USER"));

        assertThat(provider.isExpired(token + "x")).isFalse();
        assertThat(provider.parse(token + "x")).isEmpty();
        assertThat(provider.isExpired("not-a-jwt")).isFalse();
        assertThat(provider.parse("not-a-jwt")).isEmpty();
    }

    @Test
    @DisplayName("密钥不足 32 字符或缺失：启动即失败（fail fast）")
    void rejectsWeakSecret() {
        assertThat(org.assertj.core.api.Assertions.catchThrowableOfType(
                () -> new JwtProperties("short", 120), IllegalStateException.class))
                .isNotNull();
        assertThat(org.assertj.core.api.Assertions.catchThrowableOfType(
                () -> new JwtProperties(null, 120), IllegalStateException.class))
                .isNotNull();
    }
}
