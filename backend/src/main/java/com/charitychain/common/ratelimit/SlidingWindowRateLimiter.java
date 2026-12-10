package com.charitychain.common.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内滑动窗口限流器。
 *
 * <p>为什么是「滑动窗口」而不是固定窗口：固定窗口在边界会放过两倍流量
 * （00:59 打满 20 次 + 01:00 再打满 20 次），对注册这种低频接口尤其明显。</p>
 *
 * <p>为什么不用 Redis/Guava：本项目是单实例课程项目（文档 Q-13），
 * 引入 Redis 只为一个计数器属于过度设计。缺陷也明确——<b>多实例部署时各算各的</b>，
 * 届时需要换成 Redis 或网关层限流，这一点写在 8.5 并发控制里。</p>
 *
 * <p>内存安全：Map 按 IP 增长，必须有清理。这里用「每 10 分钟扫一次，
 * 丢掉窗口内已无记录的 key」，并在 key 数超过阈值时立即扫一次，
 * 防止被扫描器用海量源 IP 打爆内存。</p>
 */
@Component
public class SlidingWindowRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(SlidingWindowRateLimiter.class);

    /** key 数量超过该值时触发一次即时清理。 */
    private static final int SWEEP_THRESHOLD = 10_000;

    private final Map<String, Deque<Long>> windows = new ConcurrentHashMap<>();

    private final RateLimitProperties properties;

    private final Clock clock;

    public SlidingWindowRateLimiter(RateLimitProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 尝试获取一次配额。
     *
     * @param key 限流维度（如 {@code register:1.2.3.4}）
     * @return true 放行；false 超限
     */
    public boolean tryAcquire(String key) {
        if (!properties.isEnabled()) {
            return true;
        }
        if (windows.size() > SWEEP_THRESHOLD) {
            sweep();
        }
        long now = clock.millis();
        long windowMillis = Math.max(1, properties.getWindowMinutes()) * 60_000L;
        int limit = Math.max(1, properties.getRegisterPerHour());

        Deque<Long> hits = windows.computeIfAbsent(key, k -> new ArrayDeque<>());
        // 同一 key 的队列必须整体加锁：拆成「先读 size 再写」会让并发请求同时通过
        synchronized (hits) {
            long cutoff = now - windowMillis;
            while (!hits.isEmpty() && hits.peekFirst() <= cutoff) {
                hits.pollFirst();
            }
            if (hits.size() >= limit) {
                return false;
            }
            hits.addLast(now);
            return true;
        }
    }

    /** 当前窗口内的命中次数（排查问题用，不做业务判断）。 */
    public int currentHits(String key) {
        Deque<Long> hits = windows.get(key);
        if (hits == null) {
            return 0;
        }
        synchronized (hits) {
            return hits.size();
        }
    }

    /** 定期清理空队列，避免 Map 无限增长。 */
    @Scheduled(fixedDelay = 600_000, initialDelay = 600_000)
    public void scheduledSweep() {
        int removed = sweep();
        if (removed > 0) {
            log.debug("rate limiter swept {} idle keys, remaining {}", removed, windows.size());
        }
    }

    /** 立即清理；返回移除的 key 数。 */
    public int sweep() {
        long now = clock.millis();
        long windowMillis = Math.max(1, properties.getWindowMinutes()) * 60_000L;
        long cutoff = now - windowMillis;
        int before = windows.size();
        windows.entrySet().removeIf(entry -> {
            Deque<Long> hits = entry.getValue();
            synchronized (hits) {
                while (!hits.isEmpty() && hits.peekFirst() <= cutoff) {
                    hits.pollFirst();
                }
                return hits.isEmpty();
            }
        });
        return before - windows.size();
    }

    /** 仅测试用：清空全部计数。 */
    public void reset() {
        windows.clear();
    }

    /** 供健康检查/诊断：当前跟踪的 key 数。 */
    public int trackedKeys() {
        return windows.size();
    }
}
