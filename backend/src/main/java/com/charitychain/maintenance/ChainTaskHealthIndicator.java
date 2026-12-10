package com.charitychain.maintenance;

import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.chain.properties.ChainProperties;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 上链队列健康度（F-SY-05 的自定义检查项之一）。
 *
 * <p>纳入 {@code /actuator/health} 的 {@code chainTasks} 组件，暴露：
 * 网关模式、在途任务数、需人工处理的 DEAD 数。</p>
 *
 * <p>判断口径刻意保守：<b>DEAD &gt; 0 才降级</b>。在途任务多不是故障（可能正是高峰），
 * 而 DEAD 意味着系统已经放弃自动重试、必须有人介入。降级状态映射到 HTTP 200，
 * 避免负载均衡因为「有历史失败任务」就把健康实例摘掉。</p>
 *
 * <p>⚠️ 本检查不发起 RPC 调用：健康探针必须快且无副作用，链节点连通性由
 * API-67（链上健康度）与 Web3j 网关启动预检覆盖。</p>
 */
@Component("chainTasks")
public class ChainTaskHealthIndicator implements HealthIndicator {

    private final ChainTaskMapper chainTaskMapper;

    private final ChainProperties chainProperties;

    public ChainTaskHealthIndicator(ChainTaskMapper chainTaskMapper,
                                    ChainProperties chainProperties) {
        this.chainTaskMapper = chainTaskMapper;
        this.chainProperties = chainProperties;
    }

    @Override
    public Health health() {
        List<ChainTaskMapper.StatusCount> counts = chainTaskMapper.countGroupByStatus();
        long pending = 0;
        long dead = 0;
        if (counts != null) {
            for (ChainTaskMapper.StatusCount row : counts) {
                if ("DEAD".equals(row.getStatus())) {
                    dead = row.getCnt();
                } else {
                    pending += row.getCnt();
                }
            }
        }
        Health.Builder builder = dead > 0 ? Health.status("DEGRADED") : Health.up();
        return builder
                .withDetail("mode", chainProperties.gatewayMode())
                .withDetail("pendingTasks", pending)
                .withDetail("deadTasks", dead)
                .build();
    }
}
