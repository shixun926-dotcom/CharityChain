package com.charitychain.maintenance;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 维护任务调度（F-SY-04 + 文档 10.6）。
 *
 * <p>每个任务单独 try-catch：一个任务抛异常不能影响其他任务，更不能把
 * {@code @Scheduled} 线程打死（与 {@code ChainTaskScheduler} 同一纪律）。</p>
 *
 * <p>cron 全部走配置，答辩现场可以把「到期关闭」临时改成每秒跑一次来演示，
 * 不用重新打包。</p>
 */
@Component
public class MaintenanceScheduler {

    private static final Logger log = LoggerFactory.getLogger(MaintenanceScheduler.class);

    private final MaintenanceService maintenanceService;

    private final MaintenanceProperties properties;

    public MaintenanceScheduler(MaintenanceService maintenanceService,
                                MaintenanceProperties properties) {
        this.maintenanceService = maintenanceService;
        this.properties = properties;
    }

    /** 项目到期关闭：每小时第 5 分钟。 */
    @Scheduled(cron = "${app.maintenance.close-expired-cron:0 5 * * * *}")
    public void closeExpiredProjects() {
        run("closeExpiredProjects", maintenanceService::closeExpiredProjects);
    }

    /** 状态对账：每小时第 20 分钟（错开到期关闭，避免同时抢连接）。 */
    @Scheduled(cron = "${app.maintenance.reconcile-cron:0 20 * * * *}")
    public void reconcileBusinessStatus() {
        run("reconcileBusinessStatus", maintenanceService::reconcileBusinessStatus);
    }

    /** 汇总校验：每天 03:10。只告警，不改数据。 */
    @Scheduled(cron = "${app.maintenance.aggregate-cron:0 10 3 * * *}")
    public void checkAggregates() {
        run("checkAggregates", maintenanceService::checkAggregates);
    }

    /** 摘要巡检：每天 03:30。 */
    @Scheduled(cron = "${app.maintenance.patrol-cron:0 30 3 * * *}")
    public void patrolDigests() {
        run("patrolDigests", maintenanceService::patrolDigests);
    }

    /** 死任务清理：每天 04:00。 */
    @Scheduled(cron = "${app.maintenance.purge-cron:0 0 4 * * *}")
    public void purgeDeadTasks() {
        run("purgeDeadTasks", maintenanceService::purgeDeadTasks);
    }

    private void run(String name, Runnable task) {
        if (!properties.isEnabled()) {
            log.debug("maintenance task {} skipped (disabled)", name);
            return;
        }
        long start = System.currentTimeMillis();
        try {
            task.run();
        } catch (Exception ex) {
            // 这里必须吞掉异常并记录：@Scheduled 方法抛出会让后续调度继续，
            // 但日志会丢失上下文，排查时看不到是哪个任务挂的
            log.error("maintenance task {} failed", name, ex);
        } finally {
            long cost = System.currentTimeMillis() - start;
            if (cost > 5_000) {
                log.warn("maintenance task {} took {} ms", name, cost);
            }
        }
    }
}
