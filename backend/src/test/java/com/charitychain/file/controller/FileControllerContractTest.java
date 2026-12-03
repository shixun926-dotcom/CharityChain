package com.charitychain.file.controller;

import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.config.JacksonConfig;
import com.charitychain.common.exception.BizException;
import com.charitychain.common.exception.GlobalExceptionHandler;
import com.charitychain.file.dto.DownloadedFile;
import com.charitychain.file.dto.FileVO;
import com.charitychain.file.service.FileStorageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.ResourceHttpMessageConverter;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 文件接口契约测试：断言前端实际收到的 JSON 字段与下载响应头。
 *
 * <p>沿用 standalone MockMvc（同 ChainControllerContractTest），不拖入 Spring 上下文。
 * {@code @AuthenticationPrincipal} 由 {@link AuthenticationPrincipalArgumentResolver} 解析。</p>
 */
class FileControllerContractTest {

    private FileStorageService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(FileStorageService.class);
        Jackson2ObjectMapperBuilder builder = Jackson2ObjectMapperBuilder.json();
        new JacksonConfig().charityChainJacksonCustomizer().customize(builder);
        mockMvc = MockMvcBuilders.standaloneSetup(new FileController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                // ByteArrayResource 需要 ResourceHttpMessageConverter（真实 Boot 会自动注册）
                .setMessageConverters(
                        new MappingJackson2HttpMessageConverter(builder.build()),
                        new ResourceHttpMessageConverter())
                .build();
        LoginUser user = new LoginUser(7L, "org_xinghuo", "星火公益", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("API-74 上传响应字段与 FileVO 一致，且不含内部存储路径")
    void uploadContract() throws Exception {
        FileVO vo = new FileVO(9L, "EXPENSE_PROOF", 42L, "发票.pdf", "pdf",
                "application/pdf", 12L, "a".repeat(64), "2026-12-03T04:00:00Z");
        when(service.upload(eq(7L), anyString(), any(), any())).thenReturn(vo);

        mockMvc.perform(multipart("/api/files")
                        .file(new MockMultipartFile("file", "发票.pdf", "application/pdf",
                                "%PDF-1.4".getBytes(StandardCharsets.US_ASCII)))
                        .param("bizType", "EXPENSE_PROOF")
                        .param("bizId", "42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.id").value(9))
                .andExpect(jsonPath("$.data.bizType").value("EXPENSE_PROOF"))
                .andExpect(jsonPath("$.data.sha256").value("a".repeat(64)))
                .andExpect(jsonPath("$.data.storedPath").doesNotExist());
    }

    @Test
    @DisplayName("API-74 不传文件返回 ERR-10002 + 字段明细，而不是兜底 500")
    void uploadWithoutFile() throws Exception {
        when(service.upload(any(), anyString(), any(), any()))
                .thenThrow(BizException.param("file", "文件不能为空"));
        mockMvc.perform(multipart("/api/files").param("bizType", "AVATAR"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-10002"))
                .andExpect(jsonPath("$.data.fieldErrors[0].field").value("file"));
    }

    @Test
    @DisplayName("API-74 超限错误按 413 + ERR-50002 返回")
    void uploadTooLarge() throws Exception {
        when(service.upload(any(), anyString(), any(), any()))
                .thenThrow(new BizException(ErrorCode.FILE_TOO_LARGE));
        mockMvc.perform(multipart("/api/files")
                        .file(new MockMultipartFile("file", "big.png", "image/png", new byte[16]))
                        .param("bizType", "AVATAR"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("ERR-50002"));
    }

    @Test
    @DisplayName("API-75 下载：流式字节 + nosniff + no-store + 白名单 MIME")
    void downloadContract() throws Exception {
        byte[] content = "%PDF-1.4".getBytes(StandardCharsets.US_ASCII);
        when(service.download(7L, "ORG", 9L))
                .thenReturn(new DownloadedFile(content, "application/pdf", "发票.pdf", "pdf"));

        mockMvc.perform(get("/api/files/9"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(content))
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("filename*=UTF-8''")));
    }

    @Test
    @DisplayName("API-75 越权下载返回 403 + ERR-50004，不泄露文件是否存在")
    void downloadForbidden() throws Exception {
        when(service.download(anyLong(), anyString(), anyLong()))
                .thenThrow(new BizException(ErrorCode.FILE_FORBIDDEN));
        mockMvc.perform(get("/api/files/9"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-50004"));
    }
}
