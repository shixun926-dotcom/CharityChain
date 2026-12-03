package com.charitychain.chain.controller;

import com.charitychain.chain.dto.VerifyVO;
import com.charitychain.chain.service.ChainQueryService;
import com.charitychain.chain.service.ChainVerifyService;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.config.JacksonConfig;
import com.charitychain.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 控制器契约测试：断言前端实际拿到的 JSON 字段名与四种 result 值。
 *
 * <p>用 standalone MockMvc（同 GlobalExceptionHandlerTest），避免 @WebMvcTest
 * 扫描全部 Controller 拖入持久层依赖。</p>
 */
class ChainControllerContractTest {

    private ChainVerifyService verifyService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ChainQueryService queryService = mock(ChainQueryService.class);
        verifyService = mock(ChainVerifyService.class);
        Jackson2ObjectMapperBuilder builder = Jackson2ObjectMapperBuilder.json();
        new JacksonConfig().charityChainJacksonCustomizer().customize(builder);
        mockMvc = MockMvcBuilders.standaloneSetup(new ChainController(queryService, verifyService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(builder.build()))
                .build();
    }

    @Test
    @DisplayName("API-62 响应字段名与前端 Verify.vue 一致")
    void verifyContract() throws Exception {
        VerifyVO vo = VerifyVO.matched("DONATION", "DNT20261202000137",
                "a".repeat(64), "a".repeat(64),
                LocalDateTime.of(2026, 12, 2, 4, 31, 14),
                LocalDateTime.of(2026, 12, 2, 4, 35, 0));
        when(verifyService.verify(any(RecordType.class), anyString())).thenReturn(vo);

        mockMvc.perform(get("/api/chain/verify")
                        .param("recordType", "DONATION")
                        .param("bizNo", "DNT20261202000137"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.result").value("MATCHED"))
                .andExpect(jsonPath("$.data.recordType").value("DONATION"))
                .andExpect(jsonPath("$.data.bizNo").value("DNT20261202000137"))
                .andExpect(jsonPath("$.data.offChainDigest").value("0x" + "a".repeat(64)))
                .andExpect(jsonPath("$.data.onChainDigest").value("0x" + "a".repeat(64)))
                .andExpect(jsonPath("$.data.checkedAt").value("2026-12-02T04:35:00Z"));
    }

    @Test
    @DisplayName("API-62 非法 recordType 返回 ERR-10002 参数错误")
    void invalidRecordType() throws Exception {
        mockMvc.perform(get("/api/chain/verify")
                        .param("recordType", "INVALID")
                        .param("bizNo", "DNT20261202000137"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-10002"));
    }
}
