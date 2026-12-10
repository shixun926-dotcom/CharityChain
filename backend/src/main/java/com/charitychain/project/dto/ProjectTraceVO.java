package com.charitychain.project.dto;

import com.charitychain.project.entity.CharityProject;

import java.util.List;

/**
 * 项目资金流向聚合（API-22，文档 6.6.1）。
 *
 * <p>金额口径严格按文档：spentAmount 只含 CONFIRMED 的 EXPENSE，
 * 冲销后原记录转 REVERSED 已被排除；在途金额含 PENDING_REVIEW/APPROVED/FAILED。</p>
 *
 * <p>{@code expenseByCategory} 供资金流向页的「支出分类占比」环形图使用（文档 9.2），
 * 口径与 spentAmount 完全一致：各分类金额之和必然等于 spentAmount。
 * 若两者不等，说明聚合口径写错了，应先修 SQL 再谈展示。</p>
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
        Long expenseCount,
        List<ExpenseCategoryVO> expenseByCategory
) {

    /** 单个支出分类的汇总（金额单位：分）。 */
    public record ExpenseCategoryVO(String categoryCode, Long amount, Long count) {
    }

    public static ProjectTraceVO of(CharityProject p, long donationCount, long expenseCount,
                                    long inFlightAmount) {
        return of(p, donationCount, expenseCount, inFlightAmount, List.of());
    }

    public static ProjectTraceVO of(CharityProject p, long donationCount, long expenseCount,
                                    long inFlightAmount, List<ExpenseCategoryVO> expenseByCategory) {
        return new ProjectTraceVO(p.getProjectNo(), p.getTitle(), p.getTargetAmount(),
                p.getRaisedAmount(), p.getSpentAmount(), p.getAvailableAmount(),
                inFlightAmount, donationCount, expenseCount,
                expenseByCategory == null ? List.of() : List.copyOf(expenseByCategory));
    }
}
