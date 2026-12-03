package com.charitychain.chain.service;

import com.charitychain.chain.dto.FieldDiffVO;
import com.charitychain.chain.dto.VerifyVO;
import com.charitychain.chain.ledger.ChainLedger;
import com.charitychain.chain.ledger.OnChainRecord;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.util.DigestService;
import com.charitychain.common.util.Keccak256;
import com.charitychain.donation.entity.DonationRecord;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.expense.entity.ExpenseRecord;
import com.charitychain.expense.mapper.ExpenseRecordMapper;
import com.charitychain.project.entity.CharityProject;
import com.charitychain.project.mapper.CharityProjectMapper;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 链上链下数据验证（API-62 / API-63 / API-64，文档 4.6 / 5.6）。
 *
 * <p>核心纪律：</p>
 * <ol>
 *   <li><b>摘要重算只走 {@link DigestService}</b>——链下生成、链上存储、验证重算三处口径
 *       只要差一个字符，验证就永远失败且极难定位；</li>
 *   <li><b>链上值只走 {@link ChainLedger}</b>——本服务不知道数据来自 payload 快照还是真实合约，
 *       阶段三换实现零改动；</li>
 *   <li><b>四种结果分开返回</b>——把 NOT_ON_CHAIN 显示成「篡改」会让刚捐完款的用户恐慌。</li>
 * </ol>
 *
 * <p>判定顺序（避免误报）：先链下记录 → 再链上存证 → 最后比摘要。
 * PENDING/FAILED 一律 NOT_ON_CHAIN；只有 CONFIRMED 却查不到存证时，才按
 * 「链下有、链上无」处理（种子数据属于此类，见 seed.sql 顶部说明）。</p>
 */
@Service
public class ChainVerifyService {

    private final ChainLedger ledger;
    private final DigestService digestService;
    private final DonationRecordMapper donationMapper;
    private final ExpenseRecordMapper expenseMapper;
    private final CharityProjectMapper projectMapper;
    private final Clock clock;

    public ChainVerifyService(ChainLedger ledger, DigestService digestService,
                              DonationRecordMapper donationMapper, ExpenseRecordMapper expenseMapper,
                              CharityProjectMapper projectMapper, Clock clock) {
        this.ledger = ledger;
        this.digestService = digestService;
        this.donationMapper = donationMapper;
        this.expenseMapper = expenseMapper;
        this.projectMapper = projectMapper;
        this.clock = clock;
    }

    /** API-62 单条记录验证。 */
    public VerifyVO verify(RecordType type, String bizNo) {
        LocalDateTime checkedAt = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);

        OffChainData off = loadOffChain(type, bizNo);
        OnChainRecord on = ledger.read(type, bizNo);

        if (off == null) {
            return VerifyVO.offchainMissing(type.name(), bizNo,
                    on == null ? null : on.digest(), on == null ? null : on.recordedAt(), checkedAt);
        }

        // 未上链是正常中间态，绝不误判为篡改。
        // 注意各类型的「已确认」状态不同：项目是 PUBLISHED/CLOSED（审核通过后上链确认才发布），
        // 捐赠/支出/冲销才是 CONFIRMED（文档附录 A）。
        if (!confirmedStatus(type, off.status()) || on == null) {
            return VerifyVO.notOnChain(type.name(), bizNo, off.status(), checkedAt);
        }

        String recomputed;
        try {
            recomputed = recompute(type, bizNo, off);
        } catch (RuntimeException ex) {
            // 字段被改成非法值（金额 0、时间非法）导致算不出摘要 —— 本身就是不一致的证据
            return VerifyVO.mismatched(type.name(), bizNo, null, on.digest(), on.recordedAt(),
                    fieldDiffs(type, bizNo, off, on.fields(), null), checkedAt);
        }

        if (digestService.matches(recomputed, on.digest())) {
            return VerifyVO.matched(type.name(), bizNo, recomputed, on.digest(),
                    on.recordedAt(), checkedAt);
        }
        return VerifyVO.mismatched(type.name(), bizNo, recomputed, on.digest(), on.recordedAt(),
                fieldDiffs(type, bizNo, off, on.fields(), recomputed), checkedAt);
    }

    /** API-63 项目批量验证：项目下全部捐赠 + 支出/冲销 + 项目自身。 */
    public BatchResult verifyProject(String projectNo) {
        CharityProject project = projectMapper.selectByNo(projectNo);
        if (project == null) {
            return null;
        }
        List<VerifyVO> details = new ArrayList<>();

        List<DonationRecord> donations = donationMapper.selectByProjectId(project.getId());
        for (DonationRecord d : donations) {
            details.add(verify(RecordType.DONATION, d.getDonationNo()));
        }
        List<ExpenseRecord> expenses = expenseMapper.selectByProjectId(project.getId());
        for (ExpenseRecord e : expenses) {
            RecordType type = "REVERSAL".equals(e.getRecordType()) ? RecordType.REVERSAL : RecordType.EXPENSE;
            details.add(verify(type, e.getExpenseNo()));
        }
        details.add(verify(RecordType.PROJECT, projectNo));

        int matched = 0;
        int mismatched = 0;
        int notOnChain = 0;
        int missing = 0;
        for (VerifyVO v : details) {
            switch (v.result()) {
                case "MATCHED" -> matched++;
                case "MISMATCHED" -> mismatched++;
                case "NOT_ON_CHAIN" -> notOnChain++;
                case "OFFCHAIN_MISSING" -> missing++;
                default -> { /* 不可达 */ }
            }
        }
        return new BatchResult(projectNo, details.size(), matched, mismatched, notOnChain, missing, details);
    }

    /** API-64 链上项目状态：链下项目信息 vs 链上存证快照。 */
    public Map<String, Object> projectChainStatus(String projectNo) {
        CharityProject project = projectMapper.selectByNo(projectNo);
        if (project == null) {
            return null;
        }
        VerifyVO result = verify(RecordType.PROJECT, projectNo);
        OnChainRecord on = ledger.read(RecordType.PROJECT, projectNo);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("projectNo", projectNo);
        data.put("status", project.getStatus());
        data.put("verifyResult", result.result());
        data.put("offChainDigest", result.offChainDigest());
        data.put("onChainDigest", result.onChainDigest());
        data.put("chainTxHash", on == null ? null : on.txHash());
        data.put("onChainRecordedAt", result.onChainRecordedAt());
        data.put("targetAmount", project.getTargetAmount());
        data.put("onChainTargetAmount", on == null ? null : on.fields().get("targetAmount"));
        return data;
    }

    public record BatchResult(String projectNo, int total, int matched, int mismatched,
                              int notOnChain, int offchainMissing, List<VerifyVO> details) {
    }

    // ==================================================================
    // 内部：链下数据加载 / 摘要重算 / 字段差异
    // ==================================================================

    /**
     * 链下字段快照。字段设计刻意与摘要拼装参数一一对应——多一个字段就多一处
     * 「验证用 A 字段、业务写作用 B 字段」的漂移风险。
     */
    private record OffChainData(long amount, long epochSecond, String projectNo,
                                String extra1, String extra2, String status) {
    }

    private OffChainData loadOffChain(RecordType type, String bizNo) {
        return switch (type) {
            case DONATION -> {
                DonationRecord d = donationMapper.selectByNo(bizNo);
                // donorRef 放 extra1；单号由 verify() 的 bizNo 参数传入，不在这里重复
                yield d == null ? null : new OffChainData(d.getAmount(), epoch(d.getDonatedAt()),
                        d.getProjectNo(), d.getDonorRef(), null, d.getStatus());
            }
            case EXPENSE, REVERSAL -> {
                ExpenseRecord e = expenseMapper.selectByNo(bizNo);
                if (e == null || !type.name().equals(e.getRecordType())) {
                    yield null;
                }
                if (type == RecordType.REVERSAL) {
                    ExpenseRecord original = e.getReversalOfId() == null ? null
                            : expenseMapper.selectById(e.getReversalOfId());
                    yield new OffChainData(e.getAmount(), epoch(e.getOccurredAt()), e.getProjectNo(),
                            original == null ? null : original.getExpenseNo(), null, e.getStatus());
                }
                yield new OffChainData(e.getAmount(), epoch(e.getOccurredAt()), e.getProjectNo(),
                        e.getCategoryCode(), e.getProofSha256(), e.getStatus());
            }
            case PROJECT -> {
                CharityProject p = projectMapper.selectByNo(bizNo);
                // 项目的摘要参数 = 自身单号 + 目标金额 + 开始时间；
                // amount 存目标金额，epochSecond 存开始时间，extra1 存单号
                yield p == null ? null : new OffChainData(p.getTargetAmount(), epoch(p.getStartAt()),
                        p.getProjectNo(), p.getProjectNo(), null, p.getStatus());
            }
        };
    }

    private String recompute(RecordType type, String bizNo, OffChainData off) {
        return switch (type) {
            case DONATION -> digestService.digestDonation(bizNo, off.projectNo(),
                    off.amount(), off.epochSecond(), off.extra1());
            case EXPENSE -> digestService.digestExpense(bizNo, off.projectNo(),
                    off.amount(), off.epochSecond(), off.extra1(), off.extra2());
            case REVERSAL -> digestService.digestReversal(bizNo, off.projectNo(),
                    off.amount(), off.epochSecond(), off.extra1());
            case PROJECT -> digestService.digestProject(bizNo, off.amount(), off.epochSecond());
        };
    }

    private List<FieldDiffVO> fieldDiffs(RecordType type, String bizNo, OffChainData off,
                                         Map<String, Object> onChainFields, String recomputed) {
        List<FieldDiffVO> diffs = new ArrayList<>();
        switch (type) {
            case DONATION -> {
                diffs.add(FieldDiffVO.of("amount", "捐赠金额（分）", off.amount(), onChainFields.get("amount")));
                diffs.add(FieldDiffVO.of("donatedAt", "捐赠时间（UTC 秒）", off.epochSecond(),
                        onChainFields.get("donatedAtEpoch")));
                diffs.add(FieldDiffVO.of("donorRef", "捐赠人派生地址", off.extra1(), onChainFields.get("donor")));
            }
            case EXPENSE -> {
                diffs.add(FieldDiffVO.of("amount", "支出金额（分）", off.amount(), onChainFields.get("amount")));
                diffs.add(FieldDiffVO.of("occurredAt", "发生时间（UTC 秒）", off.epochSecond(),
                        onChainFields.get("occurredAtEpoch")));
                diffs.add(FieldDiffVO.of("category", "支出分类", off.extra1(), onChainFields.get("category")));
            }
            case REVERSAL -> {
                diffs.add(FieldDiffVO.of("amount", "冲销金额（分）", off.amount(), onChainFields.get("amount")));
                diffs.add(FieldDiffVO.of("occurredAt", "发生时间（UTC 秒）", off.epochSecond(),
                        onChainFields.get("occurredAtEpoch")));
                diffs.add(FieldDiffVO.of("originalKey", "原支出记录键",
                        off.extra1() == null ? null : "0x" + Keccak256.hashHex(off.extra1()),
                        onChainFields.get("originalKey")));
            }
            case PROJECT -> {
                diffs.add(FieldDiffVO.of("targetAmount", "目标金额（分）", off.amount(),
                        onChainFields.get("targetAmount")));
                diffs.add(FieldDiffVO.of("startAt", "开始时间（UTC 秒）",
                        off.epochSecond(), onChainFields.get("startAtEpoch")));
            }
        }
        if (recomputed != null) {
            diffs.add(FieldDiffVO.of("digest", "数据摘要", recomputed, onChainFields.get("digest")));
        }
        return diffs;
    }

    private static boolean confirmedStatus(RecordType type, String status) {
        if (status == null) {
            return false;
        }
        return switch (type) {
            case PROJECT -> "PUBLISHED".equals(status) || "CLOSED".equals(status);
            case DONATION, EXPENSE, REVERSAL -> "CONFIRMED".equals(status);
        };
    }

    private static long epoch(LocalDateTime time) {
        return time == null ? 0L : time.toEpochSecond(ZoneOffset.UTC);
    }
}
