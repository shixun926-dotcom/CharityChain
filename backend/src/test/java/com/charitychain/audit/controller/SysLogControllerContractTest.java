package com.charitychain.audit.controller;

import com.charitychain.audit.dto.OperationLogVO;
import com.charitychain.audit.service.OperationLogService;
import com.charitychain.common.api.PageResult;
import com.charitychain.common.config.JacksonConfig;
import com.charitychain.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API-76 契约测试：断言前端实际收到的 JSON 字段名。 */
class SysLogControllerContractTest {

    private OperationLogService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(OperationLogService.class);
        Jackson2ObjectMapperBuilder builder = Jackson2ObjectMapperBuilder.json();
        new JacksonConfig().charityChainJacksonCustomizer().customize(builder);
        mockMvc = MockMvcBuilders.standaloneSetup(new SysLogController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(builder.build()))
                .build();
    }

    @Test
    @DisplayName("API-76 响应字段与 OperationLogVO 一致")
    void listContract() throws Exception {
        OperationLogVO vo = new OperationLogVO(1L, 7L, "org_xinghuo", "ORG",
                "DONATION_CREATE", "DONATION", null, "POST", "/api/donations",
                "trace-0001", "203.0.113.9", true, null, "amount=500000", 12,
                "2026-12-03T12:00:00+08:00");
        when(service.list(any())).thenReturn(PageResult.of(List.of(vo), 1, 10, 1));

        mockMvc.perform(get("/api/sys/logs").param("action", "DONATION_CREATE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.list[0].action").value("DONATION_CREATE"))
                .andExpect(jsonPath("$.data.list[0].requestId").value("trace-0001"))
                .andExpect(jsonPath("$.data.list[0].success").value(true))
                .andExpect(jsonPath("$.data.list[0].detail").value("amount=500000"))
                .andExpect(jsonPath("$.data.list[0].createdAt").value("2026-12-03T12:00:00+08:00"))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    @DisplayName("API-76 分页越界返回 ERR-10002")
    void rejectsBadPagination() throws Exception {
        mockMvc.perform(get("/api/sys/logs").param("page", "0").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-10002"));
    }
}
