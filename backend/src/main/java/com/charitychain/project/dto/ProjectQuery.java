package com.charitychain.project.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 项目列表查询参数（API-20/25/31）。
 */
public record ProjectQuery(

        @Min(value = 1, message = "页码从 1 开始")
        Integer page,

        @Min(value = 1, message = "每页至少 1 条")
        @Max(value = 100, message = "每页最多 100 条")
        Integer size,

        /** 标题/简介模糊搜索。 */
        String keyword,

        String categoryCode,

        /** 状态过滤（管理端/组织端用）；公开列表固定 PUBLISHED。 */
        String status
) {

    public int pageOr(int def) {
        return page == null ? def : page;
    }

    public int sizeOr(int def) {
        return size == null ? def : size;
    }
}
