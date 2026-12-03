package com.charitychain.chain.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.chain.dto.ChainHealthVO;
import com.charitychain.chain.dto.ChainTaskVO;
import com.charitychain.chain.dto.ChainTxVO;
import com.charitychain.chain.entity.BlockchainTransaction;
import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.chain.properties.ChainProperties;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.api.PageResult;
import com.charitychain.common.constant.CommonConstants;
import com.charitychain.common.exception.BizException;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 链上台账与任务运维查询（API-60 / 61 / 65 / 66 / 67）。
 *
 * <p>查询全部只读，唯一写操作是 API-66 的人工重推——它只改 chain_task 状态，
 * 不碰业务记录；业务状态的恢复由调度器下次投递成功后的回写完成。</p>
 */
@Service
public class ChainQueryService {

    private final BlockchainTxMapper txMapper;
    private final ChainTaskMapper taskMapper;
    private final ChainProperties properties;

    public ChainQueryService(BlockchainTxMapper txMapper, ChainTaskMapper taskMapper,
                             ChainProperties properties) {
        this.txMapper = txMapper;
        this.taskMapper = taskMapper;
        this.properties = properties;
    }

    /** API-60 链上交易分页。 */
    public PageResult<ChainTxVO> pageTransactions(Integer page, Integer size, String bizType, String status) {
        int p = page == null ? CommonConstants.DEFAULT_PAGE : page;
        int s = size == null ? CommonConstants.DEFAULT_PAGE_SIZE : size;
        Page<BlockchainTransaction> query = new Page<>(p, s);
        Page<BlockchainTransaction> result = txMapper.selectPage(query, normalize(bizType), normalize(status));
        List<ChainTxVO> list = result.getRecords().stream().map(ChainTxVO::of).toList();
        return PageResult.of(list, p, s, result.getTotal());
    }

    /** API-61 交易详情。 */
    public ChainTxVO transaction(String txHash) {
        BlockchainTransaction tx = txMapper.selectByTxHash(txHash);
        if (tx == null) {
            throw new BizException(ErrorCode.CHAIN_RECORD_NOT_FOUND, "未找到该交易：" + txHash);
        }
        return ChainTxVO.of(tx);
    }

    /** API-65 上链任务分页，可按状态过滤。 */
    public PageResult<ChainTaskVO> pageTasks(Integer page, Integer size, String status) {
        int p = page == null ? CommonConstants.DEFAULT_PAGE : page;
        int s = size == null ? CommonConstants.DEFAULT_PAGE_SIZE : size;
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<ChainTask> query = new Page<>(p, s);
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ChainTask> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ChainTask>()
                        .orderByDesc(ChainTask::getId);
        if (status != null && !status.isBlank()) {
            wrapper.eq(ChainTask::getStatus, status.trim().toUpperCase());
        }
        Page<ChainTask> result = taskMapper.selectPage(query, wrapper);
        return PageResult.of(result.getRecords().stream().map(ChainTaskVO::of).toList(),
                p, s, result.getTotal());
    }

    /** API-66 重推失败任务：只有 DEAD 可重推，防止重复投递已成功任务。 */
    public Map<String, Object> retry(String taskNo) {
        ChainTask task = taskMapper.selectByTaskNo(taskNo);
        if (task == null) {
            throw new BizException(ErrorCode.RESOURCE_NOT_FOUND, "未找到上链任务：" + taskNo);
        }
        if (!"DEAD".equals(task.getStatus())) {
            throw new BizException(ErrorCode.PROJECT_STATUS_CONFLICT,
                    "仅 DEAD 状态可人工重推，当前状态：" + task.getStatus());
        }
        if (taskMapper.requeue(task.getId()) == 0) {
            // 并发下被其他管理员先重推：按「已受理」返回而不是报错
            return summary(task, "任务已由其他管理员重推");
        }
        return summary(task, "任务已重新入队，等待调度器投递");
    }

    /** API-67 链上健康度：任务状态分布 + 成功率 + 网关模式。 */
    public ChainHealthVO health() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (ChainTaskMapper.StatusCount row : taskMapper.countGroupByStatus()) {
            counts.put(row.getStatus(), row.getCnt());
        }
        long pending = counts.getOrDefault("PENDING", 0L);
        long sending = counts.getOrDefault("SENDING", 0L);
        long retryWait = counts.getOrDefault("RETRY_WAIT", 0L);
        long success = counts.getOrDefault("SUCCESS", 0L);
        long dead = counts.getOrDefault("DEAD", 0L);
        long total = pending + sending + retryWait + success + dead;
        double rate = total == 0 ? 1.0 : (double) success / total;

        return new ChainHealthVO(properties.gatewayMode(), properties.schedulerEnabled(),
                pending, sending, retryWait, success, dead, total,
                txMapper.countSuccess(), rate);
    }

    private Map<String, Object> summary(ChainTask task, String hint) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskNo", task.getTaskNo());
        data.put("bizType", task.getBizType());
        data.put("bizNo", task.getBizNo());
        data.put("status", "PENDING");
        data.put("hint", hint);
        return data;
    }

    private static String normalize(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim().toUpperCase();
    }
}
