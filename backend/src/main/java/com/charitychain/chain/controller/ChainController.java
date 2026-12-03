package com.charitychain.chain.controller;

import com.charitychain.chain.dto.ChainTxVO;
import com.charitychain.chain.dto.VerifyVO;
import com.charitychain.chain.service.ChainQueryService;
import com.charitychain.chain.service.ChainVerifyService;
import com.charitychain.common.api.ApiResponse;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.api.PageResult;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.exception.BizException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 公开区块链接口（API-60~64，SecurityConfig 中 GET /api/chain/** 放行）。
 *
 * <p>核验是只读操作，不产生交易；四种结果由前端分别渲染，
 * 尤其是 NOT_ON_CHAIN 不能显示成「数据被篡改」。</p>
 */
@RestController
@RequestMapping("/api/chain")
public class ChainController {

    private final ChainQueryService queryService;
    private final ChainVerifyService verifyService;

    public ChainController(ChainQueryService queryService, ChainVerifyService verifyService) {
        this.queryService = queryService;
        this.verifyService = verifyService;
    }

    /** API-60 链上交易列表。 */
    @GetMapping("/transactions")
    public ApiResponse<PageResult<ChainTxVO>> transactions(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String bizType,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(queryService.pageTransactions(page, size, bizType, status));
    }

    /** API-61 交易详情。 */
    @GetMapping("/transactions/{txHash}")
    public ApiResponse<ChainTxVO> transaction(@PathVariable String txHash) {
        return ApiResponse.ok(queryService.transaction(txHash));
    }

    /** API-62 单条记录验证。 */
    @GetMapping("/verify")
    public ApiResponse<VerifyVO> verify(@RequestParam String recordType, @RequestParam String bizNo) {
        return ApiResponse.ok(verifyService.verify(RecordType.from(recordType), bizNo.trim()));
    }

    /** API-63 项目批量验证。 */
    @GetMapping("/verify/project/{projectNo}")
    public ApiResponse<ChainVerifyService.BatchResult> verifyProject(@PathVariable String projectNo) {
        ChainVerifyService.BatchResult result = verifyService.verifyProject(projectNo);
        if (result == null) {
            throw new BizException(ErrorCode.PROJECT_NOT_FOUND);
        }
        return ApiResponse.ok(result);
    }

    /** API-64 链上项目状态对比。 */
    @GetMapping("/project/{projectNo}")
    public ApiResponse<Map<String, Object>> project(@PathVariable String projectNo) {
        Map<String, Object> result = verifyService.projectChainStatus(projectNo);
        if (result == null) {
            throw new BizException(ErrorCode.PROJECT_NOT_FOUND);
        }
        return ApiResponse.ok(result);
    }
}
