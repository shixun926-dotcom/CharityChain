package com.charitychain.common.util;

import com.charitychain.common.exception.BizException;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * 金额换算与格式化。
 *
 * <p>全项目金额一律以「分」为最小单位的整型传输与存储（文档 0.2）：
 * MySQL {@code BIGINT}、Solidity {@code uint256}、Java {@code long}，
 * 仅在展示层除以 100 变成「元」。浮点数存金额必然出现精度误差，对账永远差几分。</p>
 *
 * <p>本类只做「分 ↔ 元」的机械转换。<b>业务上限（如单笔捐赠 ≤ 1 万元）
 * 不在这里判断</b>，属于各模块的业务规则，避免把可配置的业务参数写死在工具类里。</p>
 */
public final class MoneyUtils {

    /** 元的小数位上限。 */
    private static final int MAX_YUAN_SCALE = 2;

    /** 金额展示格式：¥1,234.56。DecimalFormat 非线程安全，故用 ThreadLocal。 */
    private static final ThreadLocal<DecimalFormat> YUAN_FORMAT = ThreadLocal.withInitial(() -> {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.CHINA);
        return new DecimalFormat("¥#,##0.00", symbols);
    });

    private MoneyUtils() {
    }

    /** 分 → 元，固定两位小数，如 {@code 500000 -> 5000.00}。 */
    public static BigDecimal centToYuan(long cent) {
        return BigDecimal.valueOf(cent).movePointLeft(2);
    }

    /** 分 → 元文本，不带货币符号，如 {@code 500000 -> "5000.00"}；用于接口传输或日志。 */
    public static String plainYuan(long cent) {
        return centToYuan(cent).toPlainString();
    }

    /** 分 → 展示文本，如 {@code 500000 -> "¥5,000.00"}。 */
    public static String formatYuan(long cent) {
        return YUAN_FORMAT.get().format(centToYuan(cent));
    }

    /**
     * 元 → 分。
     *
     * @param yuan 金额（元），不可为负，最多两位小数
     * @return 金额（分）
     * @throws BizException 金额为空、为负、超过两位小数或超出 {@code long} 范围
     */
    public static long yuanToCent(BigDecimal yuan) {
        if (yuan == null) {
            throw BizException.param("amount", "金额不能为空");
        }
        if (yuan.signum() < 0) {
            throw BizException.param("amount", "金额不能为负数");
        }
        // 先去掉无意义的尾随零再判断小数位，避免 1.2300 被误判为四位小数
        if (yuan.stripTrailingZeros().scale() > MAX_YUAN_SCALE) {
            throw BizException.param("amount", "金额最多两位小数");
        }
        try {
            return yuan.movePointRight(2).longValueExact();
        } catch (ArithmeticException ex) {
            throw BizException.param("amount", "金额超出允许范围");
        }
    }

    /**
     * 解析用户输入的元金额，如 {@code "¥1,234.56"} / {@code "1234.56"}。
     *
     * <p>容忍展示用格式（货币符号、千分位、首尾空格），但不容忍任何精度损失。</p>
     */
    public static long parseYuanToCent(String yuanText) {
        if (yuanText == null || yuanText.isBlank()) {
            throw BizException.param("amount", "金额不能为空");
        }
        String cleaned = yuanText.trim()
                .replace("¥", "")
                .replace("￥", "")
                .replace(",", "")
                .replace(" ", "");
        try {
            return yuanToCent(new BigDecimal(cleaned));
        } catch (NumberFormatException ex) {
            throw BizException.param("amount", "金额格式不正确");
        }
    }
}
