package com.charitychain.donation.controller;

import com.charitychain.audit.annotation.AuditLog;
import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.donation.dto.DonationCreateReq;
import com.charitychain.donation.dto.DonationVO;
import com.charitychain.donation.service.DonationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 捐赠接口（API-40/41）。
 */
@RestController
@RequestMapping("/api/donations")
public class DonationController {

    private final DonationService donationService;

    public DonationController(DonationService donationService) {
        this.donationService = donationService;
    }

    /**
     * API-40 创建捐赠。
     *
     * <p>幂等键从 {@code Idempotency-Key} 请求头取（缺失 → ERR-40005）。
     * 成功返回 <b>202 Accepted</b>：上链是异步的，200 会让前端误以为已经完成
     * （文档 7.5）。幂等重放同样返回 202 与首次数据，不报错。</p>
     */
    @AuditLog(action = "DONATION_CREATE", resourceType = "DONATION")
    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(
            @AuthenticationPrincipal LoginUser principal,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody DonationCreateReq req) {
        DonationVO vo = donationService.create(principal.userId(), idempotencyKey, req);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("donationNo", vo.donationNo());
        data.put("status", vo.status());
        data.put("amount", vo.amount());
        data.put("digest", vo.digest());
        data.put("pollAfterMs", DonationService.POLL_AFTER_MS);
        data.put("pollUrl", "/api/donations/" + vo.donationNo());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(data));
    }

    /** API-41 单笔查询（前端 1.5s 轮询）。本人或管理员可查。 */
    @GetMapping("/{donationNo}")
    public ApiResponse<DonationVO> detail(@AuthenticationPrincipal LoginUser principal,
                                          @PathVariable String donationNo) {
        boolean admin = "PLATFORM_ADMIN".equals(principal.roleCode())
                || "SYS_ADMIN".equals(principal.roleCode());
        return ApiResponse.ok(donationService.getByNo(principal.userId(), admin, donationNo));
    }
}
