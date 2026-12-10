package com.charitychain.common.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 限流配置（{@code app.rate-limit.*}）。
 *
 * <p>默认值直接对应文档 3.1「注册接口同 IP 每小时 ≤ 20 次」。</p>
 */
@Component
@ConfigurationProperties(prefix = "app.rate-limit")
public class RateLimitProperties {

    /** 是否启用注册限流（本地压测/演示可临时关闭，生产必须开）。 */
    private boolean enabled = true;

    /** 同一 IP 在窗口内允许的注册次数。 */
    private int registerPerHour = 20;

    /** 窗口长度（分钟）。 */
    private int windowMinutes = 60;

    /**
     * 是否信任 {@code X-Forwarded-For}。
     *
     * <p>默认 <b>false</b>：没走反向代理时该头可被客户端随意伪造，信它等于没限流。
     * 部署在 nginx 之后时才打开，并且 nginx 必须用 {@code proxy_set_header X-Forwarded-For $remote_addr}
     * 覆盖而不是追加，否则仍可伪造。</p>
     */
    private boolean trustForwardedFor = false;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getRegisterPerHour() {
        return registerPerHour;
    }

    public void setRegisterPerHour(int registerPerHour) {
        this.registerPerHour = registerPerHour;
    }

    public int getWindowMinutes() {
        return windowMinutes;
    }

    public void setWindowMinutes(int windowMinutes) {
        this.windowMinutes = windowMinutes;
    }

    public boolean isTrustForwardedFor() {
        return trustForwardedFor;
    }

    public void setTrustForwardedFor(boolean trustForwardedFor) {
        this.trustForwardedFor = trustForwardedFor;
    }
}
