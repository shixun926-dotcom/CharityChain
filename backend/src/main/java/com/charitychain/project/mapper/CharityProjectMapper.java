package com.charitychain.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.project.dto.FundFlowVO;
import com.charitychain.project.entity.CharityProject;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 项目 Mapper。金额与状态变更全部用<b>条件更新</b>（返回受影响行数），
 * 杜绝「先查后写」的并发窗口（文档 8.5）。
 */
public interface CharityProjectMapper extends BaseMapper<CharityProject> {

    /** 按单号查询（逻辑删除自动过滤）。 */
    @Select("SELECT * FROM charity_project WHERE project_no = #{projectNo} AND deleted = 0")
    CharityProject selectByNo(@Param("projectNo") String projectNo);

    /** 链上 createProject 确认后发布：仅 PUBLISHING 可转 PUBLISHED。 */
    @Update("""
            UPDATE charity_project SET status = 'PUBLISHED', published_at = #{publishedAt},
                   chain_project_key = #{recordKey}, chain_tx_hash = #{txHash}
             WHERE id = #{id} AND status = 'PUBLISHING'
            """)
    int markPublished(@Param("id") Long id, @Param("recordKey") String recordKey,
                      @Param("txHash") String txHash, @Param("publishedAt") LocalDateTime publishedAt);

    /** 捐赠确认后的筹款累加，金额由调用方保证为正。 */
    @Update("UPDATE charity_project SET raised_amount = raised_amount + #{amount} WHERE id = #{id}")
    int incrementRaised(@Param("id") Long id, @Param("amount") long amount);

    /**
     * 支出确认后的支出累加。带余额条件（{@code raised >= spent + amount}）：
     * 避免极端并发下 CHECK 约束报错变成 500。
     */
    @Update("""
            UPDATE charity_project SET spent_amount = spent_amount + #{amount}
             WHERE id = #{id} AND raised_amount >= spent_amount + #{amount}
            """)
    int incrementSpent(@Param("id") Long id, @Param("amount") long amount);

    /** 冲销确认后的支出回补。 */
    @Update("""
            UPDATE charity_project SET spent_amount = spent_amount - #{amount}
             WHERE id = #{id} AND spent_amount >= #{amount}
            """)
    int decrementSpent(@Param("id") Long id, @Param("amount") long amount);

    /** 达到目标金额或到期后关闭（供后续定时任务使用）。 */
    @Update("""
            UPDATE charity_project SET status = 'CLOSED', closed_at = #{closedAt}
             WHERE id = #{id} AND status = 'PUBLISHED'
            """)
    int markClosed(@Param("id") Long id, @Param("closedAt") LocalDateTime closedAt);

    /**
     * 资金流水分页（API-23）：捐赠（收入）与支出/冲销（流出/更正）合并时间线。
     * 冲销记录一并展示——它的价值是回答「这笔支出为什么被撤掉」（文档 4.4）。
     */
    @Select("""
            SELECT * FROM (
                SELECT 'DONATION' AS record_type, d.donation_no AS biz_no, d.amount,
                       d.donated_at AS happened_at,
                       CASE WHEN d.is_anonymous = 1 THEN '匿名用户'
                            ELSE COALESCE(u.nickname, u.username) END AS party,
                       d.chain_tx_hash AS tx_hash, d.donor_ref
                  FROM donation_record d LEFT JOIN sys_user u ON d.user_id = u.id
                 WHERE d.project_id = #{projectId} AND d.status = 'CONFIRMED'
                UNION ALL
                SELECT 'EXPENSE' AS record_type, e.expense_no AS biz_no, e.amount,
                       e.occurred_at AS happened_at,
                       COALESCE(e.purpose, '') AS party,
                       e.chain_tx_hash AS tx_hash, NULL AS donor_ref
                  FROM expense_record e
                 WHERE e.project_id = #{projectId} AND e.record_type = 'EXPENSE'
                   AND e.status IN ('CONFIRMED', 'REVERSED')
                UNION ALL
                SELECT 'REVERSAL' AS record_type, r.expense_no AS biz_no, r.amount,
                       r.occurred_at AS happened_at,
                       CONCAT('冲销 ', o.expense_no, ': ', COALESCE(r.purpose, '')) AS party,
                       r.chain_tx_hash AS tx_hash, NULL AS donor_ref
                  FROM expense_record r JOIN expense_record o ON r.reversal_of_id = o.id
                 WHERE r.project_id = #{projectId} AND r.record_type = 'REVERSAL'
                   AND r.status = 'CONFIRMED'
            ) t ORDER BY t.happened_at DESC, t.biz_no DESC
            """)
    Page<FundFlowVO> selectFundFlow(Page<FundFlowVO> page, @Param("projectId") Long projectId);
}
