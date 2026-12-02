package com.charitychain.user.controller;

import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.PageResult;
import com.charitychain.donation.dto.DonationVO;
import com.charitychain.donation.service.DonationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户个人接口（API-06）。
 */
@RestController
@RequestMapping("/api/users/me")
public class UserController {

    private final DonationService donationService;

    public UserController(DonationService donationService) {
        this.donationService = donationService;
    }

    /** API-06 我的捐赠（分页，可按项目筛选）。 */
    @GetMapping("/donations")
    public ApiResponse<PageResult<DonationVO>> myDonations(
            @AuthenticationPrincipal LoginUser principal,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) String projectNo) {
        return ApiResponse.ok(donationService.myPage(principal.userId(), page, size, projectNo));
    }
}
