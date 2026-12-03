package com.charitychain.expense.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.charitychain.expense.entity.ExpenseRecord;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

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
}
