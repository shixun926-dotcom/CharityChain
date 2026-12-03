package com.charitychain.file.service;

import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.exception.BizException;
import com.charitychain.file.dto.DownloadedFile;
import com.charitychain.file.dto.FileVO;
import com.charitychain.file.entity.FileAttachment;
import com.charitychain.file.mapper.FileAttachmentMapper;
import com.charitychain.file.properties.FileStorageProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 文件上传服务测试：逐条覆盖设计文档 3.7 的六条安全要求。 */
class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    private FileAttachmentMapper mapper;
    private FileStorageProperties properties;
    private FileStorageService service;

    private static final byte[] PNG = HexFormat.of().parseHex(
            "89504e470d0a1a0a0000000d4948445200000001000000010806000000");
    private static final byte[] PDF = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF\n"
            .getBytes(StandardCharsets.US_ASCII);

    @BeforeEach
    void setUp() {
        mapper = mock(FileAttachmentMapper.class);
        properties = new FileStorageProperties();
        properties.setStorageDir(tempDir.toString());
        service = new FileStorageService(mapper, properties);
        when(mapper.insert(any(FileAttachment.class))).thenAnswer(inv -> {
            FileAttachment record = inv.getArgument(0);
            record.setId(1001L);
            return 1;
        });
    }

    @Test
    @DisplayName("上传成功：UUID 重命名 + 业务分目录 + SHA-256 + 白名单 MIME")
    void uploadStoresSafely() throws Exception {
        FileVO vo = service.upload(7L, "expense_proof", 42L,
                new MockMultipartFile("file", "C:\\fakepath\\采购发票.pdf", "application/x-msdownload", PDF));

        assertThat(vo.id()).isEqualTo(1001L);
        assertThat(vo.bizType()).isEqualTo("EXPENSE_PROOF");   // 大小写归一
        assertThat(vo.ext()).isEqualTo("pdf");
        assertThat(vo.mimeType()).isEqualTo("application/pdf"); // 不信任客户端 Content-Type
        assertThat(vo.originalName()).isEqualTo("采购发票.pdf"); // 去路径后仅作展示
        assertThat(vo.sha256()).hasSize(64).matches("[0-9a-f]{64}");
        assertThat(vo.uploadedAt()).isNotBlank();

        // 关键断言：存储路径不含用户文件名，且按业务类型隔离
        var captor = org.mockito.ArgumentCaptor.forClass(FileAttachment.class);
        verify(mapper).insert(captor.capture());
        FileAttachment saved = captor.getValue();
        assertThat(saved.getStoredPath()).startsWith("EXPENSE_PROOF/").endsWith(".pdf");
        assertThat(saved.getStoredPath()).doesNotContain("采购发票");
        assertThat(Files.isRegularFile(tempDir.resolve(saved.getStoredPath()))).isTrue();
    }

    @Test
    @DisplayName("上传：扩展名白名单外的脚本被拒绝（ERR-50001）")
    void rejectsDisallowedExtension() {
        MockMultipartFile file = new MockMultipartFile("file", "shell.exe",
                "image/png", new byte[]{'M', 'Z', 0, 0});
        assertThatThrownBy(() -> service.upload(7L, "AVATAR", null, file))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FILE_TYPE_NOT_SUPPORTED));
    }

    @Test
    @DisplayName("上传：扩展名是 png 但内容是脚本，被魔数校验拒绝（ERR-50003）")
    void rejectsMagicMismatch() {
        MockMultipartFile file = new MockMultipartFile("file", "script.png",
                "image/png", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.upload(7L, "PROJECT_COVER", null, file))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FILE_CONTENT_MISMATCH));
    }

    @Test
    @DisplayName("上传：超过上限被拒绝（ERR-50002），且不留残留文件")
    void rejectsOversize() throws Exception {
        properties.setMaxBytes(PNG.length - 1);
        MockMultipartFile file = new MockMultipartFile("file", "big.png", "image/png", PNG);
        assertThatThrownBy(() -> service.upload(7L, "PROJECT_COVER", null, file))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FILE_TOO_LARGE));
        try (var files = Files.walk(tempDir)) {
            assertThat(files.filter(Files::isRegularFile).count()).isZero();
        }
    }

    @Test
    @DisplayName("上传：非法业务类型被拒绝")
    void rejectsIllegalBizType() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", PNG);
        assertThatThrownBy(() -> service.upload(7L, "../../etc", null, file))
                .isInstanceOf(BizException.class);
    }

    @Test
    @DisplayName("下载：上传者本人与管理员可下载证明材料，其他用户被拒（ERR-50004）")
    void downloadPermission() throws Exception {
        FileAttachment proof = proofRecord("EXPENSE_PROOF/secret.pdf");
        Files.createDirectories(tempDir.resolve("EXPENSE_PROOF"));
        Files.write(tempDir.resolve("EXPENSE_PROOF/secret.pdf"), PDF);
        when(mapper.selectById(1001L)).thenReturn(proof);

        DownloadedFile own = service.download(7L, "ORG", 1001L);
        assertThat(own.content()).isEqualTo(PDF);
        assertThat(own.mimeType()).isEqualTo("application/pdf");
        assertThat(service.download(99L, "SYS_ADMIN", 1001L).content()).isEqualTo(PDF);

        assertThatThrownBy(() -> service.download(8L, "USER", 1001L))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FILE_FORBIDDEN));
    }

    @Test
    @DisplayName("下载：项目封面等公开类型，任意登录用户可读")
    void publicTypesReadableByAnyLoginUser() throws Exception {
        FileAttachment cover = proofRecord("PROJECT_COVER/cover.png");
        cover.setBizType("PROJECT_COVER");
        Files.createDirectories(tempDir.resolve("PROJECT_COVER"));
        Files.write(tempDir.resolve("PROJECT_COVER/cover.png"), PNG);
        when(mapper.selectById(1001L)).thenReturn(cover);

        assertThat(service.download(999L, "USER", 1001L).content()).isEqualTo(PNG);
    }

    @Test
    @DisplayName("下载：数据库路径被篡改为 ../ 时拒绝（路径穿越防护）")
    void rejectsPathTraversal() throws Exception {
        Files.write(tempDir.getParent().resolve("secret-outside.txt"), "sensitive".getBytes(StandardCharsets.UTF_8));
        FileAttachment evil = proofRecord("../secret-outside.txt");
        when(mapper.selectById(1001L)).thenReturn(evil);

        assertThatThrownBy(() -> service.download(7L, "ORG", 1001L))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FILE_FORBIDDEN));
    }

    @Test
    @DisplayName("绑定：非上传者不可绑定，业务类型不符不可绑定")
    void bindRestrictions() {
        FileAttachment proof = proofRecord("EXPENSE_PROOF/a.pdf");
        when(mapper.selectById(1001L)).thenReturn(proof);

        assertThatThrownBy(() -> service.bind(8L, "USER", 1001L, "EXPENSE_PROOF", 42L))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FILE_FORBIDDEN));
        assertThatThrownBy(() -> service.bind(7L, "ORG", 1001L, "PROJECT_COVER", 42L))
                .isInstanceOfSatisfying(BizException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FILE_CONTENT_MISMATCH));

        service.bind(7L, "ORG", 1001L, "EXPENSE_PROOF", 42L);
        assertThat(proof.getBizId()).isEqualTo(42L);
        verify(mapper).updateById(proof);
    }

    private FileAttachment proofRecord(String storedPath) {
        FileAttachment record = new FileAttachment();
        record.setId(1001L);
        record.setBizType("EXPENSE_PROOF");
        record.setUploadedBy(7L);
        record.setStoredPath(storedPath);
        record.setOriginalName("发票.pdf");
        record.setExt("pdf");
        record.setMimeType("application/pdf");
        record.setSha256("a".repeat(64));
        record.setSizeBytes((long) PDF.length);
        record.setCreatedAt(LocalDateTime.now());
        return record;
    }
}
