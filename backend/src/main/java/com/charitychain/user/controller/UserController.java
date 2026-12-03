package com.charitychain.user.controller;

import com.charitychain.auth.LoginUser;
import com.charitychain.auth.dto.UserVO;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.PageResult;
import com.charitychain.donation.dto.DonationVO;
import com.charitychain.donation.service.DonationService;
import com.charitychain.user.dto.ProfileUpdateReq;
import com.charitychain.user.service.UserProfileService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户个人接口（API-05/06）。
 */
@RestController
@RequestMapping("/api/users/me")
public class UserController {

    private final DonationService donationService;

    private final UserProfileService userProfileService;

    public UserController(DonationService donationService, UserProfileService userProfileService) {
        this.donationService = donationService;
        this.userProfileService = userProfileService;
    }

    /** API-05 修改个人资料（昵称/邮箱/组织信息，字段白名单在 Service 入口固定）。 */
    @PutMapping
    public ApiResponse<UserVO> updateProfile(@AuthenticationPrincipal LoginUser principal,
                                             @Valid @RequestBody ProfileUpdateReq req) {
        return ApiResponse.ok(userProfileService.update(principal, req));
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
