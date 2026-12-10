package com.charitychain.stats.service;

import com.charitychain.chain.mapper.BlockchainTxMapper;
import com.charitychain.common.exception.BizException;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.expense.mapper.ExpenseRecordMapper;
import com.charitychain.project.dto.ProjectTraceVO;
import com.charitychain.project.entity.CharityProject;
import com.charitychain.project.mapper.CharityProjectMapper;
import com.charitychain.stats.dto.OverviewVO;
import com.charitychain.stats.dto.TrendPointVO;
import com.charitychain.stats.mapper.StatsMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 统计服务测试：口径与东八区分组。 */
class StatsServiceTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-03T01:00:00Z"), ZoneId.of("UTC"));

    private StatsMapper statsMapper;
    private CharityProjectMapper projectMapper;
    private DonationRecordMapper donationMapper;
    private ExpenseRecordMapper expenseMapper;
    private BlockchainTxMapper txMapper;
    private StatsService service;

    @BeforeEach
    void setUp() {
        statsMapper = mock(StatsMapper.class);
        projectMapper = mock(CharityProjectMapper.class);
        donationMapper = mock(DonationRecordMapper.class);
        expenseMapper = mock(ExpenseRecordMapper.class);
        txMapper = mock(BlockchainTxMapper.class);
        service = new StatsService(statsMapper, projectMapper, donationMapper,
                expenseMapper, txMapper, CLOCK);
    }

    private static StatsMapper.Aggregate aggregate(long raised, long spent, long projects,
                                                   long published, long donations, long donors) {
        StatsMapper.Aggregate a = new StatsMapper.Aggregate();
        a.setRaised(raised);
        a.setSpent(spent);
        a.setProjects(projects);
        a.setPublished(published);
        a.setDonations(donations);
        a.setDonors(donors);
        return a;
    }

    @Test
    @DisplayName("API-70 平台概览：字段来自各聚合查询，金额单位为分")
    void overview() {
        when(statsMapper.totals()).thenReturn(aggregate(100000L, 20000L, 5L, 3L, 0, 0));
        when(statsMapper.donationTotals()).thenReturn(aggregate(0, 0, 0, 0, 42L, 9L));
        when(statsMapper.orgCount()).thenReturn(2L);
        when(txMapper.countSuccess()).thenReturn(50L);

        OverviewVO vo = service.overview();

        assertThat(vo.totalRaised()).isEqualTo(100000L);
        assertThat(vo.totalSpent()).isEqualTo(20000L);
        assertThat(vo.donationCount()).isEqualTo(42L);
        assertThat(vo.publishedCount()).isEqualTo(3L);
        assertThat(vo.chainRecordCount()).isEqualTo(50L);
        assertThat(vo.donorCount()).isEqualTo(9L);
        assertThat(vo.orgCount()).isEqualTo(2L);
    }

    @Test
    @DisplayName("API-71 趋势：UTC 时间按东八区归日，UTC 16:00 属次日")
    void trendGroupingByShanghaiDay() {
        StatsMapper.DonationPoint p1 = new StatsMapper.DonationPoint();
        // 2026-12-02 16:00 UTC = 12-03 00:00 +08 → 归入 12-03
        p1.setDonatedAt(LocalDateTime.of(2026, 12, 2, 16, 0));
        p1.setAmount(500L);
        StatsMapper.DonationPoint p2 = new StatsMapper.DonationPoint();
        // 2026-12-02 15:59 UTC = 12-02 23:59 +08 → 归入 12-02
        p2.setDonatedAt(LocalDateTime.of(2026, 12, 2, 15, 59));
        p2.setAmount(300L);
        when(statsMapper.donationPoints(any(), any())).thenReturn(List.of(p1, p2));

        // 时钟 2026-12-03T01:00Z = 北京时间 12-03 09:00，近 3 天 = 12-01 ~ 12-03
        List<TrendPointVO> result = service.trend(3);

        assertThat(result).hasSize(3);
        assertThat(result.get(0).date()).isEqualTo("2026-12-01");
        assertThat(result.get(1).date()).isEqualTo("2026-12-02");
        assertThat(result.get(1).amount()).isEqualTo(300L);
        assertThat(result.get(1).count()).isEqualTo(1L);
        assertThat(result.get(2).date()).isEqualTo("2026-12-03");
        assertThat(result.get(2).amount()).isEqualTo(500L);
    }

    @Test
    @DisplayName("API-22 资金流向：项目不存在抛项目未找到")
    void traceMissingProject() {
        when(projectMapper.selectByNo("PRJ-NOPE")).thenReturn(null);
        assertThatThrownBy(() -> service.trace("PRJ-NOPE"))
                .isInstanceOf(BizException.class);
    }

    @Test
    @DisplayName("API-22 资金流向：可用余额来自生成列，在途金额单独聚合")
    void trace() {
        CharityProject p = new CharityProject();
        p.setId(1L);
        p.setProjectNo("PRJ20261120000001");
        p.setTitle("测试项目");
        p.setTargetAmount(10000000L);
        p.setRaisedAmount(5000000L);
        p.setSpentAmount(1800000L);
        p.setAvailableAmount(3200000L);
        when(projectMapper.selectByNo(p.getProjectNo())).thenReturn(p);
        when(donationMapper.countConfirmedByProject(1L)).thenReturn(28L);
        when(expenseMapper.countConfirmedExpense(1L)).thenReturn(3L);
        when(expenseMapper.sumInFlightAll(1L)).thenReturn(100000L);
        when(expenseMapper.sumConfirmedByCategory(1L)).thenReturn(List.of(
                category("SUPPLIES", 1080000L, 1L),
                category("SERVICE", 450000L, 1L),
                category("TRAVEL", 270000L, 1L)));

        ProjectTraceVO vo = service.trace(p.getProjectNo());

        assertThat(vo.availableAmount()).isEqualTo(3200000L);
        assertThat(vo.inFlightAmount()).isEqualTo(100000L);
        assertThat(vo.donationCount()).isEqualTo(28L);
        assertThat(vo.expenseCount()).isEqualTo(3L);
        // 分类口径必须与 spentAmount 对得上，否则环形图会与顶部数字矛盾
        assertThat(vo.expenseByCategory()).hasSize(3);
        assertThat(vo.expenseByCategory().get(0).categoryCode()).isEqualTo("SUPPLIES");
        assertThat(vo.expenseByCategory().stream()
                .mapToLong(ProjectTraceVO.ExpenseCategoryVO::amount).sum()).isEqualTo(1800000L);
    }

    @Test
    @DisplayName("API-22 资金流向：无支出时分类为空数组而非 null")
    void traceWithoutExpenseCategories() {
        CharityProject p = new CharityProject();
        p.setId(2L);
        p.setProjectNo("PRJ20261128000003");
        p.setRaisedAmount(800000L);
        p.setSpentAmount(0L);
        p.setAvailableAmount(800000L);
        when(projectMapper.selectByNo(p.getProjectNo())).thenReturn(p);
        when(expenseMapper.sumConfirmedByCategory(2L)).thenReturn(List.of());

        ProjectTraceVO vo = service.trace(p.getProjectNo());

        assertThat(vo.expenseByCategory()).isNotNull().isEmpty();
    }

    private static ExpenseRecordMapper.CategoryAmount category(String code, Long amount, Long cnt) {
        ExpenseRecordMapper.CategoryAmount row = new ExpenseRecordMapper.CategoryAmount();
        row.setCategoryCode(code);
        row.setAmount(amount);
        row.setCnt(cnt);
        return row;
    }

    @Test
    @DisplayName("趋势天数上限 90 天，防止大范围扫描")
    void trendDaysCapped() {
        when(statsMapper.donationPoints(any(), any())).thenReturn(List.of());
        List<TrendPointVO> result = service.trend(10000);
        assertThat(result).hasSize(90);
    }
}
