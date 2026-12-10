package com.charitychain.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.project.dto.FundFlowVO;
import com.charitychain.project.entity.CharityProject;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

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

    /** BIZ-04：统计组织在指定状态下的项目数（默认过滤逻辑删除）。 */
    @Select("""
            SELECT COUNT(*) FROM charity_project
             WHERE org_user_id = #{orgUserId} AND status = #{status} AND deleted = 0
            """)
    long countByOrgAndStatus(@Param("orgUserId") Long orgUserId, @Param("status") String status);

    /**
     * 到期关闭（F-SY-04 每小时）：只处理仍处于 PUBLISHED 且已过 end_at 的项目。
     *
     * <p>条件里带 {@code status='PUBLISHED'} 是幂等的关键——重复执行不会把
     * CLOSED 的记录再改写一次 closed_at。</p>
     */
    @Update("""
            UPDATE charity_project SET status = 'CLOSED', closed_at = #{now}
             WHERE status = 'PUBLISHED' AND end_at < #{now} AND deleted = 0
            """)
    int closeExpired(@Param("now") LocalDateTime now);

    /**
     * 对账扫描：上链任务已成功、项目却仍停在 PUBLISHING（回写丢失的典型表现）。
     */
    @Select("""
            SELECT p.id AS id, p.project_no AS projectNo, t.record_key AS recordKey,
                   t.last_tx_hash AS txHash
              FROM charity_project p
              JOIN chain_task t ON t.biz_type = 'PROJECT' AND t.biz_no = p.project_no
                            AND t.status = 'SUCCESS'
             WHERE p.status = 'PUBLISHING' AND p.deleted = 0
             GROUP BY p.id, p.project_no, t.record_key, t.last_tx_hash
             ORDER BY p.id ASC
             LIMIT #{limit}
            """)
    List<ReconcileRow> selectNeedReconcile(@Param("limit") int limit);

    /** 汇总校验：raised_amount 与捐赠明细之和不一致的项目（只报告，不自动改）。 */
    @Select("""
            SELECT * FROM (
                SELECT p.project_no AS projectNo, p.raised_amount AS bookAmount,
                       COALESCE(SUM(d.amount), 0) AS actualAmount
                  FROM charity_project p
                  LEFT JOIN donation_record d ON d.project_id = p.id AND d.status = 'CONFIRMED'
                 WHERE p.deleted = 0
                 GROUP BY p.id, p.project_no, p.raised_amount
            ) t WHERE t.bookAmount <> t.actualAmount
            LIMIT #{limit}
            """)
    List<AggregateMismatch> checkRaisedMismatch(@Param("limit") int limit);

    /** 汇总校验：spent_amount 与「已确认支出」之和不一致的项目。 */
    @Select("""
            SELECT * FROM (
                SELECT p.project_no AS projectNo, p.spent_amount AS bookAmount,
                       COALESCE(SUM(e.amount), 0) AS actualAmount
                  FROM charity_project p
                  LEFT JOIN expense_record e ON e.project_id = p.id
                       AND e.record_type = 'EXPENSE' AND e.status = 'CONFIRMED'
                 WHERE p.deleted = 0
                 GROUP BY p.id, p.project_no, p.spent_amount
            ) t WHERE t.bookAmount <> t.actualAmount
            LIMIT #{limit}
            """)
    List<AggregateMismatch> checkSpentMismatch(@Param("limit") int limit);

    /** 对账行（MyBatis 按列别名映射）。 */
    class ReconcileRow {

        private Long id;

        private String projectNo;

        private String recordKey;

        private String txHash;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getProjectNo() {
            return projectNo;
        }

        public void setProjectNo(String projectNo) {
            this.projectNo = projectNo;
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

    /** 汇总偏差行。 */
    class AggregateMismatch {

        private String projectNo;

        private Long bookAmount;

        private Long actualAmount;

        public String getProjectNo() {
            return projectNo;
        }

        public void setProjectNo(String projectNo) {
            this.projectNo = projectNo;
        }

        public Long getBookAmount() {
            return bookAmount;
        }

        public void setBookAmount(Long bookAmount) {
            this.bookAmount = bookAmount;
        }

        public Long getActualAmount() {
            return actualAmount;
        }

        public void setActualAmount(Long actualAmount) {
            this.actualAmount = actualAmount;
        }
    }

    /**
     * 资金流水分页（API-23）：捐赠（收入）与支出/冲销（流出/更正）合并时间线。
     * 冲销记录一并展示——它的价值是回答「这笔支出为什么被撤掉」（文档 4.4）。
     *
     * <p>{@code direction} 支持按流向筛选（文档 9.2「全部/收入/支出」）：
     * {@code IN} = 捐赠 + 冲销回补，{@code OUT} = 支出，其余/null = 全部。
     * 这里把「冲销算收入」固化在 SQL 里，避免前端各自解释流向。</p>
     */
    @Select("""
            <script>
            SELECT * FROM (
                SELECT 'DONATION' AS record_type, d.donation_no AS biz_no, d.amount,
                       d.donated_at AS happened_at,
                       CASE WHEN d.is_anonymous = 1 THEN '匿名用户'
                            ELSE COALESCE(u.nickname, u.username) END AS party,
                       d.chain_tx_hash AS tx_hash, d.donor_ref, d.status AS status
                  FROM donation_record d LEFT JOIN sys_user u ON d.user_id = u.id
                 WHERE d.project_id = #{projectId} AND d.status = 'CONFIRMED'
                UNION ALL
                SELECT 'EXPENSE' AS record_type, e.expense_no AS biz_no, e.amount,
                       e.occurred_at AS happened_at,
                       COALESCE(e.purpose, '') AS party,
                       e.chain_tx_hash AS tx_hash, NULL AS donor_ref, e.status AS status
                  FROM expense_record e
                 WHERE e.project_id = #{projectId} AND e.record_type = 'EXPENSE'
                   AND e.status IN ('CONFIRMED', 'REVERSED')
                UNION ALL
                SELECT 'REVERSAL' AS record_type, r.expense_no AS biz_no, r.amount,
                       r.occurred_at AS happened_at,
                       CONCAT('冲销 ', o.expense_no, ': ', COALESCE(r.purpose, '')) AS party,
                       r.chain_tx_hash AS tx_hash, NULL AS donor_ref, r.status AS status
                  FROM expense_record r JOIN expense_record o ON r.reversal_of_id = o.id
                 WHERE r.project_id = #{projectId} AND r.record_type = 'REVERSAL'
                   AND r.status = 'CONFIRMED'
            ) t
            <where>
                <if test="direction == 'IN'">t.record_type IN ('DONATION', 'REVERSAL')</if>
                <if test="direction == 'OUT'">t.record_type = 'EXPENSE'</if>
            </where>
            ORDER BY t.happened_at DESC, t.biz_no DESC
            </script>
            """)
    Page<FundFlowVO> selectFundFlow(Page<FundFlowVO> page,
                                    @Param("projectId") Long projectId,
                                    @Param("direction") String direction);
}
