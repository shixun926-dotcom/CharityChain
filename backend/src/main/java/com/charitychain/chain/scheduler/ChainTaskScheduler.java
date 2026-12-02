package com.charitychain.chain.scheduler;

import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.chain.properties.ChainProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 上链任务调度器（文档 4.5.3）。
 *
 * <p>设计要点：</p>
 * <ul>
 *   <li>单线程串行投递（{@code fixedDelay} 保证不重叠），课程项目规模下最简单且无 nonce 冲突
 *       （文档 4.5.7）；</li>
 *   <li>每轮先做 {@code SENDING} 超时回收——进程崩溃在 SENDING 阶段的任务必须能被救回
 *       （文档 4.5.6），否则一次 OOM 就让任务永久卡死；</li>
 *   <li>抢占用条件更新 {@link ChainTaskMapper#markSending}，多实例部署也安全；</li>
 *   <li>调度器自身的异常必须兜住：数据库抖动不能把 @Scheduled 线程打死。</li>
 * </ul>
 */
@Component
public class ChainTaskScheduler {

    private static final Logger log = LoggerFactory.getLogger(ChainTaskScheduler.class);

    private final ChainProperties properties;

    private final ChainTaskMapper chainTaskMapper;

    private final ChainTaskExecutor executor;

    public ChainTaskScheduler(ChainProperties properties, ChainTaskMapper chainTaskMapper,
                              ChainTaskExecutor executor) {
        this.properties = properties;
        this.chainTaskMapper = chainTaskMapper;
        this.executor = executor;
    }

    /** 每 2 秒一轮（上一轮结束后计时），与文档 4.5.3 一致。 */
    @Scheduled(fixedDelay = 2000)
    public void dispatch() {
        if (!properties.schedulerEnabled()) {
            return;
        }
        try {
            // 1. 崩溃恢复：SENDING 超时的任务重置回 RETRY_WAIT
            chainTaskMapper.recycleStaleSending(properties.sendingTimeoutSeconds());

            // 2. 拾取到期任务
            List<ChainTask> tasks = chainTaskMapper.selectDispatchable(properties.dispatchBatchSize());
            for (ChainTask task : tasks) {
                // 3. 乐观抢占：抢不到说明被其他实例处理，跳过
                int locked = chainTaskMapper.markSending(task.getId());
                if (locked == 0) {
                    continue;
                }
                try {
                    executor.execute(task);
                } catch (Exception ex) {
                    // 执行器内部已兜底，这里防御调度线程被单条任务拖死
                    log.error("chain task {} dispatch failed", task.getTaskNo(), ex);
                }
            }
        } catch (Exception ex) {
            // 数据库不可达等环境问题：记 WARN 降级运行，等下一轮恢复
            log.warn("chain task dispatch round failed: {}", ex.getMessage());
        }
    }
}
