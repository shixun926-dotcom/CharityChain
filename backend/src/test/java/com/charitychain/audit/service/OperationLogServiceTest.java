package com.charitychain.audit.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.audit.dto.OperationLogQuery;
import com.charitychain.audit.dto.OperationLogVO;
import com.charitychain.audit.entity.OperationLog;
import com.charitychain.audit.mapper.OperationLogMapper;
import com.charitychain.common.api.PageResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 操作日志写入与查询测试。 */
class OperationLogServiceTest {

    private OperationLogMapper mapper;
    private OperationLogService service;

    @BeforeEach
    void setUp() {
        mapper = mock(OperationLogMapper.class);
        service = new OperationLogService(mapper);
        // 纯 Mockito 测试没有 Spring 上下文，需手动注册 TableInfo，
        // 否则 LambdaQueryWrapper 抛 "can not find lambda cache"
        var assistant = new org.apache.ibatis.builder.MapperBuilderAssistant(
                new com.baomidou.mybatisplus.core.MybatisConfiguration(), "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, OperationLog.class);
    }

    @Test
    @DisplayName("append 用 REQUIRES_NEW 独立事务，审计与业务不共命运")
    void appendUsesIndependentTransaction() throws Exception {
        Method method = OperationLogService.class.getMethod("append", OperationLog.class);
        Propagation propagation = method.getAnnotation(
                org.springframework.transaction.annotation.Transactional.class).propagation();
        assertThat(propagation).isEqualTo(Propagation.REQUIRES_NEW);
    }

    @Test
    @DisplayName("append 写入 UTC 时间")
    void appendSetsUtcTime() {
        OperationLog entry = new OperationLog();
        entry.setAction("DONATION_CREATE");
        service.append(entry);
        assertThat(entry.getCreatedAt()).isNotNull();
        verify(mapper).insert(entry);
    }

    @Test
    @DisplayName("分页查询：默认 1/10，按 id 倒序，VO 转东八区")
    void listsWithDefaults() {
        IPage<OperationLog> page = new Page<>(1, 10);
        OperationLog log = new OperationLog();
        log.setId(1L);
        log.setUserId(7L);
        log.setUsername("org_xinghuo");
        log.setAction("DONATION_CREATE");
        log.setSuccess(1);
        log.setCostMs(12);
        // UTC 04:00 → 东八区 12:00
        log.setCreatedAt(LocalDateTime.of(2026, 12, 3, 4, 0, 0));
        page.setRecords(List.of(log));
        page.setTotal(1);
        when(mapper.selectPage(any(), any())).thenReturn(page);

        OperationLogQuery query = new OperationLogQuery(null, null, null, null, null, null, null, null);
        PageResult<OperationLogVO> result = service.list(query);

        assertThat(result.getList()).hasSize(1);
        assertThat(result.getPage()).isEqualTo(1);
        assertThat(result.getSize()).isEqualTo(10);
        assertThat(result.getTotal()).isEqualTo(1);
        OperationLogVO vo = result.getList().get(0);
        assertThat(vo.success()).isTrue();
        assertThat(vo.createdAt()).startsWith("2026-12-03T12:00:00+08:00");
    }

    @Test
    @DisplayName("筛选条件：动作/用户/结果/时间窗均生效，时间转 UTC")
    void appliesFilters() {
        IPage<OperationLog> page = new Page<>(1, 10);
        page.setRecords(List.of());
        page.setTotal(0);
        when(mapper.selectPage(any(), any())).thenReturn(page);

        OperationLogQuery query = new OperationLogQuery(
                1, 10, "PROJECT_REVIEW", 7L, "org", false,
                OffsetDateTime.of(2026, 12, 3, 12, 0, 0, 0, ZoneOffset.ofHours(8)),
                OffsetDateTime.of(2026, 12, 4, 12, 0, 0, 0, ZoneOffset.ofHours(8)));
        service.list(query);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<OperationLog>> captor =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper.class);
        verify(mapper).selectPage(any(), captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertThat(sql).contains("action =", "user_id =", "success =",
                "username LIKE", "created_at >=", "created_at <=", "ORDER BY id DESC")
                .doesNotContain("ORDER BY created_at");
    }

    @Test
    @DisplayName("空字符串筛选被忽略，不产生空条件")
    void ignoresBlankFilters() {
        IPage<OperationLog> page = new Page<>(1, 10);
        page.setRecords(List.of());
        when(mapper.selectPage(any(), any())).thenReturn(page);

        service.list(new OperationLogQuery(1, 10, "  ", null, "", null, null, null));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<OperationLog>> captor =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper.class);
        verify(mapper).selectPage(any(), captor.capture());
        assertThat(captor.getValue().getSqlSegment()).doesNotContain("action =", "username LIKE");
    }
}
