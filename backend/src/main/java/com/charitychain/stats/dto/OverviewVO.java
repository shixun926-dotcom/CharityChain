package com.charitychain.stats.dto;

/**
 * 平台概览（API-70）。字段与前端 mock 数据保持一致，切换真后端页面零改动。
 */
public record OverviewVO(
        Long totalRaised,
        Long totalSpent,
        Long donationCount,
        Long projectCount,
        Long publishedCount,
        Long chainRecordCount,
        Long donorCount,
        Long orgCount
) {
}
