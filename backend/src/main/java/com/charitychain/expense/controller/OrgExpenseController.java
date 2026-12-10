package com.charitychain.expense.controller;

import com.charitychain.audit.annotation.AuditLog;
import com.charitychain.auth.LoginUser;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.PageResult;
import com.charitychain.expense.dto.ExpenseCreateReq;
import com.charitychain.expense.dto.ExpenseVO;
import com.charitychain.expense.service.ExpenseService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 组织端支出接口（API-50~52）。SecurityConfig 已限定 ORG。
 */
@RestController
@RequestMapping("/api/org/expenses")
public class OrgExpenseController {

    private final ExpenseService expenseService;

    public OrgExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    /** API-50 提交支出申请（链下余额第一道校验在此返回 ERR-40102）。 */
    @AuditLog(action = "EXPENSE_CREATE", resourceType = "EXPENSE")
    @PostMapping
    public ApiResponse<ExpenseVO> create(@AuthenticationPrincipal LoginUser principal,
                                         @Valid @RequestBody ExpenseCreateReq req) {
        return ApiResponse.ok(expenseService.create(principal.userId(), req));
    }

    /** API-51 本组织支出列表。 */
    @GetMapping
    public ApiResponse<PageResult<ExpenseVO>> list(@AuthenticationPrincipal LoginUser principal,
                                                   @RequestParam(defaultValue = "1") Integer page,
                                                   @RequestParam(defaultValue = "10") Integer size,
                                                   @RequestParam(required = false) String projectNo) {
        return ApiResponse.ok(expenseService.orgPage(principal.userId(), page, size, projectNo));
    }

    /** API-52 支出详情（仅本人组织）。 */
    @GetMapping("/{expenseNo}")
    public ApiResponse<ExpenseVO> detail(@AuthenticationPrincipal LoginUser principal,
                                         @PathVariable String expenseNo) {
        return ApiResponse.ok(expenseService.orgDetail(principal.userId(), expenseNo));
    }
}
