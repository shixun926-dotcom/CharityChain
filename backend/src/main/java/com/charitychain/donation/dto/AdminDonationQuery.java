package com.charitychain.donation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.OffsetDateTime;

/**
 * API-42 全量捐赠查询参数（管理端）。
 *
 * <p>支持按项目、状态、关键词（单号/交易哈希/捐赠人/项目名）与时间区间检索（文档 F-DN-07）。
 * 时间按 UTC 传入，服务层直接与库内 UTC 比较。</p>
 */
public record AdminDonationQuery(
        @Min(value = 1, message = "页码从 1 开始")
        Integer page,

        @Min(value = 1, message = "每页至少 1 条")
        @Max(value = 100, message = "每页最多 100 条")
        Integer size,

        String projectNo,

        /** PENDING / CONFIRMED / FAILED；为空表示全部。 */
        String status,

        /** 模糊匹配：捐赠单号、交易哈希、捐赠人昵称、项目标题。 */
        String keyword,

        OffsetDateTime from,

        OffsetDateTime to
) {

    public int pageOr(int def) {
        return page == null ? def : page;
    }

    public int sizeOr(int def) {
        return size == null ? def : size;
    }
}
