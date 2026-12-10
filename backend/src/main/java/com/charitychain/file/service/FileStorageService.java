package com.charitychain.file.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.constant.UserRole;
import com.charitychain.common.exception.BizException;
import com.charitychain.file.dto.DownloadedFile;
import com.charitychain.file.dto.FileVO;
import com.charitychain.file.entity.FileAttachment;
import com.charitychain.file.mapper.FileAttachmentMapper;
import com.charitychain.file.properties.FileStorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 文件上传与下载（API-74/75，设计文档 3.7 的 F-SY-01/02）。
 *
 * <p>六条安全约束逐条落地：</p>
 * <ol>
 *   <li>扩展名白名单——<b>不信任 Content-Type</b>，客户端可伪造；</li>
 *   <li>魔数与扩展名一致——挡住「改扩展名上传脚本」；</li>
 *   <li>重命名 UUID + 原扩展名——用户文件名只用于展示，不参与路径拼接；</li>
 *   <li>存储于配置目录（默认 ./uploads），不在 Web 静态目录，无法直接 URL 访问；</li>
 *   <li>下载按业务归属鉴权 + 路径穿越校验（拒绝 {@code ..}、绝对路径、盘符）；</li>
 *   <li>图片重新编码列为可选项，本实现不做——见类末尾说明。</li>
 * </ol>
 *
 * <p>写入顺序是「先落盘、后插库」，插库失败时补偿删除文件；反过来会留下
 * 指向不存在文件的数据库记录，用户下载时才发现文件没了。</p>
 */
@Service
public class FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);

    /** 扩展名 → 白名单 MIME。键必须小写。 */
    private static final Map<String, String> MIME_BY_EXT = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp",
            "pdf", "application/pdf");

    /** 业务类型白名单，与 file_attachment.biz_type 注释一致。 */
    private static final Set<String> BIZ_TYPES = Set.of(
            "PROJECT_COVER", "EXPENSE_PROOF", "PROGRESS_IMAGE", "AVATAR");

    /**
     * 登录用户即可查看的业务类型：项目封面、进度图片、头像都要在前台展示。
     * EXPENSE_PROOF 不在此列——证明材料仅上传者本人与管理员可下载（F-SY-02）。
     */
    private static final Set<String> PUBLIC_READ_BIZ_TYPES = Set.of(
            "PROJECT_COVER", "PROGRESS_IMAGE", "AVATAR");

    private final FileAttachmentMapper mapper;
    private final FileStorageProperties properties;

    public FileStorageService(FileAttachmentMapper mapper, FileStorageProperties properties) {
        this.mapper = mapper;
        this.properties = properties;
    }

    /**
     * API-74 上传文件。
     *
     * @param uploaderId 当前登录用户
     * @param bizTypeRaw 业务类型，大小写不敏感
     * @param bizId      业务主键，可空（上传时业务记录尚未创建）
     * @param file       上传内容
     */
    public FileVO upload(Long uploaderId, String bizTypeRaw, Long bizId, MultipartFile file) {
        String bizType = requireBizType(bizTypeRaw);
        if (file == null || file.isEmpty()) {
            throw BizException.param("file", "文件不能为空");
        }

        String originalName = sanitizeOriginalName(file.getOriginalFilename());
        String ext = extension(originalName);
        String mimeType = MIME_BY_EXT.get(ext);
        if (mimeType == null) {
            throw new BizException(ErrorCode.FILE_TYPE_NOT_SUPPORTED,
                    "仅支持 jpg/jpeg/png/webp/pdf 格式");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BizException(ErrorCode.SYSTEM_BUSY, "读取上传文件失败", ex);
        }
        if (bytes.length == 0) {
            throw BizException.param("file", "文件内容为空");
        }
        if (bytes.length > properties.getMaxBytes()) {
            throw new BizException(ErrorCode.FILE_TOO_LARGE,
                    "文件超过 " + (properties.getMaxBytes() / 1024 / 1024) + "MB");
        }
        if (!MagicNumberChecker.matches(ext, bytes)) {
            throw new BizException(ErrorCode.FILE_CONTENT_MISMATCH,
                    "文件内容与声明的类型不符");
        }

        String sha256 = sha256(bytes);
        // 用户文件名完全不参与路径；业务类型来自白名单，天然无 ..
        String storedPath = bizType + "/" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path target = safeResolve(storedPath, false);

        FileAttachment record = new FileAttachment();
        record.setBizType(bizType);
        record.setBizId(bizId);
        record.setOriginalName(originalName);
        record.setStoredPath(storedPath);
        record.setExt(ext);
        record.setMimeType(mimeType);
        record.setSizeBytes((long) bytes.length);
        record.setSha256(sha256);
        record.setUploadedBy(uploaderId);
        record.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));

        try {
            Files.createDirectories(target.getParent());
            // CREATE_NEW：UUID 碰撞时宁可失败，也不静默覆盖别人的文件
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
        } catch (IOException ex) {
            throw new BizException(ErrorCode.SYSTEM_BUSY, "文件写入失败", ex);
        }

        try {
            mapper.insert(record);
        } catch (RuntimeException ex) {
            // 补偿：数据库失败时删除已落盘文件，避免孤儿文件
            try {
                Files.deleteIfExists(target);
            } catch (IOException cleanup) {
                log.error("清理孤儿文件失败 path={}", target, cleanup);
            }
            throw ex;
        }
        return FileVO.of(record);
    }

    /**
     * API-75 下载/预览。
     *
     * @param downloaderId 当前登录用户
     * @param roleCode     当前用户角色（用于管理员放行）
     * @param id           文件主键
     */
    public DownloadedFile download(Long downloaderId, String roleCode, Long id) {
        FileAttachment record = mapper.selectById(id);
        if (record == null) {
            throw new BizException(ErrorCode.RESOURCE_NOT_FOUND, "文件不存在");
        }
        checkDownloadPermission(downloaderId, roleCode, record);

        Path source = safeResolve(record.getStoredPath(), true);
        if (!Files.isRegularFile(source)) {
            throw new BizException(ErrorCode.RESOURCE_NOT_FOUND, "文件本体已丢失");
        }
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(source);
        } catch (IOException ex) {
            throw new BizException(ErrorCode.SYSTEM_BUSY, "读取文件失败", ex);
        }
        return new DownloadedFile(bytes, record.getMimeType(),
                record.getOriginalName(), record.getExt());
    }

    /**
     * 把文件绑定到业务记录（供后续业务模块调用，不是 HTTP 接口）。
     * 只允许上传者本人或管理员绑定，避免把别人的文件挂到自己的业务上。
     */
    public void bind(Long operatorId, String roleCode, Long fileId, String bizTypeRaw, Long bizId) {
        String bizType = requireBizType(bizTypeRaw);
        if (bizId == null || bizId <= 0) {
            throw BizException.param("bizId", "业务主键必须为正数");
        }
        FileAttachment record = mapper.selectById(fileId);
        if (record == null) {
            throw new BizException(ErrorCode.RESOURCE_NOT_FOUND, "文件不存在");
        }
        boolean admin = isAdmin(roleCode);
        if (!admin && !Objects.equals(operatorId, record.getUploadedBy())) {
            throw new BizException(ErrorCode.FILE_FORBIDDEN);
        }
        if (!bizType.equals(record.getBizType())) {
            throw new BizException(ErrorCode.FILE_CONTENT_MISMATCH, "文件业务类型不匹配");
        }
        record.setBizId(bizId);
        mapper.updateById(record);
    }

    /**
     * 取一个「尚未绑定业务」的附件，供业务创建前校验（如支出凭证）。
     *
     * <p>为什么需要这个只读方法：{@link #bind} 会把 {@code bizId} 直接覆盖写入，
     * 若业务层不在绑定前校验归属，一个已挂在别人支出上的文件可以被再次绑定，
     * 造成「两笔支出共用一张凭证」。这里把四条校验前置：
     * 文件存在、上传者是本人、业务类型匹配、尚未绑定。</p>
     *
     * @param fileId     文件主键
     * @param uploaderId 当前操作人（必须是上传者本人）
     * @param bizTypeRaw 业务类型（白名单内）
     */
    public FileAttachment requireUnbound(Long fileId, Long uploaderId, String bizTypeRaw) {
        String bizType = requireBizType(bizTypeRaw);
        if (fileId == null || fileId <= 0) {
            throw BizException.param("proofFileId", "凭证文件无效");
        }
        FileAttachment record = mapper.selectById(fileId);
        if (record == null) {
            throw new BizException(ErrorCode.RESOURCE_NOT_FOUND, "凭证文件不存在，请重新上传");
        }
        if (!Objects.equals(uploaderId, record.getUploadedBy())) {
            // 不能把别人上传的文件挂到自己的业务上
            throw new BizException(ErrorCode.FILE_FORBIDDEN, "只能使用本人上传的凭证文件");
        }
        if (!bizType.equals(record.getBizType())) {
            throw new BizException(ErrorCode.FILE_CONTENT_MISMATCH, "文件业务类型不匹配");
        }
        if (record.getBizId() != null) {
            throw BizException.param("proofFileId", "该文件已绑定其他记录，请重新上传");
        }
        return record;
    }

    /**
     * 批量取已绑定到业务记录的文件（返回 bizId → 附件）。
     *
     * <p>用于列表页装配凭证信息，避免逐行查库（N+1）。</p>
     */
    public Map<Long, FileAttachment> findBound(String bizTypeRaw, Collection<Long> bizIds) {
        if (bizIds == null || bizIds.isEmpty()) {
            return Map.of();
        }
        String bizType = requireBizType(bizTypeRaw);
        List<FileAttachment> files = mapper.selectList(new LambdaQueryWrapper<FileAttachment>()
                .eq(FileAttachment::getBizType, bizType)
                .in(FileAttachment::getBizId, bizIds));
        Map<Long, FileAttachment> result = new HashMap<>();
        for (FileAttachment file : files) {
            result.putIfAbsent(file.getBizId(), file);
        }
        return result;
    }

    // ------------------------------------------------------------------

    private void checkDownloadPermission(Long downloaderId, String roleCode, FileAttachment record) {
        if (isAdmin(roleCode)) {
            return;
        }
        if (Objects.equals(downloaderId, record.getUploadedBy())) {
            return;
        }
        if (PUBLIC_READ_BIZ_TYPES.contains(record.getBizType())) {
            return;
        }
        throw new BizException(ErrorCode.FILE_FORBIDDEN);
    }

    private boolean isAdmin(String roleCode) {
        return UserRole.PLATFORM_ADMIN.name().equals(roleCode)
                || UserRole.SYS_ADMIN.name().equals(roleCode);
    }

    private String requireBizType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BizException.param("bizType", "业务类型不能为空");
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!BIZ_TYPES.contains(value)) {
            throw BizException.param("bizType", "业务类型必须是 "
                    + "PROJECT_COVER/EXPENSE_PROOF/PROGRESS_IMAGE/AVATAR 之一");
        }
        return value;
    }

    /**
     * 清洗用户提供的文件名：去路径、去控制字符、限长。
     * 清洗后仅用于展示与取扩展名，绝不用于拼存储路径。
     */
    private String sanitizeOriginalName(String raw) {
        if (raw == null || raw.isBlank()) {
            return "unnamed";
        }
        String name = raw.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        // 去掉 CRLF 等控制字符，防止响应头注入
        name = name.replaceAll("[\\x00-\\x1F\\x7F]", "_").trim();
        if (name.length() > 255) {
            name = name.substring(name.length() - 255);
        }
        return name.isEmpty() ? "unnamed" : name;
    }

    private String extension(String originalName) {
        int dot = originalName.lastIndexOf('.');
        if (dot < 0 || dot == originalName.length() - 1) {
            return "";
        }
        return originalName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 路径解析 + 穿越校验。
     *
     * <p>{@code ..}、绝对路径、Windows 盘符和反斜杠一律拒绝；解析后仍用
     * {@code startsWith(root)} 兜底，确保最终路径落在存储根目录内。</p>
     */
    private Path safeResolve(String storedPath, boolean mustExist) {
        if (storedPath == null || storedPath.isBlank()) {
            throw new BizException(ErrorCode.RESOURCE_NOT_FOUND, "文件路径为空");
        }
        if (storedPath.contains("..") || storedPath.contains("\\")
                || storedPath.startsWith("/") || storedPath.charAt(0) == '/'
                || storedPath.matches("^[A-Za-z]:.*")) {
            throw new BizException(ErrorCode.FILE_FORBIDDEN, "非法文件路径");
        }
        Path root = properties.root();
        Path target = root.resolve(storedPath).normalize();
        if (!target.startsWith(root)) {
            throw new BizException(ErrorCode.FILE_FORBIDDEN, "非法文件路径");
        }
        if (mustExist && !Files.isRegularFile(target)) {
            throw new BizException(ErrorCode.RESOURCE_NOT_FOUND, "文件不存在");
        }
        return target;
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            // JPA 规范保证 JDK 必须提供 SHA-256，走到这里说明 JDK 被裁剪过
            throw new IllegalStateException("JDK 不支持 SHA-256", ex);
        }
    }

    /*
     * 关于「图片重新编码」（文档列为可选）：本实现不做。
     * 原因是引入 Thumbnailator/ImageIO 重编码会带来额外依赖与内存开销，
     * 而我们的白名单不含 SVG/HTML，图片内嵌脚本的风险已被魔数校验 + 白名单
     * MIME（nosniff 响应头）兜住。若后续允许 SVG，必须重新评估这一项。
     */
}
