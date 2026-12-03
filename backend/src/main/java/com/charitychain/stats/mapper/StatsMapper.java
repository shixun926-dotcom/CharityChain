package com.charitychain.stats.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 统计聚合查询（API-70~73）。
 *
 * <p>口径全部来自文档 6.6：只统计 CONFIRMED；净支出只累加 {@code EXPENSE AND CONFIRMED}，
 * 冲销后原记录转 REVERSED 已被天然排除，不能重复相减。所有 SQL 用 UTC 时间比较，
 * 东八区日期分组在 Java 侧做（文档 6.6.4 推荐，规避 MySQL 时区表未加载的风险）。</p>
 */
public interface StatsMapper {

    /** 平台筹款总额 / 支出总额 / 项目数 / 已发布数。 */
    @Select("""
            SELECT
              COALESCE(SUM(raised_amount), 0) AS raised,
              COALESCE(SUM(spent_amount), 0)  AS spent,
              COUNT(*) AS projects,
              SUM(CASE WHEN status IN ('PUBLISHED','CLOSED') THEN 1 ELSE 0 END) AS published
             FROM charity_project WHERE deleted = 0
            """)
    Aggregate totals();

    /** 确认捐赠笔数与独立捐赠人数。 */
    @Select("""
            SELECT COUNT(*) AS donations, COUNT(DISTINCT user_id) AS donors
             FROM donation_record WHERE status = 'CONFIRMED'
            """)
    Aggregate donationTotals();

    /** 组织账号数（启用状态）。 */
    @Select("SELECT COUNT(*) FROM sys_user WHERE role_code = 'ORG' AND status = 1")
    long orgCount();

    /** 近 N 天趋势原始数据（UTC 时间，Java 侧按东八区归日）。 */
    @Select("""
            SELECT donated_at AS donatedAt, amount AS amount
             FROM donation_record
             WHERE status = 'CONFIRMED' AND donated_at >= #{from} AND donated_at < #{to}
            """)
    List<DonationPoint> donationPoints(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** 项目排行：按已筹金额倒序，仅公开可见项目。 */
    @Select("""
            SELECT p.project_no AS projectNo, p.title AS title, p.raised_amount AS raisedAmount,
                   (SELECT COUNT(*) FROM donation_record d
                     WHERE d.project_id = p.id AND d.status = 'CONFIRMED') AS donorCount
             FROM charity_project p
             WHERE p.deleted = 0 AND p.status IN ('PUBLISHED','CLOSED')
             ORDER BY p.raised_amount DESC, p.project_no ASC
             LIMIT #{limit}
            """)
    List<RankRow> projectRank(@Param("limit") int limit);

    /** 组织维度汇总：项目数、筹款、支出、捐赠笔数、支出笔数、待审支出。 */
    @Select("""
            SELECT
              (SELECT COUNT(*) FROM charity_project p
                WHERE p.org_user_id = #{orgUserId} AND p.deleted = 0) AS projects,
              (SELECT COUNT(*) FROM charity_project p
                WHERE p.org_user_id = #{orgUserId} AND p.deleted = 0
                  AND p.status IN ('PUBLISHED','CLOSED')) AS published,
              (SELECT COALESCE(SUM(raised_amount),0) FROM charity_project p
                WHERE p.org_user_id = #{orgUserId} AND p.deleted = 0) AS raised,
              (SELECT COALESCE(SUM(spent_amount),0) FROM charity_project p
                WHERE p.org_user_id = #{orgUserId} AND p.deleted = 0) AS spent,
              (SELECT COUNT(*) FROM donation_record d JOIN charity_project p ON d.project_id = p.id
                WHERE p.org_user_id = #{orgUserId} AND d.status = 'CONFIRMED') AS donations,
              (SELECT COUNT(*) FROM expense_record e JOIN charity_project p ON e.project_id = p.id
                WHERE p.org_user_id = #{orgUserId} AND e.record_type = 'EXPENSE') AS expenses,
              (SELECT COUNT(*) FROM expense_record e JOIN charity_project p ON e.project_id = p.id
                WHERE p.org_user_id = #{orgUserId} AND e.status = 'PENDING_REVIEW') AS pendingReview
            """)
    Aggregate orgTotals(@Param("orgUserId") Long orgUserId);

    /** 通用聚合投影，字段名与 SQL 别名一一对应。 */
    class Aggregate {
        private long raised;
        private long spent;
        private long projects;
        private long published;
        private long donations;
        private long donors;
        private long expenses;
        private long pendingReview;

        public long getRaised() { return raised; }
        public void setRaised(long raised) { this.raised = raised; }
        public long getSpent() { return spent; }
        public void setSpent(long spent) { this.spent = spent; }
        public long getProjects() { return projects; }
        public void setProjects(long projects) { this.projects = projects; }
        public long getPublished() { return published; }
        public void setPublished(long published) { this.published = published; }
        public long getDonations() { return donations; }
        public void setDonations(long donations) { this.donations = donations; }
        public long getDonors() { return donors; }
        public void setDonors(long donors) { this.donors = donors; }
        public long getExpenses() { return expenses; }
        public void setExpenses(long expenses) { this.expenses = expenses; }
        public long getPendingReview() { return pendingReview; }
        public void setPendingReview(long pendingReview) { this.pendingReview = pendingReview; }
    }

    /** 趋势原始点。 */
    class DonationPoint {
        private LocalDateTime donatedAt;
        private long amount;

        public LocalDateTime getDonatedAt() { return donatedAt; }
        public void setDonatedAt(LocalDateTime donatedAt) { this.donatedAt = donatedAt; }
        public long getAmount() { return amount; }
        public void setAmount(long amount) { this.amount = amount; }
    }

    /** 排行原始行。 */
    class RankRow {
        private String projectNo;
        private String title;
        private long raisedAmount;
        private long donorCount;

        public String getProjectNo() { return projectNo; }
        public void setProjectNo(String projectNo) { this.projectNo = projectNo; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public long getRaisedAmount() { return raisedAmount; }
        public void setRaisedAmount(long raisedAmount) { this.raisedAmount = raisedAmount; }
        public long getDonorCount() { return donorCount; }
        public void setDonorCount(long donorCount) { this.donorCount = donorCount; }
    }
}
