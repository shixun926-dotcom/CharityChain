package com.charitychain.common.util;

import com.charitychain.common.mapper.SysSequenceMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 数据库单号序列（默认实现，v2.2 起取代进程内计数）。
 *
 * <p>序号落在 {@code sys_sequence} 表，跨重启、跨实例唯一，重启不再产生重复单号。
 * 通过 {@code app.biz.biz-no-provider=db} 生效（application.yml 默认即 db）。</p>
 *
 * <p>两个实现细节：</p>
 * <ul>
 *   <li>upsert + {@code LAST_INSERT_ID()} 是 MySQL 官方推荐的原子取号方式，
 *       并发下无锁等待（自增走行内原子操作）；</li>
 *   <li>{@code REQUIRES_NEW} 保证 upsert 与读回发生在同一物理连接，
 *       同时让取号独立于外层业务事务——业务回滚时序号作废跳号，这是可接受的
 *       （单号只需唯一，不需连续）。</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(prefix = "app.biz", name = "biz-no-provider", havingValue = "db")
public class DbBizNoSequenceProvider implements BizNoSequenceProvider {

    private final SysSequenceMapper sequenceMapper;

    public DbBizNoSequenceProvider(SysSequenceMapper sequenceMapper) {
        this.sequenceMapper = sequenceMapper;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public long nextSequence(BizNoType type, String datePart) {
        // scope 与 InMemory 实现保持同一语义：类型 + 日期段，格式变化即重新计数
        String scope = type.getPrefix() + datePart;
        sequenceMapper.advance(scope);
        return sequenceMapper.selectSeq(scope);
    }
}
