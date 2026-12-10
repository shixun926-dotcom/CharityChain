package com.charitychain.common.config;

import com.charitychain.auth.JwtAuthenticationFilter;
import com.charitychain.auth.JwtTokenProvider;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.nio.charset.StandardCharsets;

/**
 * 安全配置（文档 2.3）：无状态 JWT + URL 分级拦截。
 *
 * <p>URL 规则与文档 2.3 一致：</p>
 * <pre>
 * permitAll   → /api/auth/register、/api/auth/login、GET /api/projects/**、GET /api/stats/**
 * ORG         → /api/org/**
 * ADMIN       → /api/admin/**（PLATFORM_ADMIN 或 SYS_ADMIN）
 * SYS_ADMIN   → /api/sys/**
 * authenticated → 其余
 * </pre>
 *
 * <p>接口级 RBAC 只做第一层，「这条数据是不是他的」在 Service 入口做数据归属校验，
 * 两层缺一不可（文档 2.3）。</p>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtTokenProvider tokenProvider;

    private final ObjectMapper objectMapper;

    /** 按 userId 加载启用中的用户（实现在 AuthService）。 */
    private final JwtAuthenticationFilter.UserStatusChecker userStatusChecker;

    public SecurityConfig(JwtTokenProvider tokenProvider,
                          ObjectMapper objectMapper,
                          JwtAuthenticationFilter.UserStatusChecker userStatusChecker) {
        this.tokenProvider = tokenProvider;
        this.objectMapper = objectMapper;
        this.userStatusChecker = userStatusChecker;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/register", "/api/auth/login").permitAll()
                        // 健康检查给探针/负载均衡用，不需要登录；只开 health/info，其他端点未暴露
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        // 接口文档：课程演示需要直接打开。若将来公网部署，应改成仅内网或加鉴权
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/projects", "/api/projects/*", "/api/projects/*/records",
                                "/api/projects/*/progress", "/api/projects/*/trace",
                                "/api/stats/**", "/api/chain/**").permitAll()
                        .requestMatchers("/api/org/**").hasRole("ORG")
                        .requestMatchers("/api/admin/**").hasAnyRole("PLATFORM_ADMIN", "SYS_ADMIN")
                        .requestMatchers("/api/sys/**").hasRole("SYS_ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(this::unauthorized)
                        .accessDeniedHandler(this::forbidden))
                .addFilterBefore(jwtAuthenticationFilter(), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter() {
        return new JwtAuthenticationFilter(tokenProvider, userStatusChecker, objectMapper);
    }

    /** 未认证（无 token / token 非法 / 账号已禁用）→ 401 + ERR-20003，统一响应体。 */
    private void unauthorized(jakarta.servlet.http.HttpServletRequest request,
                              jakarta.servlet.http.HttpServletResponse response, Exception ex)
            throws java.io.IOException {
        write(response, ErrorCode.UNAUTHORIZED);
    }

    /** 已认证但权限不足 → 403 + ERR-20100，统一响应体。 */
    private void forbidden(jakarta.servlet.http.HttpServletRequest request,
                           jakarta.servlet.http.HttpServletResponse response, Exception ex)
            throws java.io.IOException {
        write(response, ErrorCode.ACCESS_DENIED);
    }

    private void write(jakarta.servlet.http.HttpServletResponse response, ErrorCode errorCode)
            throws java.io.IOException {
        response.setStatus(errorCode.getHttpStatus().value());
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.of(errorCode)));
    }
}
