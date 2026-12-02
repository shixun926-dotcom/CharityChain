package com.charitychain.common.util;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 进程内单号序列（开发/演示用）。
 *
 * <p><b>局限必须知道</b>：计数只存在于 JVM 内存，服务重启后从 1 重新开始，
 * 当天的单号会与重启前的记录重复，触发唯一索引冲突。因此它只适合本地开发与单实例演示；
 * 多实例部署或生产必须替换为数据库序列/Redis 自增实现
 * （约定见 {@link BizNoSequenceProvider}，通过 {@code app.biz.biz-no-provider} 切换）。</p>
 *
 * <p>之所以仍然提供它：当前阶段还没有持久层，若不做任何实现，
 * 单号生成的格式与并发正确性就无法写测试，后续接 DB 时容易踩格式不一致的坑。</p>
 */
@Component
@ConditionalOnProperty(prefix = "app.biz", name = "biz-no-provider", havingValue = "memory", matchIfMissing = true)
public class InMemoryBizNoSequenceProvider implements BizNoSequenceProvider {

    private final ConcurrentMap<String, AtomicLong> sequences = new ConcurrentHashMap<>();

    @Override
    public long nextSequence(BizNoType type, String datePart) {
        String key = type.name() + ":" + datePart;
        return sequences.computeIfAbsent(key, ignored -> new AtomicLong()).incrementAndGet();
    }
}
