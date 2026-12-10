package com.charitychain.common.ratelimit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 滑动窗口限流器测试（不连 Redis、不起 Spring 容器）。
 */
class SlidingWindowRateLimiterTest {

    /** 可推进的时钟，用来验证窗口过期。 */
    static class MutableClock extends Clock {

        private Instant instant = Instant.parse("2026-12-10T02:00:00Z");

        void plusMinutes(long minutes) {
            instant = instant.plusSeconds(minutes * 60);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    private MutableClock clock;

    private RateLimitProperties properties;

    private SlidingWindowRateLimiter limiter;

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        properties = new RateLimitProperties();
        properties.setRegisterPerHour(3);
        properties.setWindowMinutes(60);
        limiter = new SlidingWindowRateLimiter(properties, clock);
    }

    @Test
    @DisplayName("窗口内超过阈值后拒绝，其他 key 不受影响")
    void rejectsAfterLimit() {
        assertThat(limiter.tryAcquire("register:1.1.1.1")).isTrue();
        assertThat(limiter.tryAcquire("register:1.1.1.1")).isTrue();
        assertThat(limiter.tryAcquire("register:1.1.1.1")).isTrue();
        assertThat(limiter.tryAcquire("register:1.1.1.1")).isFalse();

        // 限流是按 key 维度，不是全局
        assertThat(limiter.tryAcquire("register:2.2.2.2")).isTrue();
    }

    @Test
    @DisplayName("窗口滑过后重新放行（不是永久封禁）")
    void allowsAgainAfterWindow() {
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("register:1.1.1.1")).isTrue();
        }
        assertThat(limiter.tryAcquire("register:1.1.1.1")).isFalse();

        clock.plusMinutes(61);
        assertThat(limiter.tryAcquire("register:1.1.1.1")).isTrue();
    }

    @Test
    @DisplayName("滑动窗口：边界处不会放过两倍流量（固定窗口的典型缺陷）")
    void slidingWindowDoesNotDoubleBurst() {
        // 第 0 分钟打满 3 次
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire("register:1.1.1.1");
        }
        // 第 59 分钟仍在窗口内 → 拒绝
        clock.plusMinutes(59);
        assertThat(limiter.tryAcquire("register:1.1.1.1")).isFalse();
        // 第 61 分钟，最早的 3 次已滑出窗口 → 放行 1 次
        clock.plusMinutes(2);
        assertThat(limiter.tryAcquire("register:1.1.1.1")).isTrue();
    }

    @Test
    @DisplayName("关闭开关后一律放行（本地压测用）")
    void disabledAllowsAll() {
        properties.setEnabled(false);
        for (int i = 0; i < 10; i++) {
            assertThat(limiter.tryAcquire("register:1.1.1.1")).isTrue();
        }
    }

    @Test
    @DisplayName("清理只移除窗口内已无记录的 key，内存不会无限增长")
    void sweepRemovesIdleKeys() {
        limiter.tryAcquire("register:1.1.1.1");
        limiter.tryAcquire("register:2.2.2.2");
        assertThat(limiter.trackedKeys()).isEqualTo(2);

        clock.plusMinutes(61);
        assertThat(limiter.sweep()).isEqualTo(2);
        assertThat(limiter.trackedKeys()).isZero();
    }
}
