package com.charitychain.donation.dto;

import com.charitychain.donation.mapper.DonationRecordMapper.AdminDonationRow;

import java.time.ZoneOffset;

/**
 * API-42 管理端捐赠明细（含捐赠人与项目，供运营检索）。
 *
 * <p>与 C 端 {@link DonationVO} 的区别：多了 {@code donorName/userId/projectTitle}，
 * 且<b>不做脱敏以外的裁剪</b>——运营需要完整链路定位问题。匿名捐赠只隐藏昵称，
 * 用户 id 仍返回，因为「匿名」是对外展示的语义，不是对平台隐藏身份。</p>
 */
public record AdminDonationVO(
        String donationNo,
        String projectNo,
        String projectTitle,
        Long userId,
        String donorName,
        Long amount,
        String status,
        String donatedAt,
        String txHash,
        Integer isAnonymous,
        String digest
) {

    public static AdminDonationVO of(AdminDonationRow row) {
        return new AdminDonationVO(
                row.getDonationNo(),
                row.getProjectNo(),
                row.getProjectTitle(),
                row.getUserId(),
                row.getDonorName(),
                row.getAmount(),
                row.getStatus(),
                row.getDonatedAt() == null ? null
                        : row.getDonatedAt().atOffset(ZoneOffset.UTC).toString(),
                row.getTxHash(),
                row.getIsAnonymous(),
                row.getDigest());
    }
}
