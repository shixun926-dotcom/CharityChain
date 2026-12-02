package com.charitychain.donation.dto;

import com.charitychain.donation.entity.DonationRecord;
import com.charitychain.project.entity.CharityProject;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 捐赠视图。创建响应（API-40，202）与轮询响应（API-41）共用。
 *
 * <p>轮询接口必须轻：不带项目富文本、不带统计（文档 7.5）。</p>
 */
public record DonationVO(
        String donationNo,
        String projectNo,
        String projectTitle,
        Long amount,
        String donatedAt,
        String status,
        String digest,
        ChainVO chain,
        Integer isAnonymous,
        String remark
) {

    /**
     * 链上信息（API-41）。PENDING 时 {@code txHash/...} 为 null，前端据 {@code status} 渲染，
     * 不得用「有无 txHash」判断成败。
     */
    public record ChainVO(String recordKey, String txHash, Long blockNumber, String confirmedAt) {

        public static ChainVO of(String recordKey, String txHash, Long blockNumber,
                                 LocalDateTime confirmedAt) {
            return new ChainVO(recordKey, txHash, blockNumber,
                    confirmedAt == null ? null : confirmedAt.atOffset(ZoneOffset.UTC).toString());
        }
    }

    public static DonationVO created(DonationRecord record, CharityProject project) {
        return new DonationVO(record.getDonationNo(), record.getProjectNo(),
                project == null ? null : project.getTitle(),
                record.getAmount(), iso(record.getDonatedAt()), record.getStatus(),
                record.getDigest(), null, record.getIsAnonymous(), record.getRemark());
    }

    public static DonationVO of(DonationRecord record, CharityProject project) {
        ChainVO chain = record.getChainRecordKey() == null ? null
                : ChainVO.of(record.getChainRecordKey(), record.getChainTxHash(),
                record.getChainBlockNumber(), record.getChainConfirmedAt());
        return new DonationVO(record.getDonationNo(), record.getProjectNo(),
                project == null ? null : project.getTitle(),
                record.getAmount(), iso(record.getDonatedAt()), record.getStatus(),
                record.getDigest(), chain, record.getIsAnonymous(), record.getRemark());
    }

    private static String iso(LocalDateTime time) {
        return time == null ? null : time.atOffset(ZoneOffset.UTC).toString();
    }
}
