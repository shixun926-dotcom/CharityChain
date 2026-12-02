package com.charitychain.common.util;

/**
 * 单号序列提供方。
 *
 * <p>把「序号从哪来」抽成接口，是因为它决定了单号是否会在重启后重复：
 * 进程内计数重启即归零，数据库序列或 Redis 自增则不会。业务代码只依赖本接口，
 * 持久化层落地后换成 DB 实现即可，无需改动 {@link BizNoGenerator} 与调用方。</p>
 */
public interface BizNoSequenceProvider {

    /**
     * 取下一个序号。
     *
     * @param type     单号类型（不同类型独立计数）
     * @param datePart 已格式化的日期段，如 {@code 20261202} 或 {@code 20261202123112}；
     *                 它同时是计数的作用域，格式变化即意味着重新开始计数
     * @return 从 1 开始的序号
     */
    long nextSequence(BizNoType type, String datePart);
}
