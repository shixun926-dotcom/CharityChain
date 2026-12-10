package com.charitychain.common.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 客户端 IP 解析。
 *
 * <p>取 {@code X-Forwarded-For} 的第一个地址（最靠近客户端的那一跳），否则退回
 * {@code remoteAddr}。⚠️ 该请求头客户端可以随意伪造，所以<b>只有部署在可信反向代理
 * 之后才允许使用</b>——是否采信由 {@code app.rate-limit.trust-forwarded-for} 控制，
 * 默认关闭。</p>
 *
 * <p>反向代理配置必须用覆盖而不是追加：
 * {@code proxy_set_header X-Forwarded-For $remote_addr;}。
 * 用 {@code $proxy_add_x_forwarded_for} 追加时，第一段仍是客户端伪造值，等于没防。</p>
 */
public final class ClientIpResolver {

    private ClientIpResolver() {
    }

    /**
     * @param request        当前请求
     * @param trustForwarded 是否采信 {@code X-Forwarded-For}
     * @return 用于限流的客户端标识，永不返回 null
     */
    public static String resolve(HttpServletRequest request, boolean trustForwarded) {
        if (request == null) {
            return "unknown";
        }
        if (trustForwarded) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                int comma = forwarded.indexOf(',');
                String first = (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
                if (!first.isEmpty()) {
                    return first;
                }
            }
            String realIp = request.getHeader("X-Real-IP");
            if (realIp != null && !realIp.isBlank()) {
                return realIp.trim();
            }
        }
        String remote = request.getRemoteAddr();
        return remote == null || remote.isBlank() ? "unknown" : remote;
    }
}
