package com.charitychain.common.api;

import com.charitychain.common.exception.FieldErrorItem;

import java.util.List;

/**
 * 参数校验失败的补充信息载体，序列化后为 {@code data.fieldErrors}（文档 7.3）。
 *
 * <pre>
 * { "fieldErrors": [ { "field": "amount", "message": "捐赠金额不合法" } ] }
 * </pre>
 */
public record ValidationErrorData(List<FieldErrorItem> fieldErrors) {

    public ValidationErrorData {
        fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }
}
