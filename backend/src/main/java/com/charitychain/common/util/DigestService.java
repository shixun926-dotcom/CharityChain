package com.charitychain.common.util;

import com.charitychain.common.constant.RecordType;
import com.charitychain.common.exception.BizException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 数据摘要服务——<b>全项目唯一的摘要拼装实现</b>（文档 5.5.4 纪律一）。
 *
 * <p>拼装规则（文档 5.5.1）：</p>
 * <pre>
 * canonicalString = "CC|v1|recordType|bizNo|projectNo|amountCent|occurredAtEpochSecond|extra"
 * digestHex       = lowercase( hex( SHA-256( UTF-8( canonicalString ) ) ) )   // 64 字符，无 0x
 * onChainDigest   = "0x" + digestHex
 * </pre>
 *
 * <p><b>为什么必须只有一个实现</b>：链下计算、链上存储、验证重算三处口径只要差一个字符
 * （分隔符、大小写、时区），验证就会永远失败，且极难定位。任何模块都不得自行拼接字符串。</p>
 *
 * <p><b>输入规范化</b>（对应 5.5.2 的字段规则，均为幂等操作）：</p>
 * <ul>
 *   <li>{@code bizNo} / {@code projectNo}：去首尾空格、转大写，必须匹配 {@code [A-Z0-9][A-Z0-9_-]{2,63}}</li>
 *   <li>{@code amountCent}：正整数，十进制无前导零（{@link Long#toString(long)} 天然满足）</li>
 *   <li>{@code occurredAtEpochSecond}：UTC 秒级时间戳，必须 &gt; 0</li>
 *   <li>{@code donorRef}：转小写，必须是 0x + 40 位 hex，且不得为零地址</li>
 *   <li>{@code proofSha256Hex}：空则用 64 个 0，否则必须是 64 位 hex（转小写）</li>
 * </ul>
 *
 * <p>校验失败抛 {@link BizException}（{@code ERR-10002}）并带字段明细——摘要算不出来属于
 * 数据完整性问题，必须让调用方看到是哪个字段不合法，而不是一个笼统的 500。</p>
 *
 * <p><b>时间纪律</b>：参与摘要的时间字段一律用秒级 epoch（{@code long}），
 * 不使用 {@code LocalDateTime}/{@code Date}，避免毫秒与时区解释差异导致「数据没改但验证失败」。</p>
 */
@Service
public class DigestService {

    /** 域前缀，防止与其他系统的摘要混用。 */
    public static final String DOMAIN_PREFIX = "CC";

    /** 摘要版本，拼装规则变更时必须升级。 */
    public static final String VERSION = "v1";

    /** 字段分隔符。 */
    public static final String SEPARATOR = "|";

    /** 无证明材料时占位用的 64 个 0。 */
    public static final String ZERO_SHA256 = "0".repeat(64);

    /** 零地址，捐赠派生地址不允许取该值（与合约 {@code ZeroAddress} 校验对齐）。 */
    public static final String ZERO_ADDRESS = "0x" + "0".repeat(40);

    /** 摘要 hex 长度。 */
    public static final int DIGEST_HEX_LENGTH = 64;

    /** 单号/项目号的合法格式。 */
    private static final Pattern CODE_PATTERN = Pattern.compile("[A-Z0-9][A-Z0-9_-]{2,63}");

    /** 派生地址的合法格式（小写）。 */
    private static final Pattern DONOR_REF_PATTERN = Pattern.compile("0x[0-9a-f]{40}");

    /** SHA-256 hex 的合法格式（小写）。 */
    private static final Pattern SHA256_PATTERN = Pattern.compile("[0-9a-f]{64}");

    /** 支出分类码的合法格式。 */
    private static final Pattern CATEGORY_PATTERN = Pattern.compile("[A-Z][A-Z0-9_]{0,31}");

    /** 带或不带 0x 前缀的摘要 hex。 */
    private static final Pattern DIGEST_PATTERN = Pattern.compile("(0x)?[0-9a-fA-F]{64}");

    private static final HexFormat HEX = HexFormat.of();

    // ==================================================================
    // 一、按记录类型的便捷方法（业务模块应当只用这一组）
    // ==================================================================

    /**
     * 项目摘要：{@code extra = 目标金额（分）}，{@code projectNo} 填项目自身单号。
     *
     * @param projectNo             项目单号
     * @param targetAmountCent      目标金额（分）
     * @param startedAtEpochSecond  项目开始时间（UTC 秒）
     */
    public String digestProject(String projectNo, long targetAmountCent, long startedAtEpochSecond) {
        String no = normalizeCode(projectNo, "projectNo");
        long amount = requirePositive(targetAmountCent, "targetAmountCent");
        long epoch = requirePositive(startedAtEpochSecond, "startedAtEpochSecond");
        return digest(RecordType.PROJECT, no, no, amount, epoch, Long.toString(amount));
    }

    /**
     * 捐赠摘要：{@code extra = 捐赠人派生地址}。
     *
     * @param donationNo             捐赠单号
     * @param projectNo              所属项目单号
     * @param amountCent             捐赠金额（分）
     * @param donatedAtEpochSecond   捐赠时间（UTC 秒）
     * @param donorRef               派生地址，如 {@code 0x7c3e...9e0f}
     */
    public String digestDonation(String donationNo, String projectNo, long amountCent,
                                 long donatedAtEpochSecond, String donorRef) {
        String no = normalizeCode(donationNo, "donationNo");
        String prj = normalizeCode(projectNo, "projectNo");
        long amount = requirePositive(amountCent, "amountCent");
        long epoch = requirePositive(donatedAtEpochSecond, "donatedAtEpochSecond");
        String ref = normalizeDonorRef(donorRef);
        return digest(RecordType.DONATION, no, prj, amount, epoch, ref);
    }

    /**
     * 支出摘要：{@code extra = categoryCode + ":" + proofSha256Hex}。
     *
     * @param expenseNo             支出单号
     * @param projectNo             所属项目单号
     * @param amountCent            支出金额（分）
     * @param occurredAtEpochSecond 发生时间（UTC 秒）
     * @param categoryCode          支出分类码，如 {@code SUPPLIES}
     * @param proofSha256Hex        证明材料 SHA-256；{@code null}/空 表示无证明材料
     */
    public String digestExpense(String expenseNo, String projectNo, long amountCent,
                                long occurredAtEpochSecond, String categoryCode, String proofSha256Hex) {
        String no = normalizeCode(expenseNo, "expenseNo");
        String prj = normalizeCode(projectNo, "projectNo");
        long amount = requirePositive(amountCent, "amountCent");
        long epoch = requirePositive(occurredAtEpochSecond, "occurredAtEpochSecond");
        String category = normalizeCategory(categoryCode);
        String proof = normalizeProof(proofSha256Hex);
        return digest(RecordType.EXPENSE, no, prj, amount, epoch, category + ":" + proof);
    }

    /**
     * 冲销摘要：{@code extra = 被冲销支出单号}。
     *
     * <p>冲销记录本身不带证明材料，因此摘要中不出现 proof。</p>
     */
    public String digestReversal(String reversalNo, String projectNo, long amountCent,
                                 long occurredAtEpochSecond, String originalExpenseNo) {
        String no = normalizeCode(reversalNo, "reversalNo");
        String prj = normalizeCode(projectNo, "projectNo");
        long amount = requirePositive(amountCent, "amountCent");
        long epoch = requirePositive(occurredAtEpochSecond, "occurredAtEpochSecond");
        String original = normalizeCode(originalExpenseNo, "originalExpenseNo");
        return digest(RecordType.REVERSAL, no, prj, amount, epoch, original);
    }

    // ==================================================================
    // 二、通用入口
    // ==================================================================

    /**
     * 生成摘要。
     *
     * @param recordType           记录类型
     * @param bizNo                业务单号
     * @param projectNo            项目单号（PROJECT 类型填自身）
     * @param amountCent           金额（分），必须 &gt; 0
     * @param occurredAtEpochSecond 时间（UTC 秒），必须 &gt; 0
     * @param extra                类型相关附加字段，取值见类注释
     * @return 64 位小写 hex，不含 0x
     */
    public String digest(RecordType recordType, String bizNo, String projectNo, long amountCent,
                         long occurredAtEpochSecond, String extra) {
        return sha256Hex(canonicalString(recordType, bizNo, projectNo, amountCent,
                occurredAtEpochSecond, extra));
    }

    /**
     * 生成参与哈希的原串。
     *
     * <p>除了调试，这个方法的真正用途是<b>验证差异展示</b>：当链上链下摘要不一致时，
     * 把两边原串并排返回给页面，用户能直接看出是金额还是时间被改过（文档 9.1 的
     * 「摘要对比、差异高亮」）。</p>
     */
    public String canonicalString(RecordType recordType, String bizNo, String projectNo, long amountCent,
                                  long occurredAtEpochSecond, String extra) {
        if (recordType == null) {
            throw BizException.param("recordType", "记录类型不能为空");
        }
        String normalizedBizNo = normalizeCode(bizNo, "bizNo");
        String normalizedProjectNo = normalizeCode(projectNo, "projectNo");
        if (amountCent <= 0) {
            throw BizException.param("amountCent", "金额必须为正整数（分）");
        }
        if (occurredAtEpochSecond <= 0) {
            throw BizException.param("occurredAtEpochSecond", "时间戳必须为正整数（UTC 秒）");
        }
        String normalizedExtra = normalizeExtra(extra);
        validateExtra(recordType, normalizedExtra, amountCent);

        return String.join(SEPARATOR,
                DOMAIN_PREFIX,
                VERSION,
                recordType.name(),
                normalizedBizNo,
                normalizedProjectNo,
                Long.toString(amountCent),
                Long.toString(occurredAtEpochSecond),
                normalizedExtra);
    }

    /** 生成摘要原始字节，便于后续与链上 {@code bytes32} 直接比对。 */
    public byte[] digestBytes(RecordType recordType, String bizNo, String projectNo, long amountCent,
                              long occurredAtEpochSecond, String extra) {
        return sha256(canonicalString(recordType, bizNo, projectNo, amountCent, occurredAtEpochSecond, extra));
    }

    // ==================================================================
    // 三、格式转换与比较
    // ==================================================================

    /** 转为上链形式：{@code 0x} + 64 位小写 hex（文档 5.5.1）。 */
    public String toOnChainDigest(String digestHex) {
        return "0x" + normalizeDigestHex(digestHex);
    }

    /** 是否为合法摘要（允许带 0x 前缀，大小写不敏感）。 */
    public boolean isValidDigest(String digestHex) {
        return digestHex != null && DIGEST_PATTERN.matcher(digestHex.trim()).matches();
    }

    /**
     * 比较两个摘要是否相等，忽略 0x 前缀与大小写，使用常量时间比较。
     *
     * <p>验证接口的判定必须走这里，不要用 {@code equals}：一是避免
     * 「数据库存 0x、链上返回无 0x」这类格式差异造成误报，二是保持比较逻辑只有一处。</p>
     */
    public boolean matches(String expected, String actual) {
        // 注意：比较场景不能复用 normalizeDigestHex——它对非法输入抛异常，
        // 而「格式不对」在验证语义里应当直接判定为不匹配。
        String left = stripPrefix(expected);
        String right = stripPrefix(actual);
        if (left == null || right == null
                || !SHA256_PATTERN.matcher(left).matches()
                || !SHA256_PATTERN.matcher(right).matches()) {
            return false;
        }
        return MessageDigest.isEqual(HEX.parseHex(left), HEX.parseHex(right));
    }

    // ==================================================================
    // 四、内部实现
    // ==================================================================

    private void validateExtra(RecordType recordType, String extra, long amountCent) {
        switch (recordType) {
            case PROJECT -> {
                if (!Long.toString(amountCent).equals(extra)) {
                    throw BizException.param("extra", "PROJECT 类型的 extra 必须等于目标金额（分）");
                }
            }
            case DONATION -> {
                if (!DONOR_REF_PATTERN.matcher(extra).matches()) {
                    throw BizException.param("extra", "DONATION 类型的 extra 必须是小写 0x 派生地址（40 位 hex）");
                }
                if (ZERO_ADDRESS.equals(extra)) {
                    throw BizException.param("extra", "捐赠人派生地址不能是零地址");
                }
            }
            case EXPENSE -> {
                int idx = extra.indexOf(':');
                if (idx <= 0 || idx == extra.length() - 1
                        || !CATEGORY_PATTERN.matcher(extra.substring(0, idx)).matches()
                        || !SHA256_PATTERN.matcher(extra.substring(idx + 1)).matches()) {
                    throw BizException.param("extra",
                            "EXPENSE 类型的 extra 必须是「分类码:64位hex」");
                }
            }
            case REVERSAL -> {
                if (!CODE_PATTERN.matcher(extra).matches()) {
                    throw BizException.param("extra", "REVERSAL 类型的 extra 必须是被冲销支出的单号");
                }
            }
        }
    }

    private String normalizeCode(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw BizException.param(field, "不能为空");
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!CODE_PATTERN.matcher(value).matches()) {
            throw BizException.param(field, "格式不合法（大写字母/数字/下划线/短横线，长度 3~64）");
        }
        return value;
    }

    private String normalizeDonorRef(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BizException.param("donorRef", "捐赠人派生地址不能为空");
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (!DONOR_REF_PATTERN.matcher(value).matches()) {
            throw BizException.param("donorRef", "必须是 0x 开头的 40 位十六进制地址");
        }
        if (ZERO_ADDRESS.equals(value)) {
            throw BizException.param("donorRef", "捐赠人派生地址不能是零地址");
        }
        return value;
    }

    private String normalizeCategory(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BizException.param("categoryCode", "支出分类不能为空");
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!CATEGORY_PATTERN.matcher(value).matches()) {
            throw BizException.param("categoryCode", "格式不合法（大写字母开头，可含数字与下划线）");
        }
        return value;
    }

    private String normalizeProof(String raw) {
        if (raw == null || raw.isBlank()) {
            return ZERO_SHA256;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (!SHA256_PATTERN.matcher(value).matches()) {
            throw BizException.param("proofSha256Hex", "必须是 64 位十六进制字符串");
        }
        return value;
    }

    private String normalizeExtra(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BizException.param("extra", "附加字段不能为空");
        }
        String value = raw.trim();
        if (value.indexOf(SEPARATOR.charAt(0)) >= 0) {
            // 一旦 extra 里出现分隔符，拼装结果会产生歧义，摘要也就失去可验证性
            throw BizException.param("extra", "附加字段不能包含分隔符 " + SEPARATOR);
        }
        if (value.length() > 128) {
            throw BizException.param("extra", "附加字段长度不能超过 128");
        }
        return value;
    }

    private long requirePositive(long value, String field) {
        if (value <= 0) {
            throw BizException.param(field, "必须为正整数");
        }
        return value;
    }

    private String normalizeDigestHex(String digestHex) {
        if (digestHex == null || digestHex.isBlank()) {
            throw BizException.param("digest", "摘要不能为空");
        }
        String value = digestHex.trim().toLowerCase(Locale.ROOT);
        if (value.startsWith("0x")) {
            value = value.substring(2);
        }
        if (!SHA256_PATTERN.matcher(value).matches()) {
            throw BizException.param("digest", "摘要必须是 64 位十六进制字符串");
        }
        return value;
    }

    /** 宽松归一化：仅去空白、转小写、去 0x；非法输入返回 {@code null}。 */
    private String stripPrefix(String digestHex) {
        if (digestHex == null || digestHex.isBlank()) {
            return null;
        }
        String value = digestHex.trim().toLowerCase(Locale.ROOT);
        return value.startsWith("0x") ? value.substring(2) : value;
    }

    private String sha256Hex(String canonical) {
        return HEX.formatHex(sha256(canonical));
    }

    private byte[] sha256(String canonical) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            // JDK 必须内置 SHA-256，走到这里说明运行环境异常
            throw new IllegalStateException("当前 JVM 不支持 SHA-256", ex);
        }
    }
}
