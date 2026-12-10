package com.charitychain.audit.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.audit.dto.OperationLogQuery;
import com.charitychain.audit.dto.OperationLogVO;
import com.charitychain.audit.entity.OperationLog;
import com.charitychain.audit.mapper.OperationLogMapper;
import com.charitychain.common.api.PageResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 操作日志写入与查询（F-SY-03 / API-76）。
 *
 * <p>写入用 {@link Propagation#REQUIRES_NEW}：审计记录必须独立于业务事务提交。
 * 业务方法抛异常回滚时「失败的尝试」仍要留下痕迹；若与业务同事务，
 * 回滚会把失败记录一起抹掉，审计就永远看不到攻击/误操作。</p>
 */
@Service
public class OperationLogService {

    private final OperationLogMapper mapper;

    public OperationLogService(OperationLogMapper mapper) {
        this.mapper = mapper;
    }

    /** 由切面调用。独立事务，失败由切面吞掉并记 ERROR 日志，绝不影响业务。 */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void append(OperationLog log) {
        log.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        mapper.insert(log);
    }

    /** API-76 分页查询，按时间倒序（固定排序，不接受用户传入的排序字段）。 */
    public PageResult<OperationLogVO> list(OperationLogQuery query) {
        String action = blankToNull(query.action());
        String username = blankToNull(query.username());

        // 时间入参带时区，统一转 UTC 后再与 DATETIME 列比较（文档 0.2）
        LocalDateTime start = query.startAt() == null ? null
                : LocalDateTime.ofInstant(query.startAt().toInstant(), ZoneOffset.UTC);
        LocalDateTime end = query.endAt() == null ? null
                : LocalDateTime.ofInstant(query.endAt().toInstant(), ZoneOffset.UTC);

        IPage<OperationLog> page = mapper.selectPage(
                new Page<>(query.pageOr(1), query.sizeOr(10)),
                Wrappers.<OperationLog>lambdaQuery()
                        .eq(action != null, OperationLog::getAction, action)
                        .eq(query.userId() != null, OperationLog::getUserId, query.userId())
                        .like(username != null, OperationLog::getUsername, username)
                        .eq(query.success() != null, OperationLog::getSuccess,
                                query.success() == null ? null : (query.success() ? 1 : 0))
                        .ge(start != null, OperationLog::getCreatedAt, start)
                        .le(end != null, OperationLog::getCreatedAt, end)
                        .orderByDesc(OperationLog::getId));

        return PageResult.of(page.getRecords().stream().map(OperationLogVO::of).toList(),
                (int) page.getCurrent(), (int) page.getSize(), page.getTotal());
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
