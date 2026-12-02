package com.charitychain.common.config;

import com.charitychain.common.constant.CommonConstants;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * 时间源。
 *
 * <p>统一注入 {@link Clock} 而不是到处调用 {@code LocalDate.now()}，
 * 单号生成、时效判断（如「15 分钟后重试」）才能在测试里用固定时钟复现。</p>
 */
@Configuration
public class TimeConfig {

    @Bean
    public Clock clock() {
        return Clock.system(CommonConstants.BIZ_ZONE);
    }
}
