package com.charitychain.common.util;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 业务单号类型、前缀与日期段格式（文档附录 B）。
 *
 * <p>四类业务单号精确到「日」；上链任务额外带时分秒，便于按时间顺序排查调度问题，
 * 因此日期段长度为 14 位。</p>
 */
public enum BizNoType {

    /** 项目：PRJ + yyyyMMdd + 6 位序列。 */
    PROJECT("PRJ", "yyyyMMdd"),

    /** 捐赠：DNT + yyyyMMdd + 6 位序列。 */
    DONATION("DNT", "yyyyMMdd"),

    /** 支出：EXP + yyyyMMdd + 6 位序列。 */
    EXPENSE("EXP", "yyyyMMdd"),

    /** 冲销：REV + yyyyMMdd + 6 位序列。 */
    REVERSAL("REV", "yyyyMMdd"),

    /** 上链任务：TASK + yyyyMMddHHmmss + 6 位序列。 */
    CHAIN_TASK("TASK", "yyyyMMddHHmmss");

    private final String prefix;

    private final DateTimeFormatter datePartFormatter;

    BizNoType(String prefix, String datePattern) {
        this.prefix = prefix;
        this.datePartFormatter = DateTimeFormatter.ofPattern(datePattern);
    }

    public String getPrefix() {
        return prefix;
    }

    /** 按本类型的格式生成日期段，如 {@code 20261202} 或 {@code 20261202123112}。 */
    public String formatDatePart(LocalDateTime time) {
        return time.format(datePartFormatter);
    }
}
