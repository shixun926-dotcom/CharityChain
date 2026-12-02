package com.charitychain.common.constant;

import com.charitychain.common.exception.BizException;

import java.util.Locale;

/**
 * 摘要中的记录类型（文档 5.5.2）。
 *
 * <p>四种类型的 {@code extra} 取值不同，详见 {@code DigestService}。</p>
 */
public enum RecordType {

    /** 项目：extra = 目标金额（分）。 */
    PROJECT,

    /** 捐赠：extra = 捐赠人派生地址（小写 0x + 40 位 hex）。 */
    DONATION,

    /** 支出：extra = 分类码 + ":" + 证明材料 SHA-256。 */
    EXPENSE,

    /** 冲销：extra = 被冲销支出单号。 */
    REVERSAL;

    /**
     * 解析外部输入（如验证接口的 {@code recordType} 查询参数）。
     *
     * <p>大小写不敏感，但必须是这四个值之一；非法值按参数校验失败返回
     * {@code ERR-10002} 并指向 {@code recordType} 字段。</p>
     */
    public static RecordType from(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BizException.param("recordType", "记录类型不能为空");
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw BizException.param("recordType", "记录类型必须是 PROJECT/DONATION/EXPENSE/REVERSAL 之一");
        }
    }
}
