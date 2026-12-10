package com.charitychain.project.controller;

import com.charitychain.audit.annotation.AuditLog;
import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.PageResult;
import com.charitychain.project.dto.ProgressCreateReq;
import com.charitychain.project.dto.ProjectQuery;
import com.charitychain.project.dto.ProjectUpsertReq;
import com.charitychain.project.dto.ProjectVO;
import com.charitychain.project.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 组织端项目接口（API-25~30）。SecurityConfig 已限定 ORG 角色；
 * 「这条数据是不是他的」在 Service 内做数据归属校验（文档 2.3）。
 */
@RestController
@RequestMapping("/api/org/projects")
public class OrgProjectController {

    private final ProjectService projectService;

    public OrgProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    /** API-25 我的项目列表（全状态，可按状态筛选）。 */
    @GetMapping
    public ApiResponse<PageResult<ProjectVO>> myProjects(@AuthenticationPrincipal LoginUser principal,
                                                         @RequestParam(required = false) Integer page,
                                                         @RequestParam(required = false) Integer size,
                                                         @RequestParam(required = false) String keyword,
                                                         @RequestParam(required = false) String status) {
        return ApiResponse.ok(projectService.orgPage(principal.userId(),
                new ProjectQuery(page, size, keyword, null, status)));
    }

    /** API-26 创建项目（草稿）。 */
    @AuditLog(action = "PROJECT_CREATE", resourceType = "PROJECT")
    @PostMapping
    public ApiResponse<ProjectVO> create(@AuthenticationPrincipal LoginUser principal,
                                         @Valid @RequestBody ProjectUpsertReq req) {
        return ApiResponse.ok(projectService.orgCreate(principal.userId(), req));
    }

    /** API-27 编辑项目（仅草稿/被驳回）。 */
    @AuditLog(action = "PROJECT_UPDATE", resourceType = "PROJECT")
    @PutMapping("/{projectNo}")
    public ApiResponse<ProjectVO> update(@AuthenticationPrincipal LoginUser principal,
                                         @PathVariable String projectNo,
                                         @Valid @RequestBody ProjectUpsertReq req) {
        return ApiResponse.ok(projectService.orgUpdate(principal.userId(), projectNo, req));
    }

    /** API-28 提交审核。 */
    @AuditLog(action = "PROJECT_SUBMIT", resourceType = "PROJECT")
    @PostMapping("/{projectNo}/submit")
    public ApiResponse<ProjectVO> submit(@AuthenticationPrincipal LoginUser principal,
                                         @PathVariable String projectNo) {
        projectService.orgSubmit(principal.userId(), projectNo);
        return ApiResponse.ok(projectService.detail(projectNo, principal.userId(), false));
    }

    /** API-29 删除草稿。 */
    @AuditLog(action = "PROJECT_DELETE", resourceType = "PROJECT")
    @DeleteMapping("/{projectNo}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal LoginUser principal,
                                    @PathVariable String projectNo) {
        projectService.orgDelete(principal.userId(), projectNo);
        return ApiResponse.ok();
    }

    /** API-30 发布执行进度。 */
    @AuditLog(action = "PROGRESS_PUBLISH", resourceType = "PROJECT")
    @PostMapping("/{projectNo}/progress")
    public ApiResponse<Void> publishProgress(@AuthenticationPrincipal LoginUser principal,
                                             @PathVariable String projectNo,
                                             @Valid @RequestBody ProgressCreateReq req) {
        projectService.orgPublishProgress(principal.userId(), projectNo, req);
        return ApiResponse.ok();
    }
}
