package com.charitychain.common.exception;

import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.api.PageResult;
import com.charitychain.common.config.JacksonConfig;
import com.charitychain.common.web.RequestIdFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 全局异常处理与统一响应体的集成测试（走真实 MVC 管道，不是直接调方法）。
 *
 * <p>断言的是「前端实际收到什么」：HTTP 状态、{@code code}、{@code message}、
 * {@code data.fieldErrors}、{@code requestId}、时间格式，以及<b>错误信息不泄露内部细节</b>。</p>
 *
 * <p>用 standalone MockMvc 而不是 {@code @WebMvcTest}：后者会扫描全部 Controller，
 * 把 auth/project 等业务 Bean 连带拖进切片，需要 mock 掉整个持久层才能启动——
 * 而本测试只关心异常处理与响应体，standalone 既快又稳。</p>
 */
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        // 复用 JacksonConfig 的时间序列化器，保证 timestamp 格式断言的是真实输出
        var builder = org.springframework.http.converter.json.Jackson2ObjectMapperBuilder.json();
        new JacksonConfig().charityChainJacksonCustomizer().customize(builder);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(new TestEndpoint())
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .setMessageConverters(new MappingJackson2HttpMessageConverter(builder.build()))
                .addFilters(new RequestIdFilter())
                .build();
    }

    // ==================================================================
    // 一、成功路径
    // ==================================================================

    @Test
    @DisplayName("成功响应：code=0、字段齐全、追踪号原样回写")
    void successResponseShape() throws Exception {
        mockMvc.perform(get("/test/ok").header("X-Request-Id", "trace-12345678"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-Id", "trace-12345678"))
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.message").value("ok"))
                .andExpect(jsonPath("$.data.name").value("山区儿童助学计划"))
                .andExpect(jsonPath("$.requestId").value("trace-12345678"))
                // isSuccess() 不能作为字段被序列化出去
                .andExpect(jsonPath("$.success").doesNotExist())
                .andExpect(jsonPath("$.timestamp")
                        .value(matchesPattern("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\+08:00")));
    }

    @Test
    @DisplayName("未带追踪号时自动生成 UUID，并保证响应头与响应体一致")
    void generatesRequestIdWhenAbsent() throws Exception {
        MvcResult result = mockMvc.perform(get("/test/ok"))
                .andExpect(status().isOk())
                .andReturn();

        String header = result.getResponse().getHeader("X-Request-Id");
        assertThat(header).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).contains(header);
    }

    @Test
    @DisplayName("非法追踪号被丢弃并重新生成，防止日志注入")
    void rejectsIllegalRequestId() throws Exception {
        MvcResult result = mockMvc.perform(get("/test/ok").header("X-Request-Id", "bad id\nwith newline"))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(result.getResponse().getHeader("X-Request-Id"))
                .isNotEqualTo("bad id\nwith newline")
                .matches("[0-9a-f-]{36}");
    }

    @Test
    @DisplayName("分页结构原样输出")
    void pageResultShape() throws Exception {
        mockMvc.perform(get("/test/page"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(137))
                .andExpect(jsonPath("$.data.pages").value(14))
                .andExpect(jsonPath("$.data.list.length()").value(2));
    }

    // ==================================================================
    // 二、业务异常
    // ==================================================================

    @Test
    @DisplayName("业务异常按错误码映射 HTTP 状态与文案")
    void bizExceptionMappedToStatus() throws Exception {
        mockMvc.perform(get("/test/biz"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-40102"))
                .andExpect(jsonPath("$.message").value("可用余额不足"))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    @DisplayName("带字段明细的业务异常输出 data.fieldErrors")
    void bizExceptionWithFieldErrors() throws Exception {
        mockMvc.perform(get("/test/param-biz"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-10002"))
                .andExpect(jsonPath("$.data.fieldErrors[0].field").value("amount"))
                .andExpect(jsonPath("$.data.fieldErrors[0].message").value("捐赠金额不合法"));
    }

    // ==================================================================
    // 三、参数校验
    // ==================================================================

    @Test
    @DisplayName("请求体校验失败：400 + ERR-10002 + 中文提示字段明细")
    void requestBodyValidationFailure() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"targetAmountCent\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-10002"))
                .andExpect(jsonPath("$.message").value("参数校验未通过"))
                .andExpect(jsonPath("$.data.fieldErrors[*].field", hasItems("title", "targetAmountCent")))
                .andExpect(jsonPath("$.data.fieldErrors[*].message", hasItems("不能为空")));
    }

    @Test
    @DisplayName("缺少必填请求头：指向具体头名")
    void missingHeaderFailure() throws Exception {
        mockMvc.perform(get("/test/missing-header"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-10002"))
                .andExpect(jsonPath("$.data.fieldErrors[0].field").value("Idempotency-Key"));
    }

    @Test
    @DisplayName("JSON 语法错误：400 + ERR-10001")
    void malformedJsonFailure() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-10001"))
                .andExpect(jsonPath("$.message").value("请求参数格式错误"));
    }

    // ==================================================================
    // 四、路由与兜底
    // ==================================================================

    @Test
    @DisplayName("方法不支持：405 + ERR-10004")
    void methodNotAllowed() throws Exception {
        mockMvc.perform(post("/test/ok"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("ERR-10004"));
    }

    @Test
    @DisplayName("资源不存在：404 + ERR-10003")
    void resourceNotFound() throws Exception {
        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-10003"));
    }

    @Test
    @DisplayName("未预期异常：500 + ERR-10006，且不泄露堆栈与内部信息")
    void unexpectedExceptionIsSanitized() throws Exception {
        MvcResult result = mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("ERR-10006"))
                .andExpect(jsonPath("$.message").value("系统繁忙，请稍后重试"))
                .andReturn();

        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body)
                .doesNotContain("jdbc:mysql")
                .doesNotContain("IllegalStateException")
                .doesNotContain("at com.charitychain");
    }

    // ==================================================================
    // 测试专用端点
    // ==================================================================

    @RestController
    @RequestMapping("/test")
    static class TestEndpoint {

        @GetMapping("/ok")
        ApiResponse<Map<String, Object>> ok() {
            return ApiResponse.ok(Map.of("name", "山区儿童助学计划"));
        }

        @GetMapping("/page")
        ApiResponse<PageResult<String>> page() {
            return ApiResponse.ok(PageResult.of(List.of("a", "b"), 2, 10, 137));
        }

        @GetMapping("/biz")
        void biz() {
            throw new BizException(ErrorCode.BALANCE_NOT_ENOUGH);
        }

        @GetMapping("/param-biz")
        void paramBiz() {
            throw BizException.param("amount", "捐赠金额不合法");
        }

        @PostMapping("/validate")
        void validate(@Valid @RequestBody DemoRequest request) {
            // 校验通过即返回 200，无业务逻辑
        }

        @GetMapping("/missing-header")
        void missingHeader(@RequestHeader("Idempotency-Key") String idempotencyKey) {
            // 仅用于触发 MissingRequestHeaderException
        }

        @GetMapping("/not-found")
        void notFound() throws NoResourceFoundException {
            throw new NoResourceFoundException(HttpMethod.GET, "/test/missing");
        }

        @GetMapping("/boom")
        void boom() {
            throw new IllegalStateException("数据库连接失败：jdbc:mysql://127.0.0.1:3306/charity_chain?user=root");
        }
    }

    /** 校验用请求体：两个字段分别触发 @NotBlank 与 @Min。 */
    record DemoRequest(
            @NotBlank String title,
            @Min(1) long targetAmountCent) {
    }
}
