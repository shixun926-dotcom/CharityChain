package com.charitychain.file.controller;

import com.charitychain.audit.annotation.AuditLog;
import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.file.dto.DownloadedFile;
import com.charitychain.file.dto.FileVO;
import com.charitychain.file.service.FileStorageService;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 文件接口（API-74 上传 / API-75 下载预览）。
 *
 * <p>URL {@code /api/files/**} 不在 permitAll 列表里，由 SecurityConfig 的
 * {@code anyRequest().authenticated()} 拦截；「这条数据是不是他的」第二层校验
 * 在 {@link FileStorageService#download} 完成。</p>
 */
@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileStorageService fileStorageService;

    public FileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    /**
     * API-74 上传文件（multipart/form-data）。
     *
     * <p>{@code file} 声明为可选，让 Service 统一抛出带字段明细的
     * {@code ERR-10002}，而不是让 Spring 抛缺参异常走兜底 500。</p>
     */
    @AuditLog(action = "FILE_UPLOAD", resourceType = "FILE")
    @PostMapping
    public ApiResponse<FileVO> upload(@AuthenticationPrincipal LoginUser principal,
                                      @RequestParam(value = "bizType", required = false) String bizType,
                                      @RequestParam(value = "bizId", required = false) Long bizId,
                                      @RequestParam(value = "file", required = false) MultipartFile file) {
        FileVO vo = fileStorageService.upload(principal.userId(), bizType, bizId, file);
        return ApiResponse.ok(vo);
    }

    /** API-75 鉴权后流式返回文件本体。 */
    @GetMapping("/{id}")
    public ResponseEntity<ByteArrayResource> download(@AuthenticationPrincipal LoginUser principal,
                                                      @PathVariable Long id) {
        DownloadedFile downloaded = fileStorageService.download(
                principal.userId(), principal.roleCode(), id);
        // 文件名是服务端清洗过的（无 CRLF/路径分隔符），编码后放进响应头是安全的
        String encodedName = URLEncoder.encode(downloaded.originalName(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(downloaded.mimeType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + encodedName)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .contentLength(downloaded.content().length)
                .body(new ByteArrayResource(downloaded.content()));
    }
}
