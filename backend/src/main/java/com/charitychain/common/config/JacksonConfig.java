package com.charitychain.common.config;

import com.charitychain.common.constant.CommonConstants;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.TimeZone;

/**
 * Jackson 时间格式统一。
 *
 * <p>设计文档 7.1 要求：请求/响应一律 ISO-8601 带偏移，如
 * {@code 2026-12-02T12:31:12+08:00}；数据库存 UTC，序列化用东八区（8.4）。</p>
 *
 * <p>自己写序列化器而不是依赖 {@code spring.jackson.date-format}：
 * 后者对 {@code java.time} 类型不生效，会输出带纳秒的
 * {@code 2026-12-02T12:31:12.123456+08:00}，与文档示例不一致。</p>
 */
@Configuration
public class JacksonConfig {

    private static final DateTimeFormatter OFFSET_FORMATTER =
            DateTimeFormatter.ofPattern(CommonConstants.ISO_OFFSET_DATE_TIME);

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer charityChainJacksonCustomizer() {
        return builder -> {
            builder.timeZone(TimeZone.getTimeZone(CommonConstants.BIZ_ZONE));
            builder.serializerByType(OffsetDateTime.class, new BizOffsetDateTimeSerializer());
            builder.deserializerByType(OffsetDateTime.class, new BizOffsetDateTimeDeserializer());
        };
    }

    /** 输出固定秒级精度 + 偏移，例如 {@code 2026-12-02T12:31:12+08:00}。 */
    static class BizOffsetDateTimeSerializer extends JsonSerializer<OffsetDateTime> {
        @Override
        public void serialize(OffsetDateTime value, JsonGenerator gen, SerializerProvider serializers)
                throws IOException {
            gen.writeString(value.format(OFFSET_FORMATTER));
        }
    }

    /**
     * 解析 ISO-8601 时间。
     *
     * <p>兼容两种输入：带偏移（标准）与不带偏移的裸时间。裸时间按业务时区
     * （+08:00）解释——这正是上一阶段踩过的坑：MySQL 存 UTC，若把裸时间当本地时间
     * 再转 UTC，摘要会整体偏移 8 小时，数据没改却验证失败（文档 R-06）。</p>
     */
    static class BizOffsetDateTimeDeserializer extends JsonDeserializer<OffsetDateTime> {
        @Override
        public OffsetDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            String text = p.getText();
            if (text == null || text.isBlank()) {
                return null;
            }
            String trimmed = text.trim();
            try {
                return OffsetDateTime.parse(trimmed, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
            } catch (DateTimeParseException ignored) {
                try {
                    return LocalDateTime.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                            .atZone(ZoneId.of(CommonConstants.BIZ_ZONE.getId()))
                            .toOffsetDateTime();
                } catch (DateTimeParseException e) {
                    throw InvalidFormatException.from(p,
                            "时间格式应为 ISO-8601，如 2026-12-02T12:31:12+08:00", trimmed, OffsetDateTime.class);
                }
            }
        }
    }
}
