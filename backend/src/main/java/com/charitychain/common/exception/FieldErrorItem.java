package com.charitychain.common.exception;

/**
 * 单个字段的校验失败明细，序列化后为 {@code {"field":"amount","message":"..."}}。
 *
 * @param field   字段名，与前端表单字段保持一致，便于直接高亮
 * @param message 面向用户的提示
 */
public record FieldErrorItem(String field, String message) {
}
