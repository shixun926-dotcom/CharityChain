package com.charitychain.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/**
 * JWT 签发与解析（HS256，文档 2.4）。
 *
 * <p>载荷：{@code sub=userId}、{@code username}、{@code roles}、{@code iat}、{@code exp}、
 * {@code jti}。课程项目不实现 refresh token，过期即重新登录（Q-06）。</p>
 *
 * <p>解析结果只区分两种失败，调用方（过滤器）据此返回不同错误码：</p>
 * <ul>
 *   <li>{@link #isExpired} → {@code ERR-20002 登录已过期}；</li>
 *   <li>签名不合法/格式错误 → {@code ERR-20003 未登录}。</li>
 * </ul>
 */
@Component
public class JwtTokenProvider {

    private final SecretKey key;

    private final long expireSeconds;

    private final Clock clock;

    public JwtTokenProvider(JwtProperties properties, Clock clock) {
        this.key = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
        this.expireSeconds = properties.expireMinutes() * 60L;
        this.clock = clock;
    }

    /** 有效期（秒），登录响应的 {@code expiresIn} 字段。 */
    public long expireSeconds() {
        return expireSeconds;
    }

    /** 签发令牌。 */
    public String create(LoginUser user) {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(String.valueOf(user.userId()))
                .claim("username", user.username())
                .claim("roles", user.roles())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expireSeconds)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 解析并校验签名与有效期。
     *
     * <p>显式传入业务时钟（TimeConfig 注入的 Clock）：测试可用固定时钟，
     * 且过期判断与签发使用同一时间源，不依赖机器系统时间。</p>
     *
     * @return 校验通过时携带 userId；过期/非法返回空
     */
    public Optional<Claims> parse(String token) {
        try {
            return Optional.of(Jwts.parser().verifyWith(key).clock(() -> java.util.Date.from(clock.instant())).build()
                    .parseSignedClaims(token).getPayload());
        } catch (ExpiredJwtException ex) {
            return Optional.empty();
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    /** 判断上次解析失败是否因「过期」——过期要返回 ERR-20002 而不是 ERR-20003。 */
    public boolean isExpired(String token) {
        try {
            Jwts.parser().verifyWith(key).clock(() -> java.util.Date.from(clock.instant())).build().parseSignedClaims(token);
            return false;
        } catch (ExpiredJwtException ex) {
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }
}
