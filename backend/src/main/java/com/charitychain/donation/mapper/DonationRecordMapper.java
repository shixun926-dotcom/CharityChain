package com.charitychain.donation.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.donation.entity.DonationRecord;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface DonationRecordMapper extends BaseMapper<DonationRecord> {

    @Select("SELECT * FROM donation_record WHERE donation_no = #{donationNo}")
    DonationRecord selectByNo(@Param("donationNo") String donationNo);

    /** 幂等查询：同一用户同一 Key 的已有记录（BIZ-10）。 */
    @Select("""
            SELECT * FROM donation_record
             WHERE user_id = #{userId} AND client_request_id = #{clientRequestId}
            """)
    DonationRecord selectByIdempotencyKey(@Param("userId") Long userId,
                                          @Param("clientRequestId") String clientRequestId);

    /** BIZ-08：单用户单项目累计捐赠（仅 CONFIRMED 计入）。 */
    @Select("""
            SELECT COALESCE(SUM(amount), 0) FROM donation_record
             WHERE user_id = #{userId} AND project_id = #{projectId} AND status = 'CONFIRMED'
            """)
    long sumConfirmedByUserAndProject(@Param("userId") Long userId, @Param("projectId") Long projectId);

    /** 项目累计捐赠笔数（CONFIRMED），用于统计口径。 */
    @Select("""
            SELECT COUNT(*) FROM donation_record
             WHERE project_id = #{projectId} AND status = 'CONFIRMED'
            """)
    long countConfirmedByProject(@Param("projectId") Long projectId);

    /** 项目下全部捐赠（API-63 批量验证用，含各种状态）。 */
    @Select("SELECT * FROM donation_record WHERE project_id = #{projectId} ORDER BY id ASC")
    List<DonationRecord> selectByProjectId(@Param("projectId") Long projectId);

    /** 链上确认：仅 PENDING 可转 CONFIRMED（防重复回写）。 */
    @Update("""
            UPDATE donation_record SET status = 'CONFIRMED', chain_record_key = #{recordKey},
                   chain_tx_hash = #{txHash}, chain_block_number = #{blockNumber},
                   chain_confirmed_at = #{confirmedAt}
             WHERE id = #{id} AND status = 'PENDING'
            """)
    int markConfirmed(@Param("id") Long id, @Param("recordKey") String recordKey,
                      @Param("txHash") String txHash, @Param("blockNumber") long blockNumber,
                      @Param("confirmedAt") LocalDateTime confirmedAt);

    /** 重试耗尽：仅 PENDING 可转 FAILED。 */
    @Update("UPDATE donation_record SET status = 'FAILED' WHERE id = #{id} AND status = 'PENDING'")
    int markFailed(@Param("id") Long id);

    /**
     * API-42 管理端全量查询，可按项目/状态/关键词/时间筛选。
     *
     * <p>关键词一次匹配四列（单号、交易哈希、捐赠人昵称、项目标题），
     * 运营排查时通常只记得其中一个；全部走参数绑定，不拼字符串。</p>
     */
    @Select("""
            <script>
            SELECT d.donation_no AS donationNo, d.project_no AS projectNo, p.title AS projectTitle,
                   d.user_id AS userId, d.amount AS amount, d.status AS status,
                   d.donated_at AS donatedAt, d.chain_tx_hash AS txHash,
                   d.is_anonymous AS isAnonymous, d.digest AS digest,
                   CASE WHEN d.is_anonymous = 1 THEN '匿名用户'
                        ELSE COALESCE(u.nickname, u.username) END AS donorName
              FROM donation_record d
              LEFT JOIN charity_project p ON d.project_id = p.id
              LEFT JOIN sys_user u ON d.user_id = u.id
            <where>
                <if test="projectNo != null and projectNo != ''">AND d.project_no = #{projectNo}</if>
                <if test="status != null and status != ''">AND d.status = #{status}</if>
                <if test="from != null">AND d.donated_at &gt;= #{from}</if>
                <if test="to != null">AND d.donated_at &lt; #{to}</if>
                <if test="keyword != null and keyword != ''">
                    AND (d.donation_no LIKE CONCAT('%', #{keyword}, '%')
                      OR d.chain_tx_hash LIKE CONCAT('%', #{keyword}, '%')
                      OR u.nickname LIKE CONCAT('%', #{keyword}, '%')
                      OR p.title LIKE CONCAT('%', #{keyword}, '%'))
                </if>
            </where>
            ORDER BY d.id DESC
            </script>
            """)
    Page<AdminDonationRow> selectAdminPage(Page<AdminDonationRow> page,
                                           @Param("projectNo") String projectNo,
                                           @Param("status") String status,
                                           @Param("keyword") String keyword,
                                           @Param("from") LocalDateTime from,
                                           @Param("to") LocalDateTime to);

    /**
     * 对账回填：任务已成功但业务仍停在 PENDING/FAILED 时，补写为 CONFIRMED。
     *
     * <p>与 {@link #markConfirmed} 的区别是允许从 FAILED 回填——链上已有成功存证，
     * 说明当初是「回写失败」而不是「链上失败」，以链为准。</p>
     */
    @Update("""
            UPDATE donation_record SET status = 'CONFIRMED', chain_record_key = #{recordKey},
                   chain_tx_hash = #{txHash}, chain_block_number = #{blockNumber},
                   chain_confirmed_at = #{confirmedAt}
             WHERE id = #{id} AND status IN ('PENDING', 'FAILED')
            """)
    int markConfirmedOnReconcile(@Param("id") Long id, @Param("recordKey") String recordKey,
                                 @Param("txHash") String txHash, @Param("blockNumber") long blockNumber,
                                 @Param("confirmedAt") LocalDateTime confirmedAt);

    /** 摘要巡检抽样：最近 N 条已确认捐赠单号。 */
    @Select("""
            SELECT donation_no FROM donation_record
             WHERE status = 'CONFIRMED'
             ORDER BY id DESC LIMIT #{limit}
            """)
    List<String> selectRecentConfirmedNos(@Param("limit") int limit);

    /**
     * 对账扫描：链上任务已成功、业务却未确认的捐赠（每小时一次，限制批量）。
     */
    @Select("""
            SELECT d.id AS id, d.project_id AS projectId, d.amount AS amount,
                   d.donation_no AS donationNo, t.record_key AS recordKey,
                   t.last_tx_hash AS txHash
              FROM donation_record d
              JOIN chain_task t ON t.biz_type = 'DONATION' AND t.biz_no = d.donation_no
                            AND t.status = 'SUCCESS'
             WHERE d.status IN ('PENDING', 'FAILED')
             GROUP BY d.id, d.project_id, d.amount, d.donation_no, t.record_key, t.last_tx_hash
             ORDER BY d.id ASC
             LIMIT #{limit}
            """)
    List<ReconcileRow> selectNeedReconcile(@Param("limit") int limit);

    /**
     * 管理端捐赠明细行（MyBatis 按列别名赋值，必须是可变 POJO）。
     */
    class AdminDonationRow {

        private String donationNo;

        private String projectNo;

        private String projectTitle;

        private Long userId;

        private String donorName;

        private Long amount;

        private String status;

        private LocalDateTime donatedAt;

        private String txHash;

        private Integer isAnonymous;

        private String digest;

        public String getDonationNo() {
            return donationNo;
        }

        public void setDonationNo(String donationNo) {
            this.donationNo = donationNo;
        }

        public String getProjectNo() {
            return projectNo;
        }

        public void setProjectNo(String projectNo) {
            this.projectNo = projectNo;
        }

        public String getProjectTitle() {
            return projectTitle;
        }

        public void setProjectTitle(String projectTitle) {
            this.projectTitle = projectTitle;
        }

        public Long getUserId() {
            return userId;
        }

        public void setUserId(Long userId) {
            this.userId = userId;
        }

        public String getDonorName() {
            return donorName;
        }

        public void setDonorName(String donorName) {
            this.donorName = donorName;
        }

        public Long getAmount() {
            return amount;
        }

        public void setAmount(Long amount) {
            this.amount = amount;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public LocalDateTime getDonatedAt() {
            return donatedAt;
        }

        public void setDonatedAt(LocalDateTime donatedAt) {
            this.donatedAt = donatedAt;
        }

        public String getTxHash() {
            return txHash;
        }

        public void setTxHash(String txHash) {
            this.txHash = txHash;
        }

        public Integer getIsAnonymous() {
            return isAnonymous;
        }

        public void setIsAnonymous(Integer isAnonymous) {
            this.isAnonymous = isAnonymous;
        }

        public String getDigest() {
            return digest;
        }

        public void setDigest(String digest) {
            this.digest = digest;
        }
    }

    /** 对账扫描行。 */
    class ReconcileRow {

        private Long id;

        private Long projectId;

        private Long amount;

        private String donationNo;

        private String recordKey;

        private String txHash;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Long getProjectId() {
            return projectId;
        }

        public void setProjectId(Long projectId) {
            this.projectId = projectId;
        }

        public Long getAmount() {
            return amount;
        }

        public void setAmount(Long amount) {
            this.amount = amount;
        }

        public String getDonationNo() {
            return donationNo;
        }

        public void setDonationNo(String donationNo) {
            this.donationNo = donationNo;
        }

        public String getRecordKey() {
            return recordKey;
        }

        public void setRecordKey(String recordKey) {
            this.recordKey = recordKey;
        }

        public String getTxHash() {
            return txHash;
        }

        public void setTxHash(String txHash) {
            this.txHash = txHash;
        }
    }
}
