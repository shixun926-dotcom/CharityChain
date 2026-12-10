package com.charitychain.audit.controller;

import com.charitychain.audit.dto.OperationLogQuery;
import com.charitychain.audit.dto.OperationLogVO;
import com.charitychain.audit.service.OperationLogService;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.PageResult;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 操作日志查询（API-76，SYS_ADMIN）。
 *
 * <p>URL {@code /api/sys/logs} 由 SecurityConfig 限定 SYS_ADMIN；
 * 这里只读，不提供任何修改/删除接口——审计记录只追加（F-SY-03）。</p>
 */
@RestController
@Validated
@RequestMapping("/api/sys/logs")
public class SysLogController {

    private final OperationLogService logService;

    public SysLogController(OperationLogService logService) {
        this.logService = logService;
    }

    @GetMapping
    public ApiResponse<PageResult<OperationLogVO>> list(@Valid OperationLogQuery query) {
        return ApiResponse.ok(logService.list(query));
    }
}
