package com.charitychain.common.util;

import com.charitychain.common.exception.BizException;

/**
 * 捐赠人派生地址（文档 5.3.1）：
 *
 * <pre>
 * donorRef = address(uint160(uint256(keccak256(abi.encodePacked("CC_DONOR_V1", userId)))))
 * </pre>
 *
 * <p>即 keccak256( ASCII("CC_DONOR_V1") ++ uint256(userId) ) 的<b>低 20 字节</b>，
 * 输出为小写 {@code 0x} + 40 位 hex。</p>
 *
 * <p>三条纪律（对应文档 5.2「链上/链下数据边界」）：</p>
 * <ul>
 *   <li>userId 一旦用于派生就不可更换——地址会出现在摘要里，换口径等于篡改全部历史记录；</li>
 *   <li>这是匿名标识，不是钱包，不能收发资产；</li>
 *   <li>同一 userId 永远得到同一地址，链上借此区分不同捐赠者而不泄露身份。</li>
 * </ul>
 */
public final class DonorRefDeriver {

    /** 派生域前缀，口径变更时必须升级（如 CC_DONOR_V2），旧记录不受影响。 */
    public static final String DOMAIN = "CC_DONOR_V1";

    /** uint256 在 abi.encodePacked 中的字节宽度。 */
    private static final int UINT256_BYTES = 32;

    /** 地址字节长度。 */
    private static final int ADDRESS_BYTES = 20;

    private DonorRefDeriver() {
    }

    /**
     * 派生捐赠人地址。
     *
     * @param userId 用户 id，必须为正数
     * @return 小写 {@code 0x} + 40 位 hex
     */
    public static String derive(long userId) {
        if (userId <= 0) {
            throw BizException.param("userId", "必须为正整数");
        }
        byte[] domain = DOMAIN.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        byte[] input = new byte[domain.length + UINT256_BYTES];
        System.arraycopy(domain, 0, input, 0, domain.length);
        // uint256 大端序：低 8 字节放 userId，高位补零
        for (int i = 0; i < 8; i++) {
            input[input.length - 1 - i] = (byte) (userId >>> (8 * i));
        }
        byte[] hash = Keccak256.hash(input);
        StringBuilder sb = new StringBuilder(42).append("0x");
        for (int i = hash.length - ADDRESS_BYTES; i < hash.length; i++) {
            sb.append(Character.forDigit((hash[i] >> 4) & 0x0f, 16));
            sb.append(Character.forDigit(hash[i] & 0x0f, 16));
        }
        return sb.toString();
    }
}
