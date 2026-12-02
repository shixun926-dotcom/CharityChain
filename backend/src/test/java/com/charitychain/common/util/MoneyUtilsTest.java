package com.charitychain.common.util;

import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.exception.BizException;
import com.charitychain.common.exception.FieldErrorItem;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 金额换算测试。重点不是「能转」，而是<b>不能悄悄损失精度</b>：
 * 三位小数、负数、超大值都必须显式失败，而不是四舍五入后照常入库。
 */
class MoneyUtilsTest {

    @Test
    @DisplayName("分转元保持两位小数")
    void convertsCentToYuan() {
        assertThat(MoneyUtils.centToYuan(500_000L)).isEqualByComparingTo("5000.00");
        assertThat(MoneyUtils.centToYuan(1L)).isEqualByComparingTo("0.01");
        assertThat(MoneyUtils.centToYuan(0L)).isEqualByComparingTo("0.00");
        assertThat(MoneyUtils.plainYuan(123_456L)).isEqualTo("1234.56");
    }

    @Test
    @DisplayName("展示格式化带货币符号与千分位")
    void formatsYuanForDisplay() {
        assertThat(MoneyUtils.formatYuan(500_000L)).isEqualTo("¥5,000.00");
        assertThat(MoneyUtils.formatYuan(123_456_789L)).isEqualTo("¥1,234,567.89");
        assertThat(MoneyUtils.formatYuan(0L)).isEqualTo("¥0.00");
    }

    @Test
    @DisplayName("元转分精确换算")
    void convertsYuanToCent() {
        assertThat(MoneyUtils.yuanToCent(new BigDecimal("5000.00"))).isEqualTo(500_000L);
        assertThat(MoneyUtils.yuanToCent(new BigDecimal("0.01"))).isEqualTo(1L);
        assertThat(MoneyUtils.yuanToCent(new BigDecimal("12"))).isEqualTo(1_200L);
        // 尾随零不应被判为超过两位小数
        assertThat(MoneyUtils.yuanToCent(new BigDecimal("1.2300"))).isEqualTo(123L);
    }

    @Test
    @DisplayName("解析带货币符号与千分位的输入")
    void parsesFormattedInput() {
        assertThat(MoneyUtils.parseYuanToCent("¥1,234.56")).isEqualTo(123_456L);
        assertThat(MoneyUtils.parseYuanToCent(" ￥ 50 ")).isEqualTo(5_000L);
    }

    @Test
    @DisplayName("超过两位小数被拒绝而不是四舍五入")
    void rejectsMoreThanTwoDecimals() {
        assertAmountError(() -> MoneyUtils.yuanToCent(new BigDecimal("1.005")), "两位小数");
    }

    @Test
    @DisplayName("负数、空值与超出范围被拒绝")
    void rejectsInvalidAmounts() {
        assertAmountError(() -> MoneyUtils.yuanToCent(new BigDecimal("-1")), "负数");
        assertAmountError(() -> MoneyUtils.yuanToCent(null), "不能为空");
        assertAmountError(() -> MoneyUtils.yuanToCent(new BigDecimal("1E+30")), "超出允许范围");
        assertAmountError(() -> MoneyUtils.parseYuanToCent("abc"), "格式不正确");
    }

    @Test
    @DisplayName("分与元往返转换不丢精度")
    void roundTripIsLossless() {
        for (long cent : new long[]{1L, 99L, 100L, 500_000L, 99_999_999L}) {
            BigDecimal yuan = MoneyUtils.centToYuan(cent);
            assertThat(MoneyUtils.yuanToCent(yuan)).isEqualTo(cent);
        }
    }

    /**
     * 统一断言：错误码为 ERR-10002，具体原因放在 fieldErrors 里。
     *
     * <p>这正是文档 7.3 的口径——{@code message} 是可直接展示的「参数校验未通过」，
     * 明细在 {@code data.fieldErrors}，所以不能断言 message 含细节。</p>
     */
    private static void assertAmountError(ThrowingCallable callable, String expectedDetail) {
        assertThatThrownBy(callable)
                .isInstanceOfSatisfying(BizException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID);
                    assertThat(ex.getFieldErrors())
                            .extracting(FieldErrorItem::message)
                            .anySatisfy(message -> assertThat(message).contains(expectedDetail));
                });
    }
}
