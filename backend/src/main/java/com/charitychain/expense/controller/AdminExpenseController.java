package com.charitychain.expense.controller;

import com.charitychain.audit.annotation.AuditLog;
import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.PageResult;
import com.charitychain.expense.dto.ExpenseVO;
import com.charitychain.expense.service.ExpenseService;
import jakarta.validation.constraints.NotBlank;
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
 * 管理端支出接口（API-53~55）。SecurityConfig 已限定 PLATFORM_ADMIN / SYS_ADMIN。
 */
@RestController
@RequestMapping("/api/admin/expenses")
public class AdminExpenseController {

    private final ExpenseService expenseService;

    public AdminExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    /** 通用审核请求体（与 API-54 文档一致）。 */
    public record ReviewReq(Boolean approved, String remark) {
    }

    /** 冲销请求体：reason 必填（文档 4.4）。 */
    public record ReverseReq(@NotBlank(message = "冲销必须填写原因") String reason) {
    }

    /** API-53 支出列表（可按状态过滤，默认按提交顺序正序）。 */
    @GetMapping
    public ApiResponse<PageResult<ExpenseVO>> list(@RequestParam(defaultValue = "1") Integer page,
                                                   @RequestParam(defaultValue = "10") Integer size,
                                                   @RequestParam(required = false) String status) {
        return ApiResponse.ok(expenseService.adminPage(page, size, status));
    }

    /** API-54 审核支出：通过 → APPROVED + 上链任务；驳回 → REJECTED（remark 必填）。 */
    @AuditLog(action = "EXPENSE_REVIEW", resourceType = "EXPENSE")
    @PostMapping("/{expenseNo}/review")
    public ApiResponse<Map<String, Object>> review(@AuthenticationPrincipal LoginUser principal,
                                                   @PathVariable String expenseNo,
                                                   @RequestBody ReviewReq req) {
        boolean approved = req != null && Boolean.TRUE.equals(req.approved());
        String remark = req == null ? null : req.remark();
        return ApiResponse.ok(expenseService.review(principal.userId(), expenseNo, approved, remark));
    }

    /** API-55 发起冲销（reason 必填，文档 4.4）。 */
    @AuditLog(action = "EXPENSE_REVERSAL", resourceType = "EXPENSE")
    @PostMapping("/{expenseNo}/reverse")
    public ApiResponse<Map<String, Object>> reverse(@AuthenticationPrincipal LoginUser principal,
                                                    @PathVariable String expenseNo,
                                                    @RequestBody ReverseReq req) {
        return ApiResponse.ok(expenseService.reverse(principal.userId(), expenseNo,
                req == null ? null : req.reason()));
    }
}
