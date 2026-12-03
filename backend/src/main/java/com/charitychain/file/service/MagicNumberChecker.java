package com.charitychain.file.service;

/**
 * 文件魔数（magic number）校验，设计文档 3.7「文件上传安全」第 2 条。
 *
 * <p>为什么必须校验魔数：扩展名和 Content-Type 都是客户端可控的，把
 * {@code evil.exe} 改名为 {@code evil.png} 即可绕过纯扩展名白名单。魔数是文件头的
 * 固定字节，无法靠改名伪造。</p>
 *
 * <p>本类只做<b>头部特征</b>校验，不做完整格式解析——学生项目不需要防构造恶意
 * 图片的复杂攻击，但要挡住「改扩展名上传脚本」这类最低成本的攻击。</p>
 */
public final class MagicNumberChecker {

    private MagicNumberChecker() {
    }

    /**
     * 判断文件头是否与声明的扩展名一致。
     *
     * @param ext   小写扩展名（不含点）
     * @param bytes 文件字节
     * @return 一致返回 true；扩展名不在白名单、文件过短、头部不匹配均返回 false
     */
    public static boolean matches(String ext, byte[] bytes) {
        if (ext == null || bytes == null || bytes.length < 4) {
            return false;
        }
        return switch (ext) {
            case "jpg", "jpeg" -> startsWith(bytes, 0xFF, 0xD8, 0xFF);
            case "png" -> startsWith(bytes, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A);
            case "webp" -> startsWithAscii(bytes, 0, "RIFF")
                    && bytes.length >= 12 && startsWithAscii(bytes, 8, "WEBP");
            case "pdf" -> startsWithAscii(bytes, 0, "%PDF-");
            default -> false;
        };
    }

    private static boolean startsWith(byte[] bytes, int... expected) {
        if (bytes.length < expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (bytes[i] != (byte) expected[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean startsWithAscii(byte[] bytes, int offset, String ascii) {
        if (bytes.length < offset + ascii.length()) {
            return false;
        }
        for (int i = 0; i < ascii.length(); i++) {
            if (bytes[offset + i] != (byte) ascii.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
