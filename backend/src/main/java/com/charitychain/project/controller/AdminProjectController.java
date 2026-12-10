package com.charitychain.project.controller;

import com.charitychain.audit.annotation.AuditLog;
import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.PageResult;
import com.charitychain.project.dto.ProjectQuery;
import com.charitychain.project.dto.ProjectVO;
import com.charitychain.project.dto.ReviewReq;
import com.charitychain.project.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 管理端项目接口（API-31/32）。SecurityConfig 已限定 PLATFORM_ADMIN / SYS_ADMIN。
 */
@RestController
@RequestMapping("/api/admin/projects")
public class AdminProjectController {

    private final ProjectService projectService;

    public AdminProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    /** API-31 项目列表（可按状态过滤，如 status=PENDING_REVIEW）。 */
    @GetMapping
    public ApiResponse<PageResult<ProjectVO>> list(@RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String status) {
        return ApiResponse.ok(projectService.adminPage(new ProjectQuery(page, size, keyword, null, status)));
    }

    /**
     * API-32 审核项目。
     * 通过时返回 {@code status=PUBLISHING + chainTaskNo}——前端必须据此提示「正在上链」，
     * 而不是当成已经上线（文档 7.5）。
     */
    @AuditLog(action = "PROJECT_REVIEW", resourceType = "PROJECT")
    @PostMapping("/{projectNo}/review")
    public ApiResponse<Map<String, Object>> review(@AuthenticationPrincipal LoginUser principal,
                                                   @PathVariable String projectNo,
                                                   @Valid @RequestBody ReviewReq req) {
        return ApiResponse.ok(projectService.adminReview(principal.userId(), projectNo,
                req.approved(), req.remark()));
    }
}
