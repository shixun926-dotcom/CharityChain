package com.charitychain.common.web;

import com.charitychain.common.constant.CommonConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 请求追踪号过滤器。
 *
 * <p>链路：请求进入 → 取 {@code X-Request-Id}（非法则重新生成）→ 写入 ThreadLocal 与 MDC
 * → 回写响应头 → 请求结束后清理。这样日志、响应体 {@code requestId}、
 * {@code operation_log.request_id} 三处是同一个值，用户报障时报这一串就能定位（文档 7.1）。</p>
 *
 * <p>不直接信任请求头：外部传入的追踪号必须符合白名单格式，否则拒绝并重新生成，
 * 避免日志注入（换行符伪造日志行）与超长字符串。</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    /** 允许的外部追踪号：8~64 位字母、数字、点、下划线、短横线。 */
    private static final Pattern VALID_REQUEST_ID = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = resolveRequestId(request.getHeader(CommonConstants.HEADER_REQUEST_ID));

        RequestContext.setRequestId(requestId);
        MDC.put(CommonConstants.MDC_REQUEST_ID, requestId);
        response.setHeader(CommonConstants.HEADER_REQUEST_ID, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(CommonConstants.MDC_REQUEST_ID);
            RequestContext.clear();
        }
    }

    private String resolveRequestId(String incoming) {
        if (incoming != null && VALID_REQUEST_ID.matcher(incoming).matches()) {
            return incoming;
        }
        return UUID.randomUUID().toString();
    }
}
