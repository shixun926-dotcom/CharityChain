package com.charitychain.expense.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/**
 * API-50 提交支出申请 / 冲销时的再提交共用请求体。
 *
 * <p>{@code proofSha256} 是证明材料内容的 SHA-256；文件上传（API-74）尚未实现前，
 * 允许前端传入材料哈希或留空（留空按 64 个 0 参与摘要），
 * 该限制在文档 14.2「已知缺口」中如实标注。</p>
 */
public record ExpenseCreateReq(

        @NotBlank(message = "项目单号不能为空")
        String projectNo,

        @NotNull(message = "金额不能为空")
        @Min(value = 1, message = "支出金额最低 1 分")
        @Max(value = 100_000_000L, message = "支出金额超出范围")
        Long amount,

        @NotBlank(message = "支出分类不能为空")
        @Pattern(regexp = "SUPPLIES|MEDICAL|TRAVEL|SERVICE|OTHER",
                message = "分类必须是 SUPPLIES/MEDICAL/TRAVEL/SERVICE/OTHER")
        String categoryCode,

        @NotBlank(message = "用途说明不能为空")
        @Size(max = 500, message = "用途说明最长 500 字")
        String purpose,

        @NotNull(message = "发生时间不能为空")
        OffsetDateTime occurredAt,

        @Pattern(regexp = "(?i)^(0x)?[0-9a-f]{64}$", message = "证明材料必须是 64 位十六进制 SHA-256")
        String proofSha256
) {
}
