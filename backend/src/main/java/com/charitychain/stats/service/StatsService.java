package com.charitychain.stats.service;

import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.common.api.ErrorCode;
import com.charitychain.common.constant.CommonConstants;
import com.charitychain.common.exception.BizException;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.expense.mapper.ExpenseRecordMapper;
import com.charitychain.project.dto.ProjectTraceVO;
import com.charitychain.project.entity.CharityProject;
import com.charitychain.project.mapper.CharityProjectMapper;
import com.charitychain.stats.dto.OrgStatsVO;
import com.charitychain.stats.dto.OverviewVO;
import com.charitychain.stats.dto.ProjectRankVO;
import com.charitychain.stats.dto.TrendPointVO;
import com.charitychain.stats.mapper.StatsMapper;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台 / 组织统计（API-70~73）与项目资金流向（API-22）。
 *
 * <p>趋势按东八区自然日分组（文档 6.6.4）：SQL 只做 UTC 区间过滤，
 * Java 侧把 UTC 时间转成 {@code Asia/Shanghai} 日期后再累加，避免依赖 MySQL 时区表。</p>
 */
@Service
public class StatsService {

    private static final int MAX_TREND_DAYS = 90;
    private static final int MAX_RANK_LIMIT = 50;

    private final StatsMapper statsMapper;
    private final CharityProjectMapper projectMapper;
    private final DonationRecordMapper donationMapper;
    private final ExpenseRecordMapper expenseMapper;
    private final BlockchainTxMapper txMapper;
    private final Clock clock;

    public StatsService(StatsMapper statsMapper, CharityProjectMapper projectMapper,
                        DonationRecordMapper donationMapper, ExpenseRecordMapper expenseMapper,
                        BlockchainTxMapper txMapper, Clock clock) {
        this.statsMapper = statsMapper;
        this.projectMapper = projectMapper;
        this.donationMapper = donationMapper;
        this.expenseMapper = expenseMapper;
        this.txMapper = txMapper;
        this.clock = clock;
    }

    /** API-70 平台概览。 */
    public OverviewVO overview() {
        StatsMapper.Aggregate projects = statsMapper.totals();
        StatsMapper.Aggregate donations = statsMapper.donationTotals();
        return new OverviewVO(
                projects.getRaised(), projects.getSpent(),
                donations.getDonations(), projects.getProjects(), projects.getPublished(),
                txMapper.countSuccess(), donations.getDonors(), statsMapper.orgCount());
    }

    /** API-71 捐赠趋势：近 N 天（含今天），无数据的日期补 0。 */
    public List<TrendPointVO> trend(int days) {
        int n = days <= 0 ? 14 : Math.min(days, MAX_TREND_DAYS);
        LocalDate today = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
                .atZone(CommonConstants.BIZ_ZONE).toLocalDate();
        LocalDate first = today.minusDays(n - 1L);

        // UTC 查询区间：覆盖东八区 first 00:00 至 today 次日 00:00
        LocalDateTime from = first.atStartOfDay(CommonConstants.BIZ_ZONE)
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        LocalDateTime to = today.plusDays(1).atStartOfDay(CommonConstants.BIZ_ZONE)
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();

        Map<LocalDate, long[]> buckets = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            buckets.put(first.plusDays(i), new long[2]);
        }
        for (StatsMapper.DonationPoint point : statsMapper.donationPoints(from, to)) {
            if (point.getDonatedAt() == null) {
                continue;
            }
            LocalDate day = point.getDonatedAt().atZone(ZoneOffset.UTC)
                    .withZoneSameInstant(CommonConstants.BIZ_ZONE).toLocalDate();
            long[] bucket = buckets.get(day);
            if (bucket != null) {
                bucket[0] += point.getAmount();
                bucket[1] += 1;
            }
        }
        List<TrendPointVO> result = new ArrayList<>(n);
        buckets.forEach((day, bucket) ->
                result.add(new TrendPointVO(day.toString(), bucket[0], bucket[1])));
        return result;
    }

    /** API-72 项目排行。 */
    public List<ProjectRankVO> projectRank(int limit) {
        int n = limit <= 0 ? 5 : Math.min(limit, MAX_RANK_LIMIT);
        return statsMapper.projectRank(n).stream()
                .map(row -> new ProjectRankVO(row.getProjectNo(), row.getTitle(),
                        row.getRaisedAmount(), row.getDonorCount()))
                .toList();
    }

    /** API-73 组织维度统计。 */
    public OrgStatsVO orgStats(long orgUserId) {
        StatsMapper.Aggregate a = statsMapper.orgTotals(orgUserId);
        return new OrgStatsVO(a.getProjects(), a.getPublished(), a.getRaised(), a.getSpent(),
                a.getDonations(), a.getExpenses(), a.getPendingReview());
    }

    /** API-22 项目资金流向聚合。 */
    public ProjectTraceVO trace(String projectNo) {
        CharityProject project = projectMapper.selectByNo(projectNo);
        if (project == null) {
            throw new BizException(ErrorCode.PROJECT_NOT_FOUND);
        }
        List<ProjectTraceVO.ExpenseCategoryVO> byCategory = expenseMapper
                .sumConfirmedByCategory(project.getId()).stream()
                .map(row -> new ProjectTraceVO.ExpenseCategoryVO(
                        row.getCategoryCode(),
                        row.getAmount() == null ? 0L : row.getAmount(),
                        row.getCnt() == null ? 0L : row.getCnt()))
                .toList();
        return ProjectTraceVO.of(project,
                donationMapper.countConfirmedByProject(project.getId()),
                expenseMapper.countConfirmedExpense(project.getId()),
                expenseMapper.sumInFlightAll(project.getId()),
                byCategory);
    }
}
