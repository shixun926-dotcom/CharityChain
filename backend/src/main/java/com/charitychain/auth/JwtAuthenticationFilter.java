package com.charitychain.auth;

import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * JWT 认证过滤器。
 *
 * <p>注册为普通 Filter Bean 时的两个坑，这里都规避了：</p>
 * <ul>
 *   <li>由 {@code SecurityConfig} 显式放入 {@code addFilterBefore}，并<b>不加
 *       {@code @Component}</b>——否则 @WebMvcTest 切片也会实例化它，连带拖入 Mapper 依赖；</li>
 *   <li>每次请求都查库校验 {@code status}（文档 2.4）：管理员禁用账号后，未过期的
 *       token 也必须立即失效，代价只是一次主键查询。</li>
 * </ul>
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider tokenProvider;

    private final UserStatusChecker userStatusChecker;

    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(JwtTokenProvider tokenProvider,
                                   UserStatusChecker userStatusChecker,
                                   ObjectMapper objectMapper) {
        this.tokenProvider = tokenProvider;
        this.userStatusChecker = userStatusChecker;
        this.objectMapper = objectMapper;
    }

    /** 过滤器只依赖「按 userId 查有效用户」这一个能力，便于测试桩替换。 */
    @FunctionalInterface
    public interface UserStatusChecker {
        /** 返回存在且启用的用户；不存在或已禁用返回 null。 */
        LoginUser loadActive(long userId);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();

        // 过期单独返回 ERR-20002：前端据此跳登录页，而不是提示「未登录」
        if (tokenProvider.isExpired(token)) {
            writeError(response, ErrorCode.TOKEN_EXPIRED);
            return;
        }
        var claims = tokenProvider.parse(token);
        if (claims.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        long userId;
        try {
            userId = Long.parseLong(claims.get().getSubject());
        } catch (NumberFormatException ex) {
            chain.doFilter(request, response);
            return;
        }
        LoginUser user = userStatusChecker.loadActive(userId);
        if (user == null || SecurityContextHolder.getContext().getAuthentication() != null) {
            // 账号被禁用/删除：不设置认证，让受保护接口走 401
            chain.doFilter(request, response);
            return;
        }
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                user, null, List.of(() -> user.authority()));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        chain.doFilter(request, response);
    }

    private void writeError(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        response.setStatus(errorCode.getHttpStatus().value());
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(
                objectMapper.writeValueAsString(ApiResponse.of(errorCode)));
    }
}
