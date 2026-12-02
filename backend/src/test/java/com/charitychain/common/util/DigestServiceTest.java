package com.charitychain.common.util;

import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.exception.BizException;
import com.charitychain.common.exception.FieldErrorItem;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 摘要服务测试。
 *
 * <p>核心是<b>固定测试向量</b>（文档 5.5.4 纪律三）：任何人改动拼装逻辑，
 * 这里必须立刻红灯。向量有三组来源，互相独立：</p>
 * <ol>
 *   <li>文档 5.5.5 的 Python 脚本生成的基准；</li>
 *   <li>{@code db/tools/gen-seed.js} 生成的种子数据摘要（Node 实现）；</li>
 *   <li>Java 实现本身。</li>
 * </ol>
 * <p>三者一致，才能说明「链下计算 == 链上存储 == 验证重算」的口径真正统一。</p>
 */
class DigestServiceTest {

    /** 文档 5.5.3 示例项目单号。 */
    private static final String PROJECT_NO = "PRJ20261201000008";

    /** 文档 5.5.3 示例捐赠单号。 */
    private static final String DONATION_NO = "DNT20261202000137";

    /** 文档 5.5.3 示例派生地址。 */
    private static final String DONOR_REF = "0x7c3e1a9b4f2d5c6e8a0b1c2d3e4f5a6b7c8d9e0f";

    // 文档 5.5.5 校验向量
    private static final String VECTOR_PROJECT = "1b497306673bff860ab084d228fa759d73ca322c8f82878b48f60649e7f316c3";
    private static final String VECTOR_DONATION = "3bddb48b021f405d1028d7dde858f07cb0fa18a4ff33fb0fc938981df3c0dad8";
    private static final String VECTOR_EXPENSE = "31c2dd9bee5379f60e978850ecbf515cc484b144ad9b524874c73388bd14437e";
    private static final String VECTOR_REVERSAL = "3d073fa7ceb2f7482bef6243bd82fe453240b81f8d5093b64d1fa70bfdd4d4f2";

    private final DigestService digestService = new DigestService();

    // ==================================================================
    // 一、固定向量（回归基准）
    // ==================================================================

    @Test
    @DisplayName("四类记录摘要与文档 5.5.5 校验向量一致")
    void matchesDocumentedVectors() {
        assertThat(digestService.digestProject(PROJECT_NO, 5_000_000L, 1_796_000_000L))
                .as("PROJECT")
                .isEqualTo(VECTOR_PROJECT);

        assertThat(digestService.digestDonation(DONATION_NO, PROJECT_NO, 500_000L, 1_796_199_072L, DONOR_REF))
                .as("DONATION")
                .isEqualTo(VECTOR_DONATION);

        assertThat(digestService.digestExpense("EXP20261203000021", PROJECT_NO, 1_800_000L, 1_796_288_000L,
                "SUPPLIES", null))
                .as("EXPENSE")
                .isEqualTo(VECTOR_EXPENSE);

        assertThat(digestService.digestReversal("REV20261204000003", PROJECT_NO, 1_800_000L, 1_796_374_000L,
                "EXP20261203000021"))
                .as("REVERSAL")
                .isEqualTo(VECTOR_REVERSAL);
    }

    @Test
    @DisplayName("与数据库种子数据的摘要一致（Node 生成器交叉验证）")
    void matchesSeedDataFromDatabase() {
        // 对应 db/seed.sql 中 DNT20261121000001 / EXP20261126000001 / REV20261130000004
        assertThat(digestService.digestDonation("DNT20261121000001", "PRJ20261120000001", 500_000L,
                1_795_233_600L, "0xc4bdfde87c8f417303d3377d004a4e1028306c10"))
                .isEqualTo("b40c77e78216fbe758d968f009dad003be19ad66bd108e00046ea2bff46638d8");

        assertThat(digestService.digestExpense("EXP20261126000001", "PRJ20261120000001", 1_800_000L,
                1_795_665_600L, "SUPPLIES",
                "d76f036a5f6f66207e71993a1011dfbf1a0d9c23f9475022b9ee901361119560"))
                .isEqualTo("6eb7f3904181125ef37d7fa35c758a0945a14f99976054e2b50ac37a59b97d85");

        assertThat(digestService.digestReversal("REV20261130000004", "PRJ20261125000002", 400_000L,
                1_796_011_200L, "EXP20261128000003"))
                .isEqualTo("3df8bc9f1906ad87302c9bd606ec6d0769ef7fdb35b517384383775d26cf5873");
    }

    @Test
    @DisplayName("canonicalString 与文档 5.5.3 示例逐字一致")
    void canonicalStringMatchesDocumentedExample() {
        String canonical = digestService.canonicalString(RecordType.DONATION, DONATION_NO, PROJECT_NO,
                500_000L, 1_796_199_072L, DONOR_REF);

        assertThat(canonical).isEqualTo(
                "CC|v1|DONATION|DNT20261202000137|PRJ20261201000008|500000|1796199072|0x7c3e1a9b4f2d5c6e8a0b1c2d3e4f5a6b7c8d9e0f");
    }

    // ==================================================================
    // 二、规范化
    // ==================================================================

    @Test
    @DisplayName("单号大小写与首尾空格不影响摘要")
    void normalizesBizNoCaseAndWhitespace() {
        String lower = digestService.digestDonation("  dnt20261202000137  ", " prj20261201000008 ",
                500_000L, 1_796_199_072L, DONOR_REF);

        assertThat(lower).isEqualTo(VECTOR_DONATION);
    }

    @Test
    @DisplayName("派生地址大写会被规范化为小写")
    void normalizesDonorRefToLowerCase() {
        String upper = digestService.digestDonation(DONATION_NO, PROJECT_NO, 500_000L, 1_796_199_072L,
                DONOR_REF.toUpperCase(Locale.ROOT));

        assertThat(upper).isEqualTo(VECTOR_DONATION);
    }

    @Test
    @DisplayName("缺少证明材料时按 64 个 0 参与摘要")
    void usesZeroProofWhenProofAbsent() {
        String withNull = digestService.digestExpense("EXP20261203000021", PROJECT_NO, 1_800_000L,
                1_796_288_000L, "SUPPLIES", null);
        String withZero = digestService.digestExpense("EXP20261203000021", PROJECT_NO, 1_800_000L,
                1_796_288_000L, "SUPPLIES", DigestService.ZERO_SHA256);

        assertThat(withNull).isEqualTo(VECTOR_EXPENSE);
        assertThat(withNull).isEqualTo(withZero);
    }

    @Test
    @DisplayName("分类码大写化，不影响摘要口径")
    void normalizesCategoryCode() {
        String lower = digestService.digestExpense("EXP20261203000021", PROJECT_NO, 1_800_000L,
                1_796_288_000L, "supplies", null);

        assertThat(lower).isEqualTo(VECTOR_EXPENSE);
    }

    // ==================================================================
    // 三、敏感性与格式
    // ==================================================================

    @Test
    @DisplayName("金额差 1 分、时间差 1 秒、地址不同都会改变摘要")
    void anyFieldChangeProducesDifferentDigest() {
        String base = digestService.digestDonation(DONATION_NO, PROJECT_NO, 500_000L, 1_796_199_072L, DONOR_REF);

        assertThat(digestService.digestDonation(DONATION_NO, PROJECT_NO, 500_001L, 1_796_199_072L, DONOR_REF))
                .isNotEqualTo(base);
        assertThat(digestService.digestDonation(DONATION_NO, PROJECT_NO, 500_000L, 1_796_199_073L, DONOR_REF))
                .isNotEqualTo(base);
        assertThat(digestService.digestDonation(DONATION_NO, PROJECT_NO, 500_000L, 1_796_199_072L,
                "0x" + "1".repeat(40)))
                .isNotEqualTo(base);
    }

    @Test
    @DisplayName("上链形式为 0x + 64 位小写 hex")
    void convertsToOnChainFormat() {
        String hex = digestService.digestDonation(DONATION_NO, PROJECT_NO, 500_000L, 1_796_199_072L, DONOR_REF);
        String onChain = digestService.toOnChainDigest(hex);

        assertThat(onChain).isEqualTo("0x" + VECTOR_DONATION).hasSize(66);
        assertThat(digestService.isValidDigest(onChain)).isTrue();
        assertThat(digestService.isValidDigest("0x1234")).isFalse();
    }

    @Test
    @DisplayName("matches 忽略 0x 前缀与大小写，非法输入判为不匹配")
    void matchesIgnoresPrefixAndCase() {
        String hex = VECTOR_DONATION;

        assertThat(digestService.matches(hex, "0x" + hex.toUpperCase(Locale.ROOT))).isTrue();
        assertThat(digestService.matches(hex, "0x" + "f".repeat(64))).isFalse();
        assertThat(digestService.matches(hex, "not-a-digest")).isFalse();
        assertThat(digestService.matches(null, hex)).isFalse();
        assertThat(digestService.matches(hex, null)).isFalse();
    }

    @Test
    @DisplayName("digestBytes 与 digest 指向同一结果")
    void digestBytesConsistentWithHex() {
        byte[] bytes = digestService.digestBytes(RecordType.DONATION, DONATION_NO, PROJECT_NO,
                500_000L, 1_796_199_072L, DONOR_REF);

        assertThat(java.util.HexFormat.of().formatHex(bytes)).isEqualTo(VECTOR_DONATION);
    }

    // ==================================================================
    // 四、参数校验
    // ==================================================================

    @Test
    @DisplayName("记录类型为空被拒绝")
    void rejectsNullRecordType() {
        assertParamInvalid(() -> digestService.digest(null, DONATION_NO, PROJECT_NO, 500_000L,
                1_796_199_072L, DONOR_REF), "recordType");
    }

    @Test
    @DisplayName("单号为空或格式非法被拒绝")
    void rejectsBlankOrMalformedBizNo() {
        assertParamInvalid(() -> digestService.digestDonation("", PROJECT_NO, 500_000L,
                1_796_199_072L, DONOR_REF), "donationNo");
        assertParamInvalid(() -> digestService.digestDonation("DNT 2026 1202", PROJECT_NO, 500_000L,
                1_796_199_072L, DONOR_REF), "donationNo");
    }

    @Test
    @DisplayName("金额为 0 或负数被拒绝")
    void rejectsNonPositiveAmount() {
        assertParamInvalid(() -> digestService.digestDonation(DONATION_NO, PROJECT_NO, 0L,
                1_796_199_072L, DONOR_REF), "amountCent");
        assertParamInvalid(() -> digestService.digestProject(PROJECT_NO, -1L, 1_796_000_000L),
                "targetAmountCent");
    }

    @Test
    @DisplayName("时间戳为 0 被拒绝")
    void rejectsZeroEpoch() {
        assertParamInvalid(() -> digestService.digestDonation(DONATION_NO, PROJECT_NO, 500_000L, 0L, DONOR_REF),
                "donatedAtEpochSecond");
    }

    @Test
    @DisplayName("派生地址格式非法或为零地址被拒绝")
    void rejectsMalformedOrZeroDonorRef() {
        assertParamInvalid(() -> digestService.digestDonation(DONATION_NO, PROJECT_NO, 500_000L,
                1_796_199_072L, "0x1234"), "donorRef");
        assertParamInvalid(() -> digestService.digestDonation(DONATION_NO, PROJECT_NO, 500_000L,
                1_796_199_072L, DigestService.ZERO_ADDRESS), "donorRef");
    }

    @Test
    @DisplayName("证明材料不是 64 位 hex 被拒绝")
    void rejectsMalformedProof() {
        assertParamInvalid(() -> digestService.digestExpense("EXP20261203000021", PROJECT_NO, 1_800_000L,
                1_796_288_000L, "SUPPLIES", "abc"), "proofSha256Hex");
    }

    @Test
    @DisplayName("附加字段含分隔符被拒绝（否则拼装产生歧义）")
    void rejectsExtraContainingSeparator() {
        assertParamInvalid(() -> digestService.digest(RecordType.DONATION, DONATION_NO, PROJECT_NO,
                500_000L, 1_796_199_072L, DONOR_REF + "|x"), "extra");
    }

    @Test
    @DisplayName("PROJECT 的 extra 必须等于目标金额")
    void rejectsProjectExtraMismatch() {
        assertParamInvalid(() -> digestService.digest(RecordType.PROJECT, PROJECT_NO, PROJECT_NO,
                5_000_000L, 1_796_000_000L, "4999999"), "extra");
    }

    @Test
    @DisplayName("EXPENSE 的 extra 必须是「分类码:摘要」")
    void rejectsExpenseExtraWithoutColon() {
        assertParamInvalid(() -> digestService.digest(RecordType.EXPENSE, "EXP20261203000021", PROJECT_NO,
                1_800_000L, 1_796_288_000L, "SUPPLIES"), "extra");
    }

    @Test
    @DisplayName("记录类型解析大小写不敏感，非法值给出字段级提示")
    void parsesRecordType() {
        assertThat(RecordType.from(" donation ")).isEqualTo(RecordType.DONATION);
        assertParamInvalid(() -> RecordType.from("REFUND"), "recordType");
        assertParamInvalid(() -> RecordType.from(null), "recordType");
    }

    // ==================================================================

    private static void assertParamInvalid(ThrowingCallable callable, String expectedField) {
        assertThatThrownBy(callable)
                .isInstanceOfSatisfying(BizException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID);
                    assertThat(ex.getFieldErrors())
                            .extracting(FieldErrorItem::field)
                            .contains(expectedField);
                    assertThat(ex.getMessage()).isEqualTo(ErrorCode.PARAM_INVALID.getMessage());
                });
    }
}
