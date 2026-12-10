package com.charitychain.project.controller;

import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.PageResult;
import com.charitychain.project.dto.FundFlowVO;
import com.charitychain.project.dto.ProjectQuery;
import com.charitychain.project.dto.ProjectVO;
import com.charitychain.project.service.ProjectService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 公开项目接口（API-20~24）。游客可访问（SecurityConfig 中 GET 放行）。
 *
 * <p>详情接口区分登录态：未发布项目只有创建者与管理员可见，
 * 因此这里注入 {@code principal}（可能为 null）传给 Service。</p>
 */
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    /** API-20 公开项目列表。 */
    @GetMapping
    public ApiResponse<PageResult<ProjectVO>> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String categoryCode) {
        return ApiResponse.ok(projectService.pagePublic(new ProjectQuery(page, size, keyword, categoryCode, null)));
    }

    /** API-21 项目详情。 */
    @GetMapping("/{projectNo}")
    public ApiResponse<ProjectVO> detail(@PathVariable String projectNo,
                                         @AuthenticationPrincipal LoginUser principal) {
        boolean admin = principal != null
                && ("PLATFORM_ADMIN".equals(principal.roleCode()) || "SYS_ADMIN".equals(principal.roleCode()));
        return ApiResponse.ok(projectService.detail(projectNo,
                principal == null ? null : principal.userId(), admin));
    }

    /** API-23 资金流水分页（direction 可选：IN 收入 / OUT 支出，不传为全部）。 */
    @GetMapping("/{projectNo}/records")
    public ApiResponse<PageResult<FundFlowVO>> records(@PathVariable String projectNo,
                                                       @RequestParam(defaultValue = "1") Integer page,
                                                       @RequestParam(defaultValue = "10") Integer size,
                                                       @RequestParam(required = false) String direction) {
        return ApiResponse.ok(projectService.pageRecords(projectNo, page, size, direction));
    }

    /** API-24 执行进度列表。 */
    @GetMapping("/{projectNo}/progress")
    public ApiResponse<List<ProjectVO.ProgressVO>> progress(@PathVariable String projectNo) {
        return ApiResponse.ok(projectService.progress(projectNo));
    }
}
