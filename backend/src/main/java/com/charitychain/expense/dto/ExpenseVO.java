package com.charitychain.expense.dto;

import com.charitychain.expense.entity.ExpenseRecord;
import com.charitychain.project.entity.CharityProject;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 支出视图（API-51/52/53）。
 */
public record ExpenseVO(
        String expenseNo,
        String projectNo,
        String recordType,
        Long reversalOfId,
        Long amount,
        String categoryCode,
        String purpose,
        String occurredAt,
        String status,
        String reviewRemark,
        String reviewedAt,
        ChainVO chain
) {

    public record ChainVO(String recordKey, String txHash, Long blockNumber, String confirmedAt) {
    }

    public static ExpenseVO of(ExpenseRecord e, CharityProject project) {
        ChainVO chain = e.getChainRecordKey() == null ? null
                : new ChainVO(e.getChainRecordKey(), e.getChainTxHash(),
                e.getChainBlockNumber(),
                e.getChainConfirmedAt() == null ? null
                        : e.getChainConfirmedAt().atOffset(ZoneOffset.UTC).toString());
        return new ExpenseVO(e.getExpenseNo(),
                project == null ? e.getProjectNo() : project.getProjectNo(),
                e.getRecordType(), e.getReversalOfId(), e.getAmount(), e.getCategoryCode(),
                e.getPurpose(), iso(e.getOccurredAt()), e.getStatus(),
                e.getReviewRemark(), iso(e.getReviewedAt()), chain);
    }

    private static String iso(LocalDateTime time) {
        return time == null ? null : time.atOffset(ZoneOffset.UTC).toString();
    }
}
