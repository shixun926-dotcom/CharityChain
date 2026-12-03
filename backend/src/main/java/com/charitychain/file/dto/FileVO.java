package com.charitychain.file.dto;

import com.charitychain.file.entity.FileAttachment;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 文件视图（API-74 上传响应）。
 *
 * <p><b>刻意不含 {@code storedPath}</b>：内部存储路径属于服务器信息，
 * 一旦返回，攻击者就能据此猜测目录结构（F-SY-02）。</p>
 *
 * @param id           文件主键，下载时用
 * @param bizType      业务类型
 * @param bizId        业务主键（上传时可空）
 * @param originalName 原始文件名，仅展示
 * @param ext          小写扩展名
 * @param mimeType     按白名单映射的 MIME，不信任客户端 Content-Type
 * @param sizeBytes    字节数
 * @param sha256       文件内容摘要
 * @param uploadedAt   上传时间（ISO-8601，UTC）
 */
public record FileVO(
        Long id,
        String bizType,
        Long bizId,
        String originalName,
        String ext,
        String mimeType,
        Long sizeBytes,
        String sha256,
        String uploadedAt
) {

    public static FileVO of(FileAttachment file) {
        return new FileVO(
                file.getId(), file.getBizType(), file.getBizId(), file.getOriginalName(),
                file.getExt(), file.getMimeType(), file.getSizeBytes(), file.getSha256(),
                iso(file.getCreatedAt()));
    }

    private static String iso(LocalDateTime time) {
        return time == null ? null : time.atOffset(ZoneOffset.UTC).toString();
    }
}
