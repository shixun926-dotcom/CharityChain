package com.charitychain.donation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * API-40 创建捐赠请求。金额单位「分」，单笔上限 1,000,000 分 = ¥10,000（BIZ-07）。
 * 幂等键不放在 body，统一走 {@code Idempotency-Key} 请求头（文档 7.5）。
 */
public record DonationCreateReq(

        @NotNull(message = "项目单号不能为空")
        String projectNo,

        @NotNull(message = "金额不能为空")
        @Min(value = 1, message = "单笔捐赠最低 1 分")
        @Max(value = 1_000_000L, message = "单笔捐赠最高 1,000,000 分（¥10,000）")
        Long amount,

        Boolean isAnonymous,

        @Size(max = 200, message = "留言最长 200 字")
        String remark
) {
}
