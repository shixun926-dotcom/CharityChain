package com.charitychain.chain.scheduler;

import com.charitychain.chain.entity.BlockchainTransaction;
import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.gateway.ChainCallException;
import com.charitychain.chain.gateway.ChainCallResult;
import com.charitychain.chain.gateway.ChainGateway;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.chain.properties.ChainProperties;
import com.charitychain.donation.entity.DonationRecord;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.expense.entity.ExpenseRecord;
import com.charitychain.expense.mapper.ExpenseRecordMapper;
import com.charitychain.project.mapper.CharityProjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 单个上链任务的执行与<b>业务回写</b>（文档 4.5.4 第 2~8 步）。
 *
 * <p>回写按业务类型分流，全部走条件更新：</p>
 * <table>
 *   <tr><th>bizType</th><th>成功副作用</th></tr>
 *   <tr><td>PROJECT</td><td>PUBLISHING → PUBLISHED，回填 chain_project_key</td></tr>
 *   <tr><td>DONATION</td><td>PENDING → CONFIRMED，{@code raised_amount += amount}</td></tr>
 *   <tr><td>EXPENSE</td><td>APPROVED → CONFIRMED，{@code spent_amount += amount}（带余额条件）</td></tr>
 *   <tr><td>REVERSAL</td><td>冲销 CONFIRMED + 原支出 REVERSED + {@code spent_amount -= 原金额}</td></tr>
 * </table>
 *
 * <p>失败分支按文档 4.5.5 分类：PERMANENT 直接 DEAD + 业务置 FAILED；
 * TRANSIENT 指数退避（5s/15s/45s/135s/405s，上限 10 分钟），重试耗尽置 DEAD。</p>
 */
@Component
public class ChainTaskExecutor {

    private static final Logger log = LoggerFactory.getLogger(ChainTaskExecutor.class);

    /** Mock 网关阶段的合约地址占位；阶段三 Web3j 网关会回填真实部署地址。 */
    private static final String MOCK_CONTRACT = "0x0000000000000000000000000000000000000000";

    /** Mock 网关阶段的运营方地址占位。 */
    private static final String MOCK_OPERATOR = "0x0000000000000000000000000000000000000000";

    private final ChainGateway gateway;

    private final ChainProperties properties;

    private final ChainTaskMapper chainTaskMapper;

    private final BlockchainTxMapper txMapper;

    private final CharityProjectMapper projectMapper;

    private final DonationRecordMapper donationMapper;

    private final ExpenseRecordMapper expenseMapper;

    private final Clock clock;

    public ChainTaskExecutor(ChainGateway gateway, ChainProperties properties,
                             ChainTaskMapper chainTaskMapper, BlockchainTxMapper txMapper,
                             CharityProjectMapper projectMapper, DonationRecordMapper donationMapper,
                             ExpenseRecordMapper expenseMapper, Clock clock) {
        this.gateway = gateway;
        this.properties = properties;
        this.chainTaskMapper = chainTaskMapper;
        this.txMapper = txMapper;
        this.projectMapper = projectMapper;
        this.donationMapper = donationMapper;
        this.expenseMapper = expenseMapper;
        this.clock = clock;
    }

    static LocalDateTime utcNow(Clock clock) {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    /** 指数退避秒数：5, 15, 45, 135, 405（上限 10 分钟），retryCount 从 1 开始。 */
    static long backoffSeconds(int retryCount) {
        return Math.min(600, 5L * (long) Math.pow(3, Math.max(1, retryCount) - 1));
    }

    /**
     * 执行一个任务（不在事务内：发送交易本身不能回滚）。
     *
     * @return true=成功
     */
    public boolean execute(ChainTask task) {
        try {
            ChainCallResult result = gateway.send(task);
            confirmSuccess(task, result);
            return true;
        } catch (ChainCallException ex) {
            handleFailure(task, ex);
            return false;
        } catch (Exception ex) {
            // 未分类异常按瞬时故障处理（网络/序列化等），交给退避重试
            log.error("chain task {} unexpected error", task.getTaskNo(), ex);
            handleFailure(task, new ChainCallException(ChainCallException.Type.TRANSIENT,
                    summarize(ex)));
            return false;
        }
    }

    // ------------------------------------------------------------------
    // 成功分支（单事务，文档 4.5.4 第 7 步）
    // ------------------------------------------------------------------

    @Transactional
    public void confirmSuccess(ChainTask task, ChainCallResult result) {
        LocalDateTime now = utcNow(clock);
        BlockchainTransaction tx = buildTx(task, result, now);
        txMapper.insert(tx);
        chainTaskMapper.finishSuccess(task.getId(), result.txHash());

        switch (task.getBizType()) {
            case "PROJECT" -> confirmProject(task, result, now);
            case "DONATION" -> confirmDonation(task, result, now);
            case "EXPENSE" -> confirmExpense(task, result, now);
            case "REVERSAL" -> confirmReversal(task, result, now);
            default -> throw new IllegalStateException("未知 bizType: " + task.getBizType());
        }
        log.info("chain task {} confirmed biz={}/{} tx={} block={}",
                task.getTaskNo(), task.getBizType(), task.getBizNo(),
                result.txHash(), result.blockNumber());
    }

    private void confirmProject(ChainTask task, ChainCallResult result, LocalDateTime now) {
        int rows = projectMapper.markPublished(task.getBizId(), task.getRecordKey(),
                result.txHash(), now);
        if (rows == 0) {
            // 并发审核或人工干预导致状态已变：任务已 SUCCESS，仅告警人工核对
            log.warn("project {} not in PUBLISHING when confirming, skip publish", task.getBizNo());
        }
    }

    private void confirmDonation(ChainTask task, ChainCallResult result, LocalDateTime now) {
        DonationRecord donation = donationMapper.selectById(task.getBizId());
        int rows = donationMapper.markConfirmed(task.getBizId(), task.getRecordKey(),
                result.txHash(), result.blockNumber(), now);
        if (rows == 0) {
            log.warn("donation {} not in PENDING when confirming", task.getBizNo());
            return;
        }
        if (donation != null && donation.getAmount() != null) {
            // 只有 CONFIRMED 才计入筹款（文档 3.3 红线）
            projectMapper.incrementRaised(donation.getProjectId(), donation.getAmount());
        }
    }

    private void confirmExpense(ChainTask task, ChainCallResult result, LocalDateTime now) {
        int rows = expenseMapper.markConfirmed(task.getBizId(), task.getRecordKey(),
                result.txHash(), result.blockNumber(), now);
        if (rows == 0) {
            log.warn("expense {} not in APPROVED when confirming", task.getBizNo());
            return;
        }
        ExpenseRecord expense = expenseMapper.selectById(task.getBizId());
        if (expense == null || expense.getAmount() == null) {
            return;
        }
        // 带余额条件的更新：合约层已拦截超支，这里保证库内 CHECK 不会变成 500
        int updated = projectMapper.incrementSpent(expense.getProjectId(), expense.getAmount());
        if (updated == 0) {
            throw new ChainCallException(ChainCallException.Type.PERMANENT,
                    "链下余额条件更新失败（可用余额不足），支出 " + expense.getExpenseNo());
        }
    }

    private void confirmReversal(ChainTask task, ChainCallResult result, LocalDateTime now) {
        ExpenseRecord reversal = expenseMapper.selectById(task.getBizId());
        int rows = expenseMapper.markConfirmed(task.getBizId(), task.getRecordKey(),
                result.txHash(), result.blockNumber(), now);
        if (rows == 0) {
            log.warn("reversal {} not in APPROVED when confirming", task.getBizNo());
            return;
        }
        if (reversal == null || reversal.getReversalOfId() == null) {
            throw new IllegalStateException("冲销记录缺少 reversal_of_id: " + task.getBizNo());
        }
        // 冲销语义：改原记录状态生效，不通过加负数（文档 4.4 唯一口径）
        ExpenseRecord original = expenseMapper.selectById(reversal.getReversalOfId());
        int reversed = expenseMapper.markReversed(reversal.getReversalOfId());
        if (reversed == 0 || original == null) {
            throw new IllegalStateException("原支出状态不允许冲销: " + task.getBizNo());
        }
        projectMapper.decrementSpent(original.getProjectId(), original.getAmount());
    }

    private BlockchainTransaction buildTx(ChainTask task, ChainCallResult result, LocalDateTime now) {
        BlockchainTransaction tx = new BlockchainTransaction();
        tx.setTxHash(result.txHash());
        tx.setBizType(task.getBizType());
        tx.setBizId(task.getBizId());
        tx.setBizNo(task.getBizNo());
        tx.setRecordKey(task.getRecordKey());
        // Web3j 网关回传真实地址；Mock 网关留空时沿用占位符（既有行为不变）
        tx.setContractAddress(result.contractAddress() == null ? MOCK_CONTRACT : result.contractAddress());
        tx.setMethod(extractMethod(task.getPayload()));
        tx.setFromAddress(result.fromAddress() == null ? MOCK_OPERATOR : result.fromAddress());
        tx.setStatus("SUCCESS");
        tx.setBlockNumber(result.blockNumber());
        tx.setConfirmedAt(now);
        return tx;
    }

    private String extractMethod(String payload) {
        try {
            com.fasterxml.jackson.databind.JsonNode node =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(payload);
            return node.path("method").asText("unknown");
        } catch (Exception ex) {
            return "unknown";
        }
    }

    // ------------------------------------------------------------------
    // 失败分支（文档 4.5.5 错误分类）
    // ------------------------------------------------------------------

    @Transactional
    public void handleFailure(ChainTask task, ChainCallException ex) {
        boolean permanent = ex.getType() == ChainCallException.Type.PERMANENT;
        int retryCount = (task.getRetryCount() == null ? 0 : task.getRetryCount()) + 1;

        // PERMANENT 不重试（InsufficientBalance/NotOperator 等，重试必然再失败）
        if (permanent || retryCount > properties.maxRetry()) {
            chainTaskMapper.finishDead(task.getId(), summarize(ex));
            markBizFailed(task);
            log.warn("chain task {} dead ({}): {}",
                    task.getTaskNo(), permanent ? "permanent" : "retry exhausted", summarize(ex));
            return;
        }
        chainTaskMapper.retryLater(task.getId(), retryCount,
                utcNow(clock).plusSeconds(backoffSeconds(retryCount)), summarize(ex));
        log.warn("chain task {} scheduled retry #{} in {}s: {}",
                task.getTaskNo(), retryCount, backoffSeconds(retryCount), summarize(ex));
    }

    private void markBizFailed(ChainTask task) {
        switch (task.getBizType()) {
            case "DONATION" -> donationMapper.markFailed(task.getBizId());
            case "EXPENSE", "REVERSAL" -> expenseMapper.markFailed(task.getBizId());
            // PROJECT 没有 FAILED 状态：停在 PUBLISHING 等待管理员重推任务
            case "PROJECT" -> log.warn("project {} publish failed, stays PUBLISHING", task.getBizNo());
            default -> { /* 不可达 */ }
        }
    }

    /** 错误摘要脱敏：last_error 列上限 1000 字符，堆栈类信息不落库。 */
    private String summarize(Exception ex) {
        String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        String oneLine = msg.replaceAll("\\s+", " ").trim();
        return oneLine.length() > 500 ? oneLine.substring(0, 500) : oneLine;
    }
}
