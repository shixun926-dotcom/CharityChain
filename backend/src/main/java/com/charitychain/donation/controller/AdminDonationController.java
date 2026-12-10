package com.charitychain.donation.controller;

import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.PageResult;
import com.charitychain.donation.dto.AdminDonationQuery;
import com.charitychain.donation.dto.AdminDonationVO;
import com.charitychain.donation.service.DonationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;

/**
 * 管理端捐赠接口（API-42）。
 *
 * <p>权限由 SecurityConfig 的 {@code /api/admin/**} 统一拦截
 * （PLATFORM_ADMIN 或 SYS_ADMIN），本类不再重复判断角色。</p>
 */
@RestController
@RequestMapping("/api/admin/donations")
public class AdminDonationController {

    private final DonationService donationService;

    public AdminDonationController(DonationService donationService) {
        this.donationService = donationService;
    }

    /**
     * API-42 全量捐赠查询。
     *
     * <p>时间参数用带偏移的 ISO-8601（如 {@code 2026-12-01T00:00:00+08:00}），
     * 服务端统一转 UTC 后与库比较，避免前端时区与服务端时区不一致导致的漏查。</p>
     */
    @GetMapping
    public ApiResponse<PageResult<AdminDonationVO>> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String projectNo,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        return ApiResponse.ok(donationService.adminPage(
                new AdminDonationQuery(page, size, projectNo, status, keyword, from, to)));
    }
}
