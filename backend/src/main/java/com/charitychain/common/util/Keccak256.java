package com.charitychain.common.util;

import org.bouncycastle.crypto.digests.KeccakDigest;

/**
 * keccak-256（以太坊使用的 variant，区别于 SHA3-256 的填充方式）。
 *
 * <p>全项目只有两处用到它，且都必须走本类，禁止各模块自行引库实现：</p>
 * <ul>
 *   <li>链上记录键 {@code recordKey = keccak256(bizNo)}（合约与链下同口径，见文档 5.3.1）；</li>
 *   <li>捐赠人派生地址 {@code donorRef = keccak256("CC_DONOR_V1" ++ userId)} 的低 20 字节
 *       （文档 5.3.1，匿名标识，不是钱包）。</li>
 * </ul>
 *
 * <p>实现基于 BouncyCastle 的 {@link KeccakDigest}——阶段三引入 Web3j 后，
 * Web3j 底层同样依赖 BC，不会引入第二份实现。</p>
 */
public final class Keccak256 {

    private static final int BIT_LENGTH = 256;

    private Keccak256() {
    }

    /** 对原始字节计算 keccak-256，返回 32 字节。 */
    public static byte[] hash(byte[] input) {
        KeccakDigest digest = new KeccakDigest(BIT_LENGTH);
        digest.update(input, 0, input.length);
        byte[] out = new byte[BIT_LENGTH / 8];
        digest.doFinal(out, 0);
        return out;
    }

    /** 对 UTF-8 字符串计算 keccak-256，返回小写 hex（无 0x 前缀）。 */
    public static String hashHex(String input) {
        return HexFormatCompat.format(hash(input.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    /** 小写 hex 输出（JDK 17 无 HexFormat.of().formatHex 大小写问题，这里统一小写）。 */
    private static final class HexFormatCompat {
        private static final char[] DIGITS = "0123456789abcdef".toCharArray();

        static String format(byte[] bytes) {
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(DIGITS[(b >> 4) & 0x0f]).append(DIGITS[b & 0x0f]);
            }
            return sb.toString();
        }
    }
}
