package com.charitychain.expense.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/**
 * API-50 提交支出申请请求体。
 *
 * <p><b>凭证摘要以服务端为准</b>：{@code proofFileId} 是先用 API-74 上传的附件主键
 * （bizType=EXPENSE_PROOF）。传了它就忽略客户端给的 {@code proofSha256}，
 * 改用服务端读取文件时算出的 SHA-256 参与摘要——否则客户端可以挑一个「好看的」
 * 摘要参与签名，链上存证与实际凭证对不上。</p>
 *
 * <p>{@code proofSha256} 仅为尚未接上传的旧调用方保留兼容，两者都空时按全零占位
 * （列 NOT NULL），此时摘要里没有凭证信息，审计时能一眼看出。</p>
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

        /** API-74 上传后的文件主键；提供时以其 SHA-256 为准。 */
        Long proofFileId,

        @Pattern(regexp = "(?i)^(0x)?[0-9a-f]{64}$", message = "证明材料必须是 64 位十六进制 SHA-256")
        String proofSha256
) {
}
