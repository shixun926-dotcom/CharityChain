package com.charitychain.common.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 统一响应体测试。字段形状是前后端契约（文档 7.2），任一改动都必须在这里体现。
 */
class ApiResponseTest {

    @Test
    @DisplayName("成功响应：code 为字符串 0，message 为 ok")
    void successUsesStringZeroCode() {
        ApiResponse<Object> response = ApiResponse.ok();

        assertThat(response.getCode()).isEqualTo("0");
        assertThat(response.getMessage()).isEqualTo("ok");
        assertThat(response.getData()).isNull();
        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getTimestamp()).isNotNull();
    }

    @Test
    @DisplayName("成功响应携带业务数据")
    void successCarriesData() {
        ApiResponse<Map<String, String>> response = ApiResponse.ok(Map.of("name", "山区儿童助学计划"));

        assertThat(response.getData()).containsEntry("name", "山区儿童助学计划");
        assertThat(response.isSuccess()).isTrue();
    }

    @Test
    @DisplayName("失败响应使用错误码默认文案与状态")
    void failureUsesErrorCodeDefaults() {
        ApiResponse<Object> response = ApiResponse.of(ErrorCode.BALANCE_NOT_ENOUGH);

        assertThat(response.getCode()).isEqualTo("ERR-40102");
        assertThat(response.getMessage()).isEqualTo("可用余额不足");
        assertThat(ErrorCode.BALANCE_NOT_ENOUGH.getHttpStatus().value()).isEqualTo(409);
        assertThat(response.isSuccess()).isFalse();
    }

    @Test
    @DisplayName("允许覆盖提示文案以补充具体原因")
    void failureAllowsCustomMessage() {
        ApiResponse<Object> response = ApiResponse.of(ErrorCode.BALANCE_NOT_ENOUGH, "可用余额不足，当前 ¥18,000.00");

        assertThat(response.getCode()).isEqualTo("ERR-40102");
        assertThat(response.getMessage()).isEqualTo("可用余额不足，当前 ¥18,000.00");
    }

    @Test
    @DisplayName("时间戳固定使用 +08:00 偏移")
    void timestampUsesBusinessOffset() {
        assertThat(ApiResponse.ok().getTimestamp().getOffset()).isEqualTo(ZoneOffset.ofHours(8));
    }

    @Test
    @DisplayName("非 Web 线程下 requestId 为空，而不是抛异常")
    void requestIdIsNullOutsideWebContext() {
        assertThat(ApiResponse.ok().getRequestId()).isNull();
    }

    @Test
    @DisplayName("错误码可从字符串反查")
    void findsErrorCodeByString() {
        assertThat(ErrorCode.fromCode("ERR-60004")).contains(ErrorCode.CHAIN_RECORD_NOT_FOUND);
        assertThat(ErrorCode.fromCode("ERR-99999")).isEmpty();
        assertThat(ErrorCode.fromCode(null)).isEmpty();
    }
}
