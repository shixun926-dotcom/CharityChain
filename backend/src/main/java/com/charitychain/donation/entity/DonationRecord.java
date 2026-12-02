package com.charitychain.donation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 捐赠记录，对应 {@code donation_record} 表。
 *
 * <p>{@code digest} 是链下摘要（64 hex 无 0x），与 {@code donorRef}、{@code donatedAt}
 * （UTC 秒）一起构成验证接口的重算输入（文档 5.5）。摘要字段一经写入不可修改。</p>
 */
@TableName("donation_record")
public class DonationRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String donationNo;

    private Long projectId;

    /** 冗余项目单号，供摘要重算，勿删（文档 6.1）。 */
    private String projectNo;

    private Long userId;

    /** 金额（分）。 */
    private Long amount;

    /** 捐赠时间（UTC，秒精度，参与摘要）。 */
    private LocalDateTime donatedAt;

    /** PENDING/CONFIRMED/FAILED（附录 A）。 */
    private String status;

    private String digest;

    /** 派生地址（小写 0x + 40 hex），参与摘要。 */
    private String donorRef;

    private String chainRecordKey;

    private String chainTxHash;

    private Long chainBlockNumber;

    private LocalDateTime chainConfirmedAt;

    /** 幂等键，前端 UUID（BIZ-10，数据库唯一索引兜底）。 */
    private String clientRequestId;

    private Integer isAnonymous;

    private String remark;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getDonationNo() {
        return donationNo;
    }

    public void setDonationNo(String donationNo) {
        this.donationNo = donationNo;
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

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getAmount() {
        return amount;
    }

    public void setAmount(Long amount) {
        this.amount = amount;
    }

    public LocalDateTime getDonatedAt() {
        return donatedAt;
    }

    public void setDonatedAt(LocalDateTime donatedAt) {
        this.donatedAt = donatedAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getDigest() {
        return digest;
    }

    public void setDigest(String digest) {
        this.digest = digest;
    }

    public String getDonorRef() {
        return donorRef;
    }

    public void setDonorRef(String donorRef) {
        this.donorRef = donorRef;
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

    public String getClientRequestId() {
        return clientRequestId;
    }

    public void setClientRequestId(String clientRequestId) {
        this.clientRequestId = clientRequestId;
    }

    public Integer getIsAnonymous() {
        return isAnonymous;
    }

    public void setIsAnonymous(Integer isAnonymous) {
        this.isAnonymous = isAnonymous;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
