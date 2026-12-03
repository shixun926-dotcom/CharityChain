package com.charitychain.project.dto;

import com.charitychain.project.entity.CharityProject;

/**
 * 项目资金流向聚合（API-22，文档 6.6.1）。
 *
 * <p>金额口径严格按文档：spentAmount 只含 CONFIRMED 的 EXPENSE，
 * 冲销后原记录转 REVERSED 已被排除；在途金额含 PENDING_REVIEW/APPROVED/FAILED。</p>
 */
public record ProjectTraceVO(
        String projectNo,
        String title,
        Long targetAmount,
        Long raisedAmount,
        Long spentAmount,
        Long availableAmount,
        Long inFlightAmount,
        Long donationCount,
        Long expenseCount
) {

    public static ProjectTraceVO of(CharityProject p, long donationCount, long expenseCount,
                                    long inFlightAmount) {
        return new ProjectTraceVO(p.getProjectNo(), p.getTitle(), p.getTargetAmount(),
                p.getRaisedAmount(), p.getSpentAmount(), p.getAvailableAmount(),
                inFlightAmount, donationCount, expenseCount);
    }
}
