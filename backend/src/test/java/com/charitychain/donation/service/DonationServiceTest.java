package com.charitychain.donation.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.charitychain.chain.service.ChainTaskService;
import com.charitychain.common.constant.RecordType;
import com.charitychain.common.exception.BizException;
import com.charitychain.common.util.BizNoGenerator;
import com.charitychain.common.util.DigestService;
import com.charitychain.common.util.DonorRefDeriver;
import com.charitychain.common.api.PageResult;
import com.charitychain.donation.dto.AdminDonationQuery;
import com.charitychain.donation.dto.AdminDonationVO;
import com.charitychain.donation.dto.DonationCreateReq;
import com.charitychain.donation.dto.DonationVO;
import com.charitychain.donation.entity.DonationRecord;
import com.charitychain.donation.mapper.DonationRecordMapper;
import com.charitychain.project.entity.CharityProject;
import com.charitychain.project.mapper.CharityProjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 捐赠服务测试：BIZ-06~10 与幂等行为（Mockito 单元测试，不连数据库）。
 */
class DonationServiceTest {

    private DonationRecordMapper donationMapper;

    private CharityProjectMapper projectMapper;

    private ChainTaskService chainTaskService;

    private DonationService service;

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-02T04:00:00Z"), ZoneId.of("UTC"));

    private static final long USER_ID = 7L;

    @BeforeEach
    void setUp() {
        donationMapper = mock(DonationRecordMapper.class);
        projectMapper = mock(CharityProjectMapper.class);
        chainTaskService = mock(ChainTaskService.class);
        service = new DonationService(donationMapper, projectMapper, chainTaskService,
                mock(BizNoGenerator.class), new DigestService(), CLOCK);
    }

    private static CharityProject project(String status) {
        CharityProject p = new CharityProject();
        p.setId(1L);
        p.setProjectNo("PRJ20261201000008");
        p.setOrgUserId(3L);
        p.setStatus(status);
        p.setChainProjectKey("0x7274d86af934ee2e3d22ba0697ec5e61639a2639843fd9c6ca98370937346498");
        p.setStartAt(LocalDateTime.of(2026, 12, 1, 0, 0));
        p.setEndAt(LocalDateTime.of(2027, 1, 1, 0, 0));
        p.setRaisedAmount(0L);
        p.setSpentAmount(0L);
        return p;
    }

    private static DonationCreateReq req(Long amount) {
        return new DonationCreateReq("PRJ20261201000008", amount, false, null);
    }

    @Test
    @DisplayName("创建成功：PENDING + 摘要按 5.5 规范计算 + 同事务创建上链任务")
    void createWritesDigestAndChainTask() {
        when(projectMapper.selectByNo("PRJ20261201000008")).thenReturn(project("PUBLISHED"));
        when(donationMapper.selectByIdempotencyKey(anyLong(), anyString())).thenReturn(null);
        when(donationMapper.sumConfirmedByUserAndProject(anyLong(), anyLong())).thenReturn(0L);
        BizNoGenerator generator = mock(BizNoGenerator.class);
        when(generator.next(com.charitychain.common.util.BizNoType.DONATION))
                .thenReturn("DNT20261202000001");
        service = new DonationService(donationMapper, projectMapper, chainTaskService,
                generator, new DigestService(), CLOCK);

        DonationVO vo = service.create(USER_ID, "idem-key-001", req(500_000L));

        assertThat(vo.status()).isEqualTo("PENDING");
        assertThat(vo.donationNo()).isEqualTo("DNT20261202000001");

        ArgumentCaptor<DonationRecord> captor = ArgumentCaptor.forClass(DonationRecord.class);
        verify(donationMapper).insert(captor.capture());
        DonationRecord saved = captor.getValue();
        // 摘要独立复算比对（时间戳截断到秒，与 DATETIME 存储一致）
        String expect = new DigestService().digestDonation("DNT20261202000001",
                "PRJ20261201000008", 500_000L,
                LocalDateTime.of(2026, 12, 2, 4, 0, 0).toEpochSecond(ZoneOffset.UTC),
                DonorRefDeriver.derive(USER_ID));
        assertThat(saved.getDigest()).isEqualTo(expect);
        assertThat(saved.getDonorRef()).isEqualTo(DonorRefDeriver.derive(USER_ID));
        assertThat(saved.getStatus()).isEqualTo("PENDING");

        // 幂等键落库 + 上链任务同事务创建
        assertThat(saved.getClientRequestId()).isEqualTo("idem-key-001");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass((Class) Map.class);
        verify(chainTaskService).createPending(eq(RecordType.DONATION), eq(saved.getId()),
                eq("DNT20261202000001"), payload.capture());
        assertThat(payload.getValue())
                .containsEntry("amount", 500_000L)
                .containsKey("projectKey")
                .containsKey("donor")
                .containsKey("digest");
    }

    @Test
    @DisplayName("幂等重放：同 Key 返回首次结果，不产生第二条记录（BIZ-10）")
    void idempotentReplayReturnsFirstRecord() {
        when(projectMapper.selectByNo("PRJ20261201000008")).thenReturn(project("PUBLISHED"));
        DonationRecord existing = new DonationRecord();
        existing.setDonationNo("DNT20261201000001");
        existing.setProjectNo("PRJ20261201000008");
        existing.setAmount(100L);
        existing.setStatus("CONFIRMED");
        existing.setDonatedAt(LocalDateTime.of(2026, 12, 1, 1, 0));
        existing.setIsAnonymous(0);
        existing.setDigest("0".repeat(64));
        when(donationMapper.selectByIdempotencyKey(USER_ID, "same-key")).thenReturn(existing);

        DonationVO vo = service.create(USER_ID, "same-key", req(500_000L));

        assertThat(vo.donationNo()).isEqualTo("DNT20261201000001");
        verify(donationMapper, never()).insert(any(DonationRecord.class));
        verify(chainTaskService, never())
                .createPending(any(), anyLong(), anyString(), any());
    }

    @Test
    @DisplayName("BIZ-06：PUBLISHING（未完成上链）项目不可捐")
    void rejectsPublishingProject() {
        when(projectMapper.selectByNo("PRJ20261201000008")).thenReturn(project("PUBLISHING"));

        assertThatThrownBy(() -> service.create(USER_ID, "k", req(100L)))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-40003");
    }

    @Test
    @DisplayName("BIZ-06：已结束项目返回 ERR-40002")
    void rejectsClosedProject() {
        when(projectMapper.selectByNo("PRJ20261201000008")).thenReturn(project("CLOSED"));

        assertThatThrownBy(() -> service.create(USER_ID, "k", req(100L)))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-40002");
    }

    @Test
    @DisplayName("BIZ-07：金额为 0 / 超上限返回 ERR-40001")
    void rejectsInvalidAmount() {
        when(projectMapper.selectByNo("PRJ20261201000008")).thenReturn(project("PUBLISHED"));

        for (Long bad : new Long[]{0L, -1L, 1_000_001L}) {
            assertThatThrownBy(() -> service.create(USER_ID, "k", req(bad)))
                    .isInstanceOf(BizException.class)
                    .extracting("errorCode.code")
                    .isEqualTo("ERR-40001");
        }
    }

    @Test
    @DisplayName("BIZ-08：单用户单项目累计超 500 万返回 ERR-40004")
    void rejectsUserProjectLimit() {
        when(projectMapper.selectByNo("PRJ20261201000008")).thenReturn(project("PUBLISHED"));
        when(donationMapper.selectByIdempotencyKey(anyLong(), anyString())).thenReturn(null);
        when(donationMapper.sumConfirmedByUserAndProject(USER_ID, 1L)).thenReturn(499_999_999L);

        assertThatThrownBy(() -> service.create(USER_ID, "k", req(500L)))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-40004");
    }

    @Test
    @DisplayName("幂等键缺失返回 ERR-40005")
    void requiresIdempotencyKey() {
        assertThatThrownBy(() -> service.create(USER_ID, " ", req(100L)))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-40005");
    }

    @Test
    @DisplayName("单笔查询：非本人且非管理员返回 404（数据归属校验）")
    void detailRestrictedToOwnerOrAdmin() {
        DonationRecord record = new DonationRecord();
        record.setDonationNo("DNT20261202000001");
        record.setUserId(42L);
        record.setProjectId(1L);
        record.setProjectNo("PRJ20261201000008");
        record.setDonatedAt(LocalDateTime.of(2026, 12, 2, 1, 0));
        record.setDigest("0".repeat(64));
        when(donationMapper.selectByNo("DNT20261202000001")).thenReturn(record);

        assertThatThrownBy(() -> service.getByNo(7L, false, "DNT20261202000001"))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-10003");
    }

    @Test
    @DisplayName("API-42 管理端查询：非法 status 直接报参数错误，不打库")
    void adminPageRejectsInvalidStatus() {
        assertThatThrownBy(() -> service.adminPage(
                new AdminDonationQuery(1, 20, null, "SOMETHING", null, null, null)))
                .isInstanceOf(BizException.class)
                .extracting("errorCode.code")
                .isEqualTo("ERR-10002");

        verify(donationMapper, never()).selectAdminPage(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("API-42 管理端查询：关键词去空格、时间转 UTC、出参为 UTC ISO")
    void adminPageMapsRowsAndConvertsTime() {
        DonationRecordMapper.AdminDonationRow row = new DonationRecordMapper.AdminDonationRow();
        row.setDonationNo("DNT20261202000001");
        row.setProjectNo("PRJ20261120000001");
        row.setProjectTitle("山区儿童助学计划");
        row.setUserId(5L);
        row.setDonorName("林小善");
        row.setAmount(500_000L);
        row.setStatus("CONFIRMED");
        row.setDonatedAt(LocalDateTime.of(2026, 12, 2, 3, 42, 6));
        row.setTxHash("0xabc");

        Page<DonationRecordMapper.AdminDonationRow> page = new Page<>(1, 20);
        page.setRecords(List.of(row));
        page.setTotal(1);
        when(donationMapper.selectAdminPage(any(), any(), any(), any(), any(), any())).thenReturn(page);

        PageResult<AdminDonationVO> result = service.adminPage(new AdminDonationQuery(
                1, 20, null, null, " 林 ",
                OffsetDateTime.parse("2026-12-01T00:00:00+08:00"), null));

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getList()).hasSize(1);
        assertThat(result.getList().get(0).donatedAt()).isEqualTo("2026-12-02T03:42:06Z");
        assertThat(result.getList().get(0).donorName()).isEqualTo("林小善");

        org.mockito.ArgumentCaptor<LocalDateTime> from =
                org.mockito.ArgumentCaptor.forClass(LocalDateTime.class);
        verify(donationMapper).selectAdminPage(any(), any(), any(), eq("林"), from.capture(), any());
        // 2026-12-01T00:00+08:00 = 2026-11-30T16:00Z
        assertThat(from.getValue()).isEqualTo(LocalDateTime.of(2026, 11, 30, 16, 0));
    }
}
