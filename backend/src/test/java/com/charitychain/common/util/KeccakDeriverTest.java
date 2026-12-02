package com.charitychain.common.util;

import com.charitychain.common.exception.BizException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * keccak-256 派生测试。
 *
 * <p>期望值由 Node 的 js-sha3（{@code db/tools} 已有依赖）独立计算并硬编码于此——
 * Java 实现与独立实现一致才算通过，这是「同一口径」的交叉验证，
 * 与 {@code DigestServiceTest} 的文档固定向量同一思路。</p>
 */
class KeccakDeriverTest {

    @Test
    @DisplayName("keccak256 基础哈希与 js-sha3 一致")
    void basicHash() {
        // keccak256("") 的公认值
        assertThat(Keccak256.hashHex(""))
                .isEqualTo("c5d2460186f7233c927e7db2dcc703c0e500b653ca82273b7bfad8045d85a470");
    }

    @Test
    @DisplayName("recordKey = 0x + keccak256(业务单号)，与 js-sha3 一致")
    void recordKeyMatchesIndependentImplementation() {
        assertThat(Keccak256.hashHex("DNT20261202000001"))
                .isEqualTo("698d17a15d429b8cb625644b23bfd7937b5f25c941524ce42cb852f619027fc2");
        assertThat(Keccak256.hashHex("PRJ20261202000001"))
                .isEqualTo("7274d86af934ee2e3d22ba0697ec5e61639a2639843fd9c6ca98370937346498");
        assertThat(Keccak256.hashHex("TASK20261202123456000001"))
                .isEqualTo("20658b5e3fc1cf9709bc0a02885af1f10e8bdf8b965d1c00af01eccf699e7682");
    }

    @Test
    @DisplayName("donorRef 派生地址与 js-sha3 一致（同一用户恒定）")
    void donorRefMatchesIndependentImplementation() {
        assertThat(DonorRefDeriver.derive(1)).isEqualTo("0x4febe02d6352dd30dfe1d3d32f62f1edea7ec5fe");
        assertThat(DonorRefDeriver.derive(7)).isEqualTo("0x52495b08714808d8923e98539254ade1004da564");
        assertThat(DonorRefDeriver.derive(123456)).isEqualTo("0x57db4d6cd9c866868c8a24d4fbea0b0aa7771a4c");
        // 同一用户永远派生同一地址（文档 5.3.1 纪律）
        assertThat(DonorRefDeriver.derive(7)).isEqualTo(DonorRefDeriver.derive(7));
    }

    @Test
    @DisplayName("非正数 userId 被拒绝")
    void rejectsInvalidUserId() {
        assertThatThrownBy(() -> DonorRefDeriver.derive(0))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> DonorRefDeriver.derive(-1))
                .isInstanceOf(BizException.class);
    }
}
