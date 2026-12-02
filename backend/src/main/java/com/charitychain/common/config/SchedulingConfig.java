package com.charitychain.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 开启 @Scheduled：上链任务调度器（文档 4.5.3）按 fixedDelay=2s 扫描。
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
