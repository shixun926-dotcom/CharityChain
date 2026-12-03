package com.charitychain.chain.dto;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 单条记录验证结果（API-62，文档 7.5 / 5.6.3）。
 *
 * <p>四种结果必须分别渲染，尤其 <b>NOT_ON_CHAIN 不是验证失败</b>：
 * <ul>
 *   <li>{@code MATCHED}：链下重算摘要 == 链上存证摘要；</li>
 *   <li>{@code MISMATCHED}：两者不等，附逐字段差异；</li>
 *   <li>{@code NOT_ON_CHAIN}：链下记录存在但未完成上链（PENDING/FAILED），正常状态；</li>
 *   <li>{@code OFFCHAIN_MISSING}：链上有存证但链下记录已丢失。</li>
 * </ul>
 *
 * <p>摘要字段统一输出 {@code 0x} + 64 位小写 hex，与合约 bytes32 一致；
 * 时间统一输出 UTC ISO-8601（如 {@code 2026-12-02T04:31:12Z}），
 * 由前端转东八区，避免服务器时区影响判定。</p>
 */
public record VerifyVO(
        String result,
        String recordType,
        String bizNo,
        String offChainDigest,
        String onChainDigest,
        String onChainRecordedAt,
        List<FieldDiffVO> fieldDiffs,
        String message,
        String bizStatus,
        String checkedAt
) {

    public static VerifyVO matched(String type, String no, String offChain, String onChain,
                                   LocalDateTime recordedAt, LocalDateTime checkedAt) {
        return new VerifyVO("MATCHED", type, no, toOnChain(offChain), toOnChain(onChain),
                iso(recordedAt), List.of(), "数据与链上存证一致", null, iso(checkedAt));
    }

    public static VerifyVO mismatched(String type, String no, String offChain, String onChain,
                                      LocalDateTime recordedAt, List<FieldDiffVO> diffs,
                                      LocalDateTime checkedAt) {
        return new VerifyVO("MISMATCHED", type, no, toOnChain(offChain), toOnChain(onChain),
                iso(recordedAt), diffs, "链下数据与链上存证不一致，该记录可能已被篡改", null, iso(checkedAt));
    }

    public static VerifyVO notOnChain(String type, String no, String bizStatus, LocalDateTime checkedAt) {
        return new VerifyVO("NOT_ON_CHAIN", type, no, null, null, null, List.of(),
                "该记录尚未完成上链，请稍后再试", bizStatus, iso(checkedAt));
    }

    public static VerifyVO offchainMissing(String type, String no, String onChain,
                                           LocalDateTime recordedAt, LocalDateTime checkedAt) {
        return new VerifyVO("OFFCHAIN_MISSING", type, no, null, toOnChain(onChain),
                iso(recordedAt), List.of(), "链上存在存证，但链下业务记录已丢失", null, iso(checkedAt));
    }

    private static String toOnChain(String digest) {
        if (digest == null || digest.isBlank()) {
            return null;
        }
        return digest.startsWith("0x") ? digest.toLowerCase() : "0x" + digest.toLowerCase();
    }

    /** 固定输出「秒」精度（Java 默认 toString 会省略 :00，与文档示例格式不一致）。 */
    private static String iso(LocalDateTime time) {
        return time == null ? null : time.atOffset(ZoneOffset.UTC)
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'"));
    }
}
