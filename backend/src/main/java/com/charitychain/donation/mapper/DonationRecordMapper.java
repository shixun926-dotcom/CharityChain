package com.charitychain.donation.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.charitychain.donation.entity.DonationRecord;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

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
    java.util.List<DonationRecord> selectByProjectId(@Param("projectId") Long projectId);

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
}
