package com.charitychain.chain.controller;

import com.charitychain.audit.annotation.AuditLog;
import com.charitychain.chain.dto.ChainHealthVO;
import com.charitychain.chain.dto.ChainTaskVO;
import com.charitychain.chain.service.ChainQueryService;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.PageResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 系统管理员上链任务运维接口（API-65~67，/api/sys/** 仅 SYS_ADMIN）。
 */
@RestController
@RequestMapping("/api/sys")
public class SysChainController {

    private final ChainQueryService queryService;

    public SysChainController(ChainQueryService queryService) {
        this.queryService = queryService;
    }

    /** API-65 上链任务列表。 */
    @GetMapping("/chain-tasks")
    public ApiResponse<PageResult<ChainTaskVO>> tasks(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(queryService.pageTasks(page, size, status));
    }

    /** API-66 重推失败任务。 */
    @AuditLog(action = "CHAIN_TASK_RETRY", resourceType = "CHAIN_TASK")
    @PostMapping("/chain-tasks/{taskNo}/retry")
    public ApiResponse<Map<String, Object>> retry(@PathVariable String taskNo) {
        return ApiResponse.ok(queryService.retry(taskNo));
    }

    /** API-67 链上健康度。 */
    @GetMapping("/chain/health")
    public ApiResponse<ChainHealthVO> health() {
        return ApiResponse.ok(queryService.health());
    }
}
