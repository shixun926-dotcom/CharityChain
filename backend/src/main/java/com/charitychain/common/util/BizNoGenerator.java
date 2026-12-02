package com.charitychain.common.util;

import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.exception.BizException;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;

/**
 * 业务单号生成器。
 *
 * <p>格式见文档附录 B：{@code 前缀 + 日期段 + 6 位序号}，如
 * {@code DNT20261202000001}、{@code TASK20261202123112000001}。</p>
 *
 * <p>单号一旦生成就参与摘要计算并上链，因此有三条硬约束：</p>
 * <ol>
 *   <li><b>不可变</b>：生成后任何流程都不得修改，改单号等于改摘要；</li>
 *   <li><b>唯一</b>：最终由数据库唯一索引兜底，本类只负责格式与序号；</li>
 *   <li><b>可解析</b>：前缀与日期段长度固定，便于按日期归档与排查。</li>
 * </ol>
 */
@Component
public class BizNoGenerator {

    /** 序号位数。 */
    public static final int SEQUENCE_DIGITS = 6;

    /** 单日（或单秒，针对任务号）单类型最大序号，超过则拒绝生成而不是静默截断。 */
    public static final long MAX_SEQUENCE = 999_999L;

    private final BizNoSequenceProvider sequenceProvider;

    private final Clock clock;

    public BizNoGenerator(BizNoSequenceProvider sequenceProvider, Clock clock) {
        this.sequenceProvider = Objects.requireNonNull(sequenceProvider, "sequenceProvider 不能为空");
        this.clock = Objects.requireNonNull(clock, "clock 不能为空");
    }

    /**
     * 生成下一个单号。
     *
     * @param type 单号类型
     * @return 形如 {@code DNT20261202000001}
     * @throws BizException 序号用尽（{@code ERR-10006}）
     */
    public String next(BizNoType type) {
        Objects.requireNonNull(type, "type 不能为空");
        String datePart = type.formatDatePart(LocalDateTime.now(clock));
        long sequence = sequenceProvider.nextSequence(type, datePart);
        if (sequence < 1 || sequence > MAX_SEQUENCE) {
            throw new BizException(ErrorCode.SYSTEM_BUSY,
                    "当日单号已用尽，请次日再试或联系管理员");
        }
        return type.getPrefix()
                + datePart
                + String.format(Locale.ROOT, "%0" + SEQUENCE_DIGITS + "d", sequence);
    }

    /** 当前业务日期（东八区），供需要与单号日期对齐的逻辑复用。 */
    public LocalDate today() {
        return LocalDate.now(clock);
    }
}
