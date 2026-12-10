package com.charitychain.maintenance;

import com.charitychain.chain.entity.BlockchainTransaction;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.chain.dto.VerifyVO;
import com.charitychain.chain.service.ChainVerifyService;
import com.charitychain.common.constant.RecordType;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.expense.mapper.ExpenseRecordMapper;
import com.charitychain.project.mapper.CharityProjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * 数据维护任务（文档 10.6 对账机制 + F-SY-04 定时任务）。
 *
 * <p>四类任务的处理原则不一样，不能混：</p>
 * <table>
 *   <tr><th>任务</th><th>频率</th><th>能不能自动改数据</th></tr>
 *   <tr><td>到期关闭项目</td><td>每小时</td><td>能——这是业务规则的正常执行，不是纠错</td></tr>
 *   <tr><td>状态对账</td><td>每小时</td><td>能——链上已有成功存证，以链为准回填 CONFIRMED</td></tr>
 *   <tr><td>汇总校验</td><td>每日</td><td><b>不能</b>——只告警不重算，否则会掩盖真正的问题</td></tr>
 *   <tr><td>摘要巡检</td><td>每日</td><td>不能——只报告不一致，等人工确认</td></tr>
 *   <tr><td>死任务清理</td><td>每日</td><td>能——只删超过保留期的 DEAD 任务</td></tr>
 * </table>
 *
 * <p>所有方法都是幂等的：重复执行不会重复累加金额，也不会把 CLOSED 再关一次。</p>
 */
@Service
public class MaintenanceService {

    private static final Logger log = LoggerFactory.getLogger(MaintenanceService.class);

    private final CharityProjectMapper projectMapper;

    private final ChainTaskMapper chainTaskMapper;

    private final DonationRecordMapper donationMapper;

    private final ExpenseRecordMapper expenseMapper;

    private final BlockchainTxMapper txMapper;

    private final ChainVerifyService verifyService;

    private final MaintenanceProperties properties;

    private final Clock clock;

    public MaintenanceService(CharityProjectMapper projectMapper, ChainTaskMapper chainTaskMapper,
                              DonationRecordMapper donationMapper, ExpenseRecordMapper expenseMapper,
                              BlockchainTxMapper txMapper, ChainVerifyService verifyService,
                              MaintenanceProperties properties, Clock clock) {
        this.projectMapper = projectMapper;
        this.chainTaskMapper = chainTaskMapper;
        this.donationMapper = donationMapper;
        this.expenseMapper = expenseMapper;
        this.txMapper = txMapper;
        this.verifyService = verifyService;
        this.properties = properties;
        this.clock = clock;
    }

    /** 项目到期关闭（F-SY-04）：PUBLISHED 且 end_at 已过的项目置 CLOSED。 */
    @Transactional
    public int closeExpiredProjects() {
        int closed = projectMapper.closeExpired(utcNow());
        if (closed > 0) {
            log.info("maintenance: closed {} expired project(s)", closed);
        }
        return closed;
    }

    /** 清理长期未处理的 DEAD 上链任务（F-SY-04）。 */
    @Transactional
    public int purgeDeadTasks() {
        LocalDateTime before = utcNow().minusDays(Math.max(1, properties.getDeadTaskRetentionDays()));
        int purged = chainTaskMapper.deleteDeadBefore(before);
        if (purged > 0) {
            log.warn("maintenance: purged {} DEAD chain task(s) older than {}", purged, before);
        }
        return purged;
    }

    /**
     * 状态对账（文档 10.6）：上链任务已成功、业务却停在中间态 → 以链为准回填。
     *
     * <p>典型成因：上链成功后进程崩溃、回写事务失败、人工改库。若不修，
     * 用户会看到「捐赠一直上链中」，而链上其实早就有存证了。</p>
     */
    @Transactional
    public int reconcileBusinessStatus() {
        int batch = Math.max(1, properties.getBatchSize());
        int fixed = 0;
        fixed += reconcileProjects(batch);
        fixed += reconcileDonations(batch);
        fixed += reconcileExpenses(batch);
        if (fixed > 0) {
            log.warn("maintenance: reconciled {} business record(s) that were lagging behind chain", fixed);
        }
        return fixed;
    }

    private int reconcileProjects(int batch) {
        int fixed = 0;
        for (CharityProjectMapper.ReconcileRow row : projectMapper.selectNeedReconcile(batch)) {
            int rows = projectMapper.markPublished(row.getId(), row.getRecordKey(),
                    row.getTxHash(), utcNow());
            if (rows > 0) {
                fixed++;
                log.warn("maintenance: project {} was PUBLISHING but chain task succeeded, now PUBLISHED",
                        row.getProjectNo());
            }
        }
        return fixed;
    }

    private int reconcileDonations(int batch) {
        int fixed = 0;
        for (DonationRecordMapper.ReconcileRow row : donationMapper.selectNeedReconcile(batch)) {
            BlockchainTransaction tx = lookupTx(row.getTxHash());
            int rows = donationMapper.markConfirmedOnReconcile(row.getId(), row.getRecordKey(),
                    row.getTxHash(), blockNumberOf(tx), utcNow());
            if (rows == 0) {
                continue;
            }
            if (row.getAmount() != null) {
                // 与正常回写同口径：只有确认后才计入筹款
                projectMapper.incrementRaised(row.getProjectId(), row.getAmount());
            }
            fixed++;
            log.warn("maintenance: donation {} reconciled to CONFIRMED (tx={})",
                    row.getDonationNo(), row.getTxHash());
        }
        return fixed;
    }

    private int reconcileExpenses(int batch) {
        int fixed = 0;
        for (ExpenseRecordMapper.ReconcileRow row : expenseMapper.selectNeedReconcile(batch)) {
            BlockchainTransaction tx = lookupTx(row.getTxHash());
            int rows = expenseMapper.markConfirmedOnReconcile(row.getId(), row.getRecordKey(),
                    row.getTxHash(), blockNumberOf(tx), utcNow());
            if (rows == 0) {
                continue;
            }
            if ("REVERSAL".equals(row.getRecordType())) {
                // 冲销：先确认冲销单，再置原支出 REVERSED，最后回补 spent
                if (row.getReversalOfId() == null) {
                    log.error("maintenance: reversal {} missing reversal_of_id, skip compensation",
                            row.getExpenseNo());
                    continue;
                }
                int reversed = expenseMapper.markReversed(row.getReversalOfId());
                if (reversed > 0 && row.getAmount() != null) {
                    projectMapper.decrementSpent(row.getProjectId(), row.getAmount());
                }
            } else if (row.getAmount() != null) {
                int spent = projectMapper.incrementSpent(row.getProjectId(), row.getAmount());
                if (spent == 0) {
                    log.error("maintenance: expense {} confirmed but spent_amount update failed "
                            + "(insufficient balance?), manual check required", row.getExpenseNo());
                }
            }
            fixed++;
            log.warn("maintenance: expense {} reconciled to CONFIRMED (tx={})",
                    row.getExpenseNo(), row.getTxHash());
        }
        return fixed;
    }

    /**
     * 汇总校验（文档 10.6）：raised/spent 与明细不一致时<b>只告警</b>。
     *
     * <p>为什么不自动重算：不一致本身是信号——可能是并发 bug、可能有人直接改库。
     * 自动改掉等于把证据抹了，下次还会错，且没人知道发生过。</p>
     *
     * @return 偏差描述（同时已写入 WARN 日志）
     */
    public List<String> checkAggregates() {
        int limit = Math.max(1, properties.getAggregateMismatchLimit());
        List<String> issues = new ArrayList<>();

        for (CharityProjectMapper.AggregateMismatch row : projectMapper.checkRaisedMismatch(limit)) {
            issues.add(String.format("raised_amount 不一致：%s 账面 %d，明细 %d",
                    row.getProjectNo(), row.getBookAmount(), row.getActualAmount()));
        }
        for (CharityProjectMapper.AggregateMismatch row : projectMapper.checkSpentMismatch(limit)) {
            issues.add(String.format("spent_amount 不一致：%s 账面 %d，明细 %d",
                    row.getProjectNo(), row.getBookAmount(), row.getActualAmount()));
        }

        if (issues.isEmpty()) {
            log.info("maintenance: aggregate check passed, no mismatch");
        } else {
            log.warn("maintenance: aggregate check found {} mismatch(es): {}", issues.size(), issues);
        }
        return issues;
    }

    /**
     * 摘要巡检（文档 10.6）：抽查最近 N 条已确认记录，重算摘要与链上比对。
     *
     * @return 巡检结果（抽样数、不一致数）
     */
    public PatrolResult patrolDigests() {
        int sample = Math.max(1, properties.getDigestSampleSize());
        int checked = 0;
        int mismatched = 0;

        for (String donationNo : donationMapper.selectRecentConfirmedNos(sample)) {
            checked++;
            if (!isMatched(verifyService.verify(RecordType.DONATION, donationNo))) {
                mismatched++;
                log.error("maintenance: digest patrol mismatch donation={}", donationNo);
            }
        }
        for (String expenseNo : expenseMapper.selectRecentConfirmedNos(sample)) {
            checked++;
            if (!isMatched(verifyService.verify(RecordType.EXPENSE, expenseNo))) {
                mismatched++;
                log.error("maintenance: digest patrol mismatch expense={}", expenseNo);
            }
        }

        if (mismatched == 0) {
            log.info("maintenance: digest patrol ok, {} record(s) checked", checked);
        } else {
            log.warn("maintenance: digest patrol found {} mismatch(es) out of {}", mismatched, checked);
        }
        return new PatrolResult(checked, mismatched);
    }

    /** MATCHED 才算通过；NOT_ON_CHAIN 对已确认记录属异常，同样计入不一致。 */
    private static boolean isMatched(VerifyVO result) {
        return result != null && "MATCHED".equals(result.result());
    }

    private BlockchainTransaction lookupTx(String txHash) {
        if (txHash == null || txHash.isBlank()) {
            return null;
        }
        return txMapper.selectByTxHash(txHash);
    }

    private static long blockNumberOf(BlockchainTransaction tx) {
        return tx == null || tx.getBlockNumber() == null ? 0L : tx.getBlockNumber();
    }

    private LocalDateTime utcNow() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    /** 巡检结果。 */
    public record PatrolResult(int checked, int mismatched) {
    }
}
