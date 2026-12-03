package com.charitychain.chain.service;

import com.charitychain.chain.dto.VerifyVO;
import com.charitychain.chain.ledger.ChainLedger;
import com.charitychain.chain.ledger.OnChainRecord;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.util.DigestService;
import com.charitychain.donation.entity.DonationRecord;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.expense.entity.ExpenseRecord;
import com.charitychain.expense.mapper.ExpenseRecordMapper;
import com.charitychain.project.entity.CharityProject;
import com.charitychain.project.mapper.CharityProjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证服务测试：覆盖文档 5.6.3 的四种结果，以及「篡改演示」的核心判定。
 */
class ChainVerifyServiceTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-02T04:35:00Z"), ZoneId.of("UTC"));
    private static final String DONATION_NO = "DNT20261202000137";
    private static final String PROJECT_NO = "PRJ20261201000008";
    private static final String DONOR_REF = "0xc4bdfde87c8f417303d3377d004a4e1028306c10";
    private static final LocalDateTime DONATED_AT = LocalDateTime.of(2026, 12, 2, 4, 31, 12);
    private static final long EPOCH = DONATED_AT.toEpochSecond(ZoneOffset.UTC);
    private static final long AMOUNT = 500000L;

    private ChainLedger ledger;
    private DigestService digestService;
    private DonationRecordMapper donationMapper;
    private ExpenseRecordMapper expenseMapper;
    private CharityProjectMapper projectMapper;
    private ChainVerifyService service;
    private String correctDigest;

    @BeforeEach
    void setUp() {
        ledger = mock(ChainLedger.class);
        digestService = new DigestService();
        donationMapper = mock(DonationRecordMapper.class);
        expenseMapper = mock(ExpenseRecordMapper.class);
        projectMapper = mock(CharityProjectMapper.class);
        service = new ChainVerifyService(ledger, digestService, donationMapper,
                expenseMapper, projectMapper, CLOCK);
        correctDigest = digestService.digestDonation(DONATION_NO, PROJECT_NO,
                AMOUNT, EPOCH, DONOR_REF);
    }

    private DonationRecord donation(String status, long amount) {
        DonationRecord d = new DonationRecord();
        d.setDonationNo(DONATION_NO);
        d.setProjectNo(PROJECT_NO);
        d.setAmount(amount);
        d.setDonatedAt(DONATED_AT);
        d.setDonorRef(DONOR_REF);
        d.setStatus(status);
        d.setDigest(amount == AMOUNT ? correctDigest : "0".repeat(64));
        return d;
    }

    private OnChainRecord onChain(String digest) {
        Map<String, Object> fields = Map.of(
                "digest", "0x" + digest,
                "amount", AMOUNT,
                "donatedAtEpoch", EPOCH,
                "donor", DONOR_REF);
        return new OnChainRecord("0x" + digest, DONATED_AT, "0xtx123", fields);
    }

    @Test
    @DisplayName("MATCHED：链下重算摘要与链上存证一致")
    void matched() {
        when(donationMapper.selectByNo(DONATION_NO)).thenReturn(donation("CONFIRMED", AMOUNT));
        when(ledger.read(RecordType.DONATION, DONATION_NO)).thenReturn(onChain(correctDigest));

        VerifyVO result = service.verify(RecordType.DONATION, DONATION_NO);

        assertThat(result.result()).isEqualTo("MATCHED");
        assertThat(result.offChainDigest()).isEqualTo("0x" + correctDigest);
        assertThat(result.onChainDigest()).isEqualTo("0x" + correctDigest);
        assertThat(result.fieldDiffs()).isEmpty();
        assertThat(result.message()).contains("一致");
    }

    @Test
    @DisplayName("MISMATCHED：金额被改成 50 分后重算不一致，并给出字段差异")
    void mismatchedAmount() {
        when(donationMapper.selectByNo(DONATION_NO)).thenReturn(donation("CONFIRMED", 50L));
        when(ledger.read(RecordType.DONATION, DONATION_NO)).thenReturn(onChain(correctDigest));

        VerifyVO result = service.verify(RecordType.DONATION, DONATION_NO);

        assertThat(result.result()).isEqualTo("MISMATCHED");
        assertThat(result.offChainDigest()).isNotEqualTo(result.onChainDigest());
        assertThat(result.fieldDiffs()).extracting("field").contains("amount", "digest");
        assertThat(result.fieldDiffs())
                .filteredOn(d -> d.field().equals("amount"))
                .singleElement()
                .satisfies(d -> {
                    assertThat(d.offChain()).isEqualTo("50");
                    assertThat(d.onChain()).isEqualTo("500000");
                    assertThat(d.matched()).isFalse();
                });
    }

    @Test
    @DisplayName("NOT_ON_CHAIN：PENDING 状态不能被误判为篡改")
    void pendingIsNotOnChain() {
        when(donationMapper.selectByNo(DONATION_NO)).thenReturn(donation("PENDING", AMOUNT));
        when(ledger.read(RecordType.DONATION, DONATION_NO)).thenReturn(null);

        VerifyVO result = service.verify(RecordType.DONATION, DONATION_NO);

        assertThat(result.result()).isEqualTo("NOT_ON_CHAIN");
        assertThat(result.bizStatus()).isEqualTo("PENDING");
        assertThat(result.offChainDigest()).isNull();
    }

    @Test
    @DisplayName("NOT_ON_CHAIN：CONFIRMED 但无链上存证（种子历史数据）")
    void confirmedWithoutLedger() {
        when(donationMapper.selectByNo(DONATION_NO)).thenReturn(donation("CONFIRMED", AMOUNT));
        when(ledger.read(RecordType.DONATION, DONATION_NO)).thenReturn(null);

        VerifyVO result = service.verify(RecordType.DONATION, DONATION_NO);

        assertThat(result.result()).isEqualTo("NOT_ON_CHAIN");
    }

    @Test
    @DisplayName("OFFCHAIN_MISSING：链上有存证但链下记录不存在")
    void offchainMissing() {
        when(donationMapper.selectByNo(DONATION_NO)).thenReturn(null);
        when(ledger.read(RecordType.DONATION, DONATION_NO)).thenReturn(onChain(correctDigest));

        VerifyVO result = service.verify(RecordType.DONATION, DONATION_NO);

        assertThat(result.result()).isEqualTo("OFFCHAIN_MISSING");
        assertThat(result.onChainDigest()).isEqualTo("0x" + correctDigest);
    }

    @Test
    @DisplayName("非法字段值导致无法重算摘要时，按 MISMATCHED 处理而不是 500")
    void illegalFieldValueIsMismatched() {
        when(donationMapper.selectByNo(DONATION_NO)).thenReturn(donation("CONFIRMED", 0L));
        when(ledger.read(RecordType.DONATION, DONATION_NO)).thenReturn(onChain(correctDigest));

        VerifyVO result = service.verify(RecordType.DONATION, DONATION_NO);

        assertThat(result.result()).isEqualTo("MISMATCHED");
        assertThat(result.offChainDigest()).isNull();
    }

    @Test
    @DisplayName("项目验证：摘要按 targetAmount + startAt 重算")
    void projectVerification() {
        CharityProject project = new CharityProject();
        project.setProjectNo(PROJECT_NO);
        project.setStatus("PUBLISHED");
        project.setTargetAmount(10000000L);
        project.setStartAt(LocalDateTime.of(2026, 12, 1, 0, 0));
        long startEpoch = project.getStartAt().toEpochSecond(ZoneOffset.UTC);
        String projectDigest = digestService.digestProject(PROJECT_NO, 10000000L, startEpoch);
        when(projectMapper.selectByNo(PROJECT_NO)).thenReturn(project);
        when(ledger.read(RecordType.PROJECT, PROJECT_NO)).thenReturn(new OnChainRecord(
                "0x" + projectDigest, DONATED_AT, "0xtx", Map.of(
                "digest", "0x" + projectDigest,
                "targetAmount", 10000000L,
                "startAtEpoch", startEpoch)));

        VerifyVO result = service.verify(RecordType.PROJECT, PROJECT_NO);

        assertThat(result.result()).isEqualTo("MATCHED");
    }

    @Test
    @DisplayName("项目批量验证：分类统计各状态数量")
    void batchVerify() {
        CharityProject project = new CharityProject();
        project.setId(1L);
        project.setProjectNo(PROJECT_NO);
        project.setStatus("PUBLISHED");
        project.setTargetAmount(10000000L);
        project.setStartAt(LocalDateTime.of(2026, 12, 1, 0, 0));
        when(projectMapper.selectByNo(PROJECT_NO)).thenReturn(project);
        when(donationMapper.selectByProjectId(1L)).thenReturn(List.of(donation("PENDING", AMOUNT)));
        when(donationMapper.selectByNo(DONATION_NO)).thenReturn(donation("PENDING", AMOUNT));
        when(expenseMapper.selectByProjectId(1L)).thenReturn(List.of());

        ChainVerifyService.BatchResult result = service.verifyProject(PROJECT_NO);

        assertThat(result.total()).isEqualTo(2); // 1 捐赠 + 1 项目
        assertThat(result.notOnChain()).isEqualTo(2); // 捐赠 PENDING，项目无存证
        assertThat(result.matched()).isZero();
    }
}
