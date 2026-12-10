package com.charitychain.expense.dto;

import com.charitychain.expense.entity.ExpenseRecord;
import com.charitychain.file.entity.FileAttachment;
import com.charitychain.project.entity.CharityProject;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 支出视图（API-51/52/53）。
 *
 * <p>除支出本身外，额外带三项「审核时必须有，否则看不清」的信息：</p>
 * <ul>
 *   <li>{@code projectTitle} / {@code orgName}——管理员只看支出单号无法判断合不合理；</li>
 *   <li>{@code proof}——凭证文件（名称、大小、摘要），审核人可直接下载核对，
 *       而摘要正是链上存证里用的那一个（{@code proofSha256} 由服务端计算）。</li>
 * </ul>
 */
public record ExpenseVO(
        String expenseNo,
        String projectNo,
        String projectTitle,
        String orgName,
        String recordType,
        Long reversalOfId,
        Long amount,
        String categoryCode,
        String purpose,
        String occurredAt,
        String status,
        String reviewRemark,
        String reviewedAt,
        String proofSha256,
        ProofVO proof,
        ChainVO chain
) {

    /** 凭证附件（不含存储路径，避免暴露服务器目录结构）。 */
    public record ProofVO(Long fileId, String originalName, String mimeType,
                          Long sizeBytes, String sha256) {
    }

    public record ChainVO(String recordKey, String txHash, Long blockNumber, String confirmedAt) {
    }

    /** 兼容旧调用：无组织名与凭证。 */
    public static ExpenseVO of(ExpenseRecord e, CharityProject project) {
        return of(e, project, null, null);
    }

    public static ExpenseVO of(ExpenseRecord e, CharityProject project,
                               String orgName, FileAttachment proofFile) {
        ChainVO chain = e.getChainRecordKey() == null ? null
                : new ChainVO(e.getChainRecordKey(), e.getChainTxHash(),
                e.getChainBlockNumber(),
                e.getChainConfirmedAt() == null ? null
                        : e.getChainConfirmedAt().atOffset(ZoneOffset.UTC).toString());
        ProofVO proof = proofFile == null ? null
                : new ProofVO(proofFile.getId(), proofFile.getOriginalName(),
                proofFile.getMimeType(), proofFile.getSizeBytes(), proofFile.getSha256());
        return new ExpenseVO(e.getExpenseNo(),
                project == null ? e.getProjectNo() : project.getProjectNo(),
                project == null ? null : project.getTitle(),
                orgName,
                e.getRecordType(), e.getReversalOfId(), e.getAmount(), e.getCategoryCode(),
                e.getPurpose(), iso(e.getOccurredAt()), e.getStatus(),
                e.getReviewRemark(), iso(e.getReviewedAt()), e.getProofSha256(),
                proof, chain);
    }

    private static String iso(LocalDateTime time) {
        return time == null ? null : time.atOffset(ZoneOffset.UTC).toString();
    }
}
