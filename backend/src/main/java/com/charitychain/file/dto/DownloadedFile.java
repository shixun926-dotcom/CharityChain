package com.charitychain.file.dto;

/**
 * 下载结果：文件字节 + 按白名单映射的安全响应头信息。
 *
 * <p>{@code mimeType} 来自服务端白名单映射，不是客户端上传时的 Content-Type；
 * 否则攻击者上传 HTML 时声明 {@code image/png}，浏览器按 HTML 渲染即形成存储型 XSS。</p>
 */
public record DownloadedFile(
        byte[] content,
        String mimeType,
        String originalName,
        String ext
) {
}
