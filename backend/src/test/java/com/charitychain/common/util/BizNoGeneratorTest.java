package com.charitychain.common.util;

import com.charitychain.common.exception.BizException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 单号生成测试。
 *
 * <p>用固定时钟 + 内存序列，保证结果可复现；同时验证「日期段按东八区计算」，
 * 这是最容易在 UTC 服务器上出错的一处。</p>
 */
class BizNoGeneratorTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Test
    @DisplayName("格式为 前缀 + yyyyMMdd + 6 位序号")
    void generatesExpectedFormat() {
        BizNoGenerator generator = generatorAt("2026-12-02T04:00:00Z");

        assertThat(generator.next(BizNoType.DONATION)).isEqualTo("DNT20261202000001");
        assertThat(generator.next(BizNoType.DONATION)).isEqualTo("DNT20261202000002");
        assertThat(generator.next(BizNoType.PROJECT)).isEqualTo("PRJ20261202000001");
        assertThat(generator.next(BizNoType.EXPENSE)).matches("EXP\\d{14}");
    }

    @Test
    @DisplayName("任务号日期段精确到秒，业务单号精确到日")
    void taskNoCarriesSecondPrecision() {
        BizNoGenerator generator = generatorAt("2026-12-02T04:00:00Z");

        assertThat(generator.next(BizNoType.CHAIN_TASK)).isEqualTo("TASK20261202120000000001");
        assertThat(generator.next(BizNoType.DONATION)).isEqualTo("DNT20261202000001");
    }

    @Test
    @DisplayName("序号超过 6 位时正确补零")
    void padsSequence() {
        BizNoGenerator generator = new BizNoGenerator((type, date) -> 12_345L, clockAt("2026-12-02T04:00:00Z"));

        assertThat(generator.next(BizNoType.REVERSAL)).isEqualTo("REV20261202012345");
    }

    @Test
    @DisplayName("日期段按东八区计算：UTC 16:30 属于次日")
    void usesBusinessZoneForDatePart() {
        BizNoGenerator generator = generatorAt("2026-12-02T16:30:00Z");

        // 任务号日期段到秒：+08:00 的 2026-12-03 00:30:00
        assertThat(generator.next(BizNoType.CHAIN_TASK)).isEqualTo("TASK20261203003000000001");
        assertThat(generator.next(BizNoType.CHAIN_TASK)).matches("TASK\\d{20}");
        assertThat(generator.today()).isEqualTo(LocalDate.of(2026, 12, 3));
    }

    @Test
    @DisplayName("当日序号用尽时拒绝生成，而不是截断成重复单号")
    void rejectsSequenceOverflow() {
        BizNoGenerator generator = new BizNoGenerator((type, date) -> 1_000_000L, clockAt("2026-12-02T04:00:00Z"));

        assertThatThrownBy(() -> generator.next(BizNoType.DONATION))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("单号已用尽");
    }

    @Test
    @DisplayName("空类型直接失败")
    void rejectsNullType() {
        BizNoGenerator generator = generatorAt("2026-12-02T04:00:00Z");

        assertThatThrownBy(() -> generator.next(null)).isInstanceOf(NullPointerException.class);
    }

    // ------------------------------------------------------------------

    private static BizNoGenerator generatorAt(String instant) {
        Map<String, AtomicLong> sequences = new ConcurrentHashMap<>();
        BizNoSequenceProvider provider = (type, date) ->
                sequences.computeIfAbsent(type.name() + ":" + date, ignored -> new AtomicLong()).incrementAndGet();
        return new BizNoGenerator(provider, clockAt(instant));
    }

    private static Clock clockAt(String instant) {
        return Clock.fixed(Instant.parse(instant), ZONE);
    }
}
