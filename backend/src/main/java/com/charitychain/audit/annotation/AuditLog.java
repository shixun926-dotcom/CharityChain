package com.charitychain.audit.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记一个写操作需要记录到 {@code operation_log}（F-SY-03，文档 10.3）。
 *
 * <p>设计取舍：用<b>显式注解</b>而不是「拦截所有非 GET 请求」。
 * 文档 10.3 明确「仅查询操作不记」，而某些 POST（如查询型 API）并不产生业务变更；
 * 显式标注让「记什么」在接口上一目了然，也避免新加接口时静默产生噪音日志。</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AuditLog {

    /** 动作编码，如 PROJECT_REVIEW；约定大写下划线。 */
    String action();

    /** 资源类型，如 PROJECT / DONATION / USER。 */
    String resourceType() default "";

    /**
     * 额外的敏感参数名（大小写不敏感、子串匹配）。
     * 通用敏感词（password/token/secret/privateKey 等）已内置，这里补充业务特有的。
     */
    String[] sensitiveParams() default {};
}
