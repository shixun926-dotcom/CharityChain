package com.charitychain.file.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

/**
 * 文件存储配置（前缀 {@code app.file}，由 {@code @ConfigurationPropertiesScan} 自动注册）。
 *
 * <p>默认值刻意指向 {@code ./uploads} 这一非 Web 静态目录：Spring Boot 只把
 * {@code classpath:/static} 等目录暴露为静态资源，应用工作目录下的 uploads 无法被
 * 直接 URL 访问（F-SY-01 第 4 条）。生产环境用 {@code APP_FILE_STORAGE_DIR} 指向
 * 独立挂载盘，避免应用重启或重新部署时丢文件。</p>
 */
@ConfigurationProperties(prefix = "app.file")
public class FileStorageProperties {

    /** 存储根目录，相对路径按应用工作目录解析。 */
    private String storageDir = "./uploads";

    /** 单文件上限，与 {@code ck_file_size} 的 5242880 一致。 */
    private long maxBytes = 5L * 1024 * 1024;

    public String getStorageDir() {
        return storageDir;
    }

    public void setStorageDir(String storageDir) {
        this.storageDir = storageDir;
    }

    public long getMaxBytes() {
        return maxBytes;
    }

    public void setMaxBytes(long maxBytes) {
        this.maxBytes = maxBytes;
    }

    /** 解析为绝对路径并归一化，供路径穿越校验使用。 */
    public Path root() {
        return Path.of(storageDir).toAbsolutePath().normalize();
    }
}
