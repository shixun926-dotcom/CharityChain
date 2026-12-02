package com.charitychain.common.web;

/**
 * 当前请求的上下文（目前只有 requestId）。
 *
 * <p>用 ThreadLocal 保存，由 {@link RequestIdFilter} 在请求进入时写入、结束时清理。
 * 注意：跨线程（{@code @Async}、定时任务）不会自动传递，需要手动透传。</p>
 */
public final class RequestContext {

    private static final ThreadLocal<String> REQUEST_ID = new ThreadLocal<>();

    private RequestContext() {
    }

    /** 写入当前请求的追踪号，仅由过滤器调用。 */
    public static void setRequestId(String requestId) {
        REQUEST_ID.set(requestId);
    }

    /** 读取追踪号；非 Web 线程（如单元测试直接调用）返回 {@code null}。 */
    public static String getRequestId() {
        return REQUEST_ID.get();
    }

    /** 清理，避免线程池复用导致串号。 */
    public static void clear() {
        REQUEST_ID.remove();
    }
}
