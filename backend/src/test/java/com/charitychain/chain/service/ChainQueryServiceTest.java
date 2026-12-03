package com.charitychain.chain.service;

import com.charitychain.chain.dto.ChainHealthVO;
import com.charitychain.chain.dto.ChainTaskVO;
import com.charitychain.chain.entity.ChainTask;
import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.chain.mapper.ChainTaskMapper;
import com.charitychain.chain.properties.ChainProperties;
import com.charitychain.common.api.PageResult;
import com.charitychain.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 链上运维查询测试：重推状态机与健康度口径。 */
class ChainQueryServiceTest {

    private BlockchainTxMapper txMapper;
    private ChainTaskMapper taskMapper;
    private ChainQueryService service;

    @BeforeEach
    void setUp() {
        txMapper = mock(BlockchainTxMapper.class);
        taskMapper = mock(ChainTaskMapper.class);
        ChainProperties properties = new ChainProperties(true, "mock", 5, 300, 50);
        service = new ChainQueryService(txMapper, taskMapper, properties);
    }

    private static ChainTask task(String status) {
        ChainTask t = new ChainTask();
        t.setId(1L);
        t.setTaskNo("TASK20261202000001");
        t.setBizType("DONATION");
        t.setBizNo("DNT20261202000137");
        t.setStatus(status);
        t.setRetryCount(5);
        return t;
    }

    @Test
    @DisplayName("API-66 DEAD 任务可重推")
    void retryDeadTask() {
        when(taskMapper.selectByTaskNo("TASK20261202000001")).thenReturn(task("DEAD"));
        when(taskMapper.requeue(1L)).thenReturn(1);

        Map<String, Object> result = service.retry("TASK20261202000001");

        assertThat(result.get("status")).isEqualTo("PENDING");
        verify(taskMapper).requeue(1L);
    }

    @Test
    @DisplayName("API-66 SUCCESS 任务拒绝重推，防重复投递")
    void rejectRetryForSuccessTask() {
        when(taskMapper.selectByTaskNo("TASK20261202000001")).thenReturn(task("SUCCESS"));

        assertThatThrownBy(() -> service.retry("TASK20261202000001"))
                .isInstanceOf(BizException.class);
    }

    @Test
    @DisplayName("API-67 健康度：成功率 = 成功任务 / 总任务")
    void health() {
        ChainTaskMapper.StatusCount s1 = new ChainTaskMapper.StatusCount();
        s1.setStatus("SUCCESS");
        s1.setCnt(8);
        ChainTaskMapper.StatusCount s2 = new ChainTaskMapper.StatusCount();
        s2.setStatus("DEAD");
        s2.setCnt(2);
        when(taskMapper.countGroupByStatus()).thenReturn(List.of(s1, s2));
        when(txMapper.countSuccess()).thenReturn(8L);

        ChainHealthVO vo = service.health();

        assertThat(vo.totalTasks()).isEqualTo(10);
        assertThat(vo.successRate()).isEqualTo(0.8);
        assertThat(vo.gatewayMode()).isEqualTo("mock");
        assertThat(vo.schedulerEnabled()).isTrue();
    }

    @Test
    @DisplayName("API-65 任务分页：无状态过滤时返回全量")
    @SuppressWarnings("unchecked")
    void pageTasks() {
        Page<ChainTask> pageResult = new Page<>(1, 10);
        pageResult.setRecords(List.of(task("PENDING")));
        pageResult.setTotal(1);
        when(taskMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class))).thenReturn(pageResult);

        PageResult<ChainTaskVO> result = service.pageTasks(1, 10, null);

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getList()).hasSize(1);
        assertThat(result.getList().get(0).taskNo()).isEqualTo("TASK20261202000001");
    }
}
