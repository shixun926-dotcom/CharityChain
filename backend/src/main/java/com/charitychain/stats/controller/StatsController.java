package com.charitychain.stats.controller;

import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.project.dto.ProjectTraceVO;
import com.charitychain.stats.dto.OrgStatsVO;
import com.charitychain.stats.dto.OverviewVO;
import com.charitychain.stats.dto.ProjectRankVO;
import com.charitychain.stats.dto.TrendPointVO;
import com.charitychain.stats.service.StatsService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 统计接口（API-22 / API-70~73）。
 *
 * <p>公开统计走 /api/stats/**（SecurityConfig 放行 GET）；组织统计走 /api/org/**
 * （ORG 角色），数据与前端 mock 同名，切换真后端页面无需改动。</p>
 */
@RestController
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    /** API-70 平台概览。 */
    @GetMapping("/api/stats/overview")
    public ApiResponse<OverviewVO> overview() {
        return ApiResponse.ok(statsService.overview());
    }

    /** API-71 捐赠趋势（近 N 天，默认 14）。 */
    @GetMapping("/api/stats/trend")
    public ApiResponse<List<TrendPointVO>> trend(@RequestParam(defaultValue = "14") Integer days) {
        return ApiResponse.ok(statsService.trend(days));
    }

    /** API-72 项目排行（默认前 5）。 */
    @GetMapping("/api/stats/projects/rank")
    public ApiResponse<List<ProjectRankVO>> rank(@RequestParam(defaultValue = "5") Integer limit) {
        return ApiResponse.ok(statsService.projectRank(limit));
    }

    /** API-22 项目资金流向聚合（公开，与 /api/projects/{no}/trace 同义）。 */
    @GetMapping("/api/projects/{projectNo}/trace")
    public ApiResponse<ProjectTraceVO> trace(@PathVariable String projectNo) {
        return ApiResponse.ok(statsService.trace(projectNo));
    }

    /** API-73 组织维度统计。 */
    @GetMapping("/api/org/stats")
    public ApiResponse<OrgStatsVO> orgStats(@AuthenticationPrincipal LoginUser principal) {
        return ApiResponse.ok(statsService.orgStats(principal.userId()));
    }
}
