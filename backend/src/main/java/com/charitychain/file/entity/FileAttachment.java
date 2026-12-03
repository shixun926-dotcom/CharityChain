package com.charitychain.file.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 文件附件元数据，对应 {@code file_attachment} 表（设计文档 6.4 第 9 张表）。
 *
 * <p>{@code storedPath} 是相对存储根目录的内部路径，<b>绝不能出现在任何响应体里</b>
 * （F-SY-02：不暴露服务器绝对路径）。文件本体落在配置目录下的业务子目录，
 * 不在 Web 静态资源目录，无法被直接 URL 访问。</p>
 */
@TableName("file_attachment")
public class FileAttachment {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** PROJECT_COVER / EXPENSE_PROOF / PROGRESS_IMAGE / AVATAR。 */
    private String bizType;

    /** 业务主键，上传时可空，绑定后回填。 */
    private Long bizId;

    /** 原始文件名，仅用于展示，从不用于拼存储路径。 */
    private String originalName;

    /** 相对存储根目录的路径（如 EXPENSE_PROOF/uuid.pdf）。 */
    private String storedPath;

    private String ext;

    private String mimeType;

    private Long sizeBytes;

    /** 文件内容 SHA-256（小写 hex，64 位），可参与业务摘要计算。 */
    private String sha256;

    private Long uploadedBy;

    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getBizType() {
        return bizType;
    }

    public void setBizType(String bizType) {
        this.bizType = bizType;
    }

    public Long getBizId() {
        return bizId;
    }

    public void setBizId(Long bizId) {
        this.bizId = bizId;
    }

    public String getOriginalName() {
        return originalName;
    }

    public void setOriginalName(String originalName) {
        this.originalName = originalName;
    }

    public String getStoredPath() {
        return storedPath;
    }

    public void setStoredPath(String storedPath) {
        this.storedPath = storedPath;
    }

    public String getExt() {
        return ext;
    }

    public void setExt(String ext) {
        this.ext = ext;
    }

    public String getMimeType() {
        return mimeType;
    }

    public void setMimeType(String mimeType) {
        this.mimeType = mimeType;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(Long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public void setSha256(String sha256) {
        this.sha256 = sha256;
    }

    public Long getUploadedBy() {
        return uploadedBy;
    }

    public void setUploadedBy(Long uploadedBy) {
        this.uploadedBy = uploadedBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
