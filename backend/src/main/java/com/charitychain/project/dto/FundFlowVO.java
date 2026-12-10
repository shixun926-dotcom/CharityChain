package com.charitychain.project.dto;

/**
 * 资金流水分页项（API-23）。
 *
 * <p>MyBatis-Plus 按列别名映射字段，因此保持可变 POJO 而非 record。</p>
 */
public class FundFlowVO {

    /** DONATION / EXPENSE / REVERSAL。 */
    private String recordType;

    /** 业务单号（捐赠或支出）。 */
    private String bizNo;

    private Long amount;

    /** 发生时间（UTC）。 */
    private java.time.LocalDateTime happenedAt;

    /** 捐赠人昵称/匿名，或支出用途说明。 */
    private String party;

    private String txHash;

    /** 捐赠人派生地址（支出/冲销为空）。 */
    private String donorRef;

    /**
     * 记录状态：捐赠为 CONFIRMED；支出为 CONFIRMED 或 REVERSED（被冲销）。
     *
     * <p>必须透出，否则前端无法区分「这笔支出还算在净支出里」还是「已被冲销回补」，
     * 页面上总支出与流水明细会对不上。</p>
     */
    private String status;

    public String getRecordType() {
        return recordType;
    }

    public void setRecordType(String recordType) {
        this.recordType = recordType;
    }

    public String getBizNo() {
        return bizNo;
    }

    public void setBizNo(String bizNo) {
        this.bizNo = bizNo;
    }

    public Long getAmount() {
        return amount;
    }

    public void setAmount(Long amount) {
        this.amount = amount;
    }

    public java.time.LocalDateTime getHappenedAt() {
        return happenedAt;
    }

    public void setHappenedAt(java.time.LocalDateTime happenedAt) {
        this.happenedAt = happenedAt;
    }

    public String getParty() {
        return party;
    }

    public void setParty(String party) {
        this.party = party;
    }

    public String getTxHash() {
        return txHash;
    }

    public void setTxHash(String txHash) {
        this.txHash = txHash;
    }

    public String getDonorRef() {
        return donorRef;
    }

    public void setDonorRef(String donorRef) {
        this.donorRef = donorRef;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
