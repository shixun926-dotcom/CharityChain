package com.charitychain.project.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

/**
 * API-26 创建项目 / API-27 编辑项目 请求体。
 *
 * <p>目标金额单位是「分」：1 元 = {@code 100}，100 万元 = {@code 100_000_000}（文档 BIZ-02）。
 * 时间用 ISO-8601 带时区（文档 7.1），服务端统一转 UTC 落库。</p>
 */
public record ProjectUpsertReq(

        @NotBlank(message = "项目标题不能为空")
        @Size(max = 100, message = "项目标题最长 100 字")
        String title,

        @NotBlank(message = "项目简介不能为空")
        @Size(max = 300, message = "项目简介最长 300 字")
        String summary,

        @NotBlank(message = "项目详情不能为空")
        @Size(max = 60000, message = "项目详情过长")
        String content,

        @Pattern(regexp = "EDU|MEDICAL|POVERTY|DISASTER|OTHER",
                message = "分类必须是 EDU/MEDICAL/POVERTY/DISASTER/OTHER")
        String categoryCode,

        @NotNull(message = "目标金额不能为空")
        @Min(value = 100, message = "目标金额最低 1 元")
        @Max(value = 100_000_000L, message = "目标金额最高 100 万元")
        Long targetAmount,

        @NotNull(message = "开始时间不能为空")
        OffsetDateTime startAt,

        @NotNull(message = "结束时间不能为空")
        OffsetDateTime endAt,

        @Size(max = 500, message = "封面地址最长 500 字")
        String coverUrl
) {

    /** 默认分类。 */
    public String categoryOrOther() {
        return categoryCode == null || categoryCode.isBlank() ? "OTHER" : categoryCode;
    }
}
