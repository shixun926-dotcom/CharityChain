package com.charitychain.expense.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.charitychain.expense.entity.ExpenseRecord;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface ExpenseRecordMapper extends BaseMapper<ExpenseRecord> {

    @Select("SELECT * FROM expense_record WHERE expense_no = #{expenseNo}")
    ExpenseRecord selectByNo(@Param("expenseNo") String expenseNo);

    /** 在途支出（APPROVED，已审核未上链）：链下余额校验的「在途」口径（文档 4.3）。 */
    @Select("""
            SELECT COALESCE(SUM(amount), 0) FROM expense_record
             WHERE project_id = #{projectId} AND record_type = 'EXPENSE' AND status = 'APPROVED'
            """)
    long sumInFlight(@Param("projectId") Long projectId);

    /** 项目下全部支出/冲销（API-63 批量验证用，含各种状态）。 */
    @Select("SELECT * FROM expense_record WHERE project_id = #{projectId} ORDER BY id ASC")
    java.util.List<ExpenseRecord> selectByProjectId(@Param("projectId") Long projectId);

    /** API-22 资金流向：已确认支出笔数（冲销记录不算新增支出）。 */
    @Select("""
            SELECT COUNT(*) FROM expense_record
             WHERE project_id = #{projectId} AND record_type = 'EXPENSE' AND status = 'CONFIRMED'
            """)
    long countConfirmedExpense(@Param("projectId") Long projectId);

    /** API-22 资金流向：在途金额（待审核/已通过待上链/上链失败）。 */
    @Select("""
            SELECT COALESCE(SUM(amount), 0) FROM expense_record
             WHERE project_id = #{projectId} AND record_type = 'EXPENSE'
               AND status IN ('PENDING_REVIEW','APPROVED','FAILED')
            """)
    long sumInFlightAll(@Param("projectId") Long projectId);

    /** API-22 资金流向：按分类聚合已确认支出（F-ST-03 支出分类占比，文档 9.2 环形图）。 */
    @Select("""
            SELECT COALESCE(category_code, 'OTHER') AS categoryCode,
                   COALESCE(SUM(amount), 0)          AS amount,
                   COUNT(*)                          AS cnt
             FROM expense_record
             WHERE project_id = #{projectId} AND record_type = 'EXPENSE' AND status = 'CONFIRMED'
             GROUP BY COALESCE(category_code, 'OTHER')
             ORDER BY amount DESC
            """)
    List<CategoryAmount> sumConfirmedByCategory(@Param("projectId") Long projectId);

    /** 链上确认：仅 APPROVED 可转 CONFIRMED。 */
    @Update("""
            UPDATE expense_record SET status = 'CONFIRMED', chain_record_key = #{recordKey},
                   chain_tx_hash = #{txHash}, chain_block_number = #{blockNumber},
                   chain_confirmed_at = #{confirmedAt}
             WHERE id = #{id} AND status = 'APPROVED'
            """)
    int markConfirmed(@Param("id") Long id, @Param("recordKey") String recordKey,
                      @Param("txHash") String txHash, @Param("blockNumber") long blockNumber,
                      @Param("confirmedAt") LocalDateTime confirmedAt);

    /** 上链失败（如合约 InsufficientBalance，不自动重试）：仅 APPROVED 可转 FAILED。 */
    @Update("UPDATE expense_record SET status = 'FAILED' WHERE id = #{id} AND status = 'APPROVED'")
    int markFailed(@Param("id") Long id);

    /** 冲销确认时回改原支出：仅 CONFIRMED 的 EXPENSE 可置 REVERSED（BIZ-21/22）。 */
    @Update("""
            UPDATE expense_record SET status = 'REVERSED'
             WHERE id = #{id} AND record_type = 'EXPENSE' AND status = 'CONFIRMED'
            """)
    int markReversed(@Param("id") Long id);

    /**
     * 对账回填：任务已成功但支出仍停在 APPROVED/FAILED 时补写为 CONFIRMED。
     * 与 {@link #markConfirmed} 的区别是允许从 FAILED 回填（链上已有成功存证）。
     */
    @Update("""
            UPDATE expense_record SET status = 'CONFIRMED', chain_record_key = #{recordKey},
                   chain_tx_hash = #{txHash}, chain_block_number = #{blockNumber},
                   chain_confirmed_at = #{confirmedAt}
             WHERE id = #{id} AND status IN ('APPROVED', 'FAILED')
            """)
    int markConfirmedOnReconcile(@Param("id") Long id, @Param("recordKey") String recordKey,
                                 @Param("txHash") String txHash,
                                 @Param("blockNumber") long blockNumber,
                                 @Param("confirmedAt") LocalDateTime confirmedAt);

    /** 对账扫描：链上任务成功、支出却未确认的记录（含冲销）。 */
    @Select("""
            SELECT e.id AS id, e.project_id AS projectId, e.amount AS amount,
                   e.expense_no AS expenseNo, e.record_type AS recordType,
                   e.reversal_of_id AS reversalOfId,
                   t.record_key AS recordKey, t.last_tx_hash AS txHash
              FROM expense_record e
              JOIN chain_task t ON t.biz_no = e.expense_no
                            AND t.biz_type IN ('EXPENSE', 'REVERSAL') AND t.status = 'SUCCESS'
             WHERE e.status IN ('APPROVED', 'FAILED')
             GROUP BY e.id, e.project_id, e.amount, e.expense_no, e.record_type,
                      e.reversal_of_id, t.record_key, t.last_tx_hash
             ORDER BY e.id ASC
             LIMIT #{limit}
            """)
    List<ReconcileRow> selectNeedReconcile(@Param("limit") int limit);

    /** 摘要巡检抽样：最近 N 条已确认支出单号。 */
    @Select("""
            SELECT expense_no FROM expense_record
             WHERE record_type = 'EXPENSE' AND status = 'CONFIRMED'
             ORDER BY id DESC LIMIT #{limit}
            """)
    List<String> selectRecentConfirmedNos(@Param("limit") int limit);

    /** 支出对账行。 */
    class ReconcileRow {

        private Long id;

        private Long projectId;

        private Long amount;

        private String expenseNo;

        private String recordType;

        private Long reversalOfId;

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

        public String getExpenseNo() {
            return expenseNo;
        }

        public void setExpenseNo(String expenseNo) {
            this.expenseNo = expenseNo;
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

    /**
     * 分类聚合行。
     *
     * <p>MyBatis 按列别名反射赋值，因此必须是可变 POJO（record 需要额外配置才能映射）。</p>
     */
    class CategoryAmount {

        private String categoryCode;

        private Long amount;

        private Long cnt;

        public String getCategoryCode() {
            return categoryCode;
        }

        public void setCategoryCode(String categoryCode) {
            this.categoryCode = categoryCode;
        }

        public Long getAmount() {
            return amount;
        }

        public void setAmount(Long amount) {
            this.amount = amount;
        }

        public Long getCnt() {
            return cnt;
        }

        public void setCnt(Long cnt) {
            this.cnt = cnt;
        }
    }
}
