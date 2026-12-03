package com.charitychain.file.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** 魔数校验单元测试：验证「改扩展名」无法绕过白名单。 */
class MagicNumberCheckerTest {

    @Test
    @DisplayName("四种白名单扩展名的合法文件头均通过")
    void acceptsValidMagicNumbers() {
        assertThat(MagicNumberChecker.matches("png", concat(
                new byte[]{(byte) 0x89, 'P', 'N', 'G', (byte) 0x0D, (byte) 0x0A, (byte) 0x1A, (byte) 0x0A},
                new byte[64]))).isTrue();
        assertThat(MagicNumberChecker.matches("jpg", concat(
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}, new byte[64]))).isTrue();
        assertThat(MagicNumberChecker.matches("jpeg", concat(
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}, new byte[64]))).isTrue();
        assertThat(MagicNumberChecker.matches("webp", concat(
                "RIFF".getBytes(StandardCharsets.US_ASCII),
                new byte[]{0, 0, 0, 0},
                "WEBPVP8 ".getBytes(StandardCharsets.US_ASCII)))).isTrue();
        assertThat(MagicNumberChecker.matches("pdf",
                "%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII))).isTrue();
    }

    @Test
    @DisplayName("改扩展名：PNG 内容声明为 jpg 应被拒绝")
    void rejectsRenamedPngAsJpg() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 'P', 'N', 'G', (byte) 0x0D, (byte) 0x0A,
                (byte) 0x1A, (byte) 0x0A};
        assertThat(MagicNumberChecker.matches("jpg", pngHeader)).isFalse();
    }

    @Test
    @DisplayName("脚本伪装成图片：文本/HTML 内容一律拒绝")
    void rejectsScriptDisguisedAsImage() {
        byte[] script = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
        assertThat(MagicNumberChecker.matches("png", script)).isFalse();
        assertThat(MagicNumberChecker.matches("pdf", script)).isFalse();
        assertThat(MagicNumberChecker.matches("webp", script)).isFalse();
    }

    @Test
    @DisplayName("短文件、空文件与白名单外扩展名均拒绝")
    void rejectsTooShortAndUnknown() {
        assertThat(MagicNumberChecker.matches("png", new byte[]{1, 2, 3})).isFalse();
        assertThat(MagicNumberChecker.matches("png", new byte[0])).isFalse();
        assertThat(MagicNumberChecker.matches("exe", new byte[]{0x4D, 0x5A, 0, 0})).isFalse();
        assertThat(MagicNumberChecker.matches(null, new byte[64])).isFalse();
        assertThat(MagicNumberChecker.matches("png", null)).isFalse();
    }

    private static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] part : parts) {
            total += part.length;
        }
        byte[] out = new byte[total];
        int offset = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, out, offset, part.length);
            offset += part.length;
        }
        return out;
    }
}
