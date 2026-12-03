package com.charitychain.stats.dto;

/** 组织维度统计（API-73）。 */
public record OrgStatsVO(
        Long projectCount,
        Long publishedCount,
        Long totalRaised,
        Long totalSpent,
        Long donationCount,
        Long expenseCount,
        Long pendingReviewCount
) {
}
