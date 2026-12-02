package com.charitychain.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 审核请求（API-32 项目 / API-54 支出共用结构）。
 * 驳回时 {@code remark} 必填（ERR-30009 / 业务校验）。
 */
public record ReviewReq(

        @NotNull(message = "approved 不能为空")
        Boolean approved,

        @Size(max = 500, message = "审核意见最长 500 字")
        String remark
) {
}
