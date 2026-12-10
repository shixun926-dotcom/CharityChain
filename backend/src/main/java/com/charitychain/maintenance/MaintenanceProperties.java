package com.charitychain.maintenance;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 维护任务配置（{@code app.maintenance.*}）。
 *
 * <p>cron 也放在配置里，答辩现场可以临时改成 {@code 0 * * * * *} 演示「到期自动关闭」，
 * 而不用改代码重新打包。</p>
 */
@Component
@ConfigurationProperties(prefix = "app.maintenance")
public class MaintenanceProperties {

    /** 总开关：关掉后所有维护任务空转，便于本地调试时减少干扰。 */
    private boolean enabled = true;

    /** 单次对账/校验最多处理多少条，防止一次拉爆内存或长时间占用连接。 */
    private int batchSize = 200;

    /** 摘要巡检抽样条数（每条会读一次链上，web3j 模式下别设太大）。 */
    private int digestSampleSize = 20;

    /** DEAD 任务保留天数，超期才允许清理。 */
    private int deadTaskRetentionDays = 30;

    /** 汇总校验单次最多报告多少条偏差。 */
    private int aggregateMismatchLimit = 50;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }

    public int getDigestSampleSize() {
        return digestSampleSize;
    }

    public void setDigestSampleSize(int digestSampleSize) {
        this.digestSampleSize = digestSampleSize;
    }

    public int getDeadTaskRetentionDays() {
        return deadTaskRetentionDays;
    }

    public void setDeadTaskRetentionDays(int deadTaskRetentionDays) {
        this.deadTaskRetentionDays = deadTaskRetentionDays;
    }

    public int getAggregateMismatchLimit() {
        return aggregateMismatchLimit;
    }

    public void setAggregateMismatchLimit(int aggregateMismatchLimit) {
        this.aggregateMismatchLimit = aggregateMismatchLimit;
    }
}
