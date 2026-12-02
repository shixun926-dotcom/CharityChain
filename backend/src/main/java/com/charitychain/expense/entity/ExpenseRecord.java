package com.charitychain.expense.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 支出 / 冲销记录，对应 {@code expense_record} 表。
 *
 * <p>两条数据库约束必须清楚（6.4）：{@code EXPENSE} 的 {@code reversalOfId} 必须为空，
 * {@code REVERSAL} 必须非空（CHECK）；{@code reversalOfId} 唯一索引保证一笔支出只被冲销一次。</p>
 */
@TableName("expense_record")
public class ExpenseRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String expenseNo;

    private Long projectId;

    /** 冗余项目单号，供摘要重算。 */
    private String projectNo;

    private Long orgUserId;

    /** EXPENSE 支出 / REVERSAL 冲销（RecordType 名称）。 */
    private String recordType;

    /** 冲销指向的原支出 id；EXPENSE 类型必须为 null。 */
    private Long reversalOfId;

    /** 金额（分）。 */
    private Long amount;

    /** SUPPLIES/MEDICAL/TRAVEL/SERVICE/OTHER，REVERSAL 沿用原支出分类。 */
    private String categoryCode;

    private String purpose;

    /** 发生时间（UTC，秒精度，参与摘要）。 */
    private LocalDateTime occurredAt;

    private Long proofFileId;

    /** 证明材料 SHA-256（无文件时为 64 个 0），参与摘要。 */
    private String proofSha256;

    private String digest;

    /** PENDING_REVIEW/APPROVED/REJECTED/CONFIRMED/FAILED/REVERSED（附录 A）。 */
    private String status;

    private String reviewRemark;

    private Long reviewedBy;

    private LocalDateTime reviewedAt;

    private String chainRecordKey;

    private String chainTxHash;

    private Long chainBlockNumber;

    private LocalDateTime chainConfirmedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getExpenseNo() {
        return expenseNo;
    }

    public void setExpenseNo(String expenseNo) {
        this.expenseNo = expenseNo;
    }

    public Long getProjectId() {
        return projectId;
    }

    public void setProjectId(Long projectId) {
        this.projectId = projectId;
    }

    public String getProjectNo() {
        return projectNo;
    }

    public void setProjectNo(String projectNo) {
        this.projectNo = projectNo;
    }

    public Long getOrgUserId() {
        return orgUserId;
    }

    public void setOrgUserId(Long orgUserId) {
        this.orgUserId = orgUserId;
    }

    public String getRecordType() {
        return recordType;
    }

    public void setRecordType(String recordType) {
        this.recordType = recordType;
    }

    public Long getReversalOfId() {
        return reversalOfId;
    }

    public void setReversalOfId(Long reversalOfId) {
        this.reversalOfId = reversalOfId;
    }

    public Long getAmount() {
        return amount;
    }

    public void setAmount(Long amount) {
        this.amount = amount;
    }

    public String getCategoryCode() {
        return categoryCode;
    }

    public void setCategoryCode(String categoryCode) {
        this.categoryCode = categoryCode;
    }

    public String getPurpose() {
        return purpose;
    }

    public void setPurpose(String purpose) {
        this.purpose = purpose;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(LocalDateTime occurredAt) {
        this.occurredAt = occurredAt;
    }

    public Long getProofFileId() {
        return proofFileId;
    }

    public void setProofFileId(Long proofFileId) {
        this.proofFileId = proofFileId;
    }

    public String getProofSha256() {
        return proofSha256;
    }

    public void setProofSha256(String proofSha256) {
        this.proofSha256 = proofSha256;
    }

    public String getDigest() {
        return digest;
    }

    public void setDigest(String digest) {
        this.digest = digest;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getReviewRemark() {
        return reviewRemark;
    }

    public void setReviewRemark(String reviewRemark) {
        this.reviewRemark = reviewRemark;
    }

    public Long getReviewedBy() {
        return reviewedBy;
    }

    public void setReviewedBy(Long reviewedBy) {
        this.reviewedBy = reviewedBy;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(LocalDateTime reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public String getChainRecordKey() {
        return chainRecordKey;
    }

    public void setChainRecordKey(String chainRecordKey) {
        this.chainRecordKey = chainRecordKey;
    }

    public String getChainTxHash() {
        return chainTxHash;
    }

    public void setChainTxHash(String chainTxHash) {
        this.chainTxHash = chainTxHash;
    }

    public Long getChainBlockNumber() {
        return chainBlockNumber;
    }

    public void setChainBlockNumber(Long chainBlockNumber) {
        this.chainBlockNumber = chainBlockNumber;
    }

    public LocalDateTime getChainConfirmedAt() {
        return chainConfirmedAt;
    }

    public void setChainConfirmedAt(LocalDateTime chainConfirmedAt) {
        this.chainConfirmedAt = chainConfirmedAt;
    }
}
