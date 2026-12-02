package com.charitychain.project.dto;

import com.charitychain.project.entity.CharityProject;
import com.charitychain.project.entity.ProjectProgress;

import java.util.List;

/**
 * 项目视图。字段与前端 Mock 对齐（{@code raisedAmount/targetAmount/...}），切换后端零改动。
 *
 * @param projectNo     项目单号
 * @param title
 * @param summary
 * @param content
 * @param categoryCode
 * @param orgName       组织名（关联 sys_user.org_name）
 * @param targetAmount  目标金额（分）
 * @param raisedAmount  已筹（分，仅 CONFIRMED）
 * @param spentAmount   已支出（分，仅 CONFIRMED 净支出）
 * @param donorCount    捐赠笔数（CONFIRMED）
 * @param status
 * @param startAt / endAt  UTC（ISO-8601 序列化为 +08:00 由 Jackson 统一处理）
 */
public record ProjectVO(
        String projectNo,
        String title,
        String summary,
        String content,
        String coverUrl,
        String categoryCode,
        String orgName,
        Long targetAmount,
        Long raisedAmount,
        Long spentAmount,
        Long availableAmount,
        long donorCount,
        String status,
        String startAt,
        String endAt,
        String reviewRemark,
        List<ProgressVO> progressList
) {

    /** 进度子项（API-24 / 详情页内嵌）。 */
    public record ProgressVO(String title, String content, Integer progressPercent,
                             String publishedAt, String publisher) {

        public static ProgressVO of(ProjectProgress p, String publisher) {
            return new ProgressVO(p.getTitle(), p.getContent(), p.getProgressPercent(),
                    iso(p.getPublishedAt()), publisher);
        }
    }

    private static String iso(java.time.LocalDateTime time) {
        return time == null ? null
                : time.atOffset(java.time.ZoneOffset.UTC).toString();
    }

    public static ProjectVO of(CharityProject p, String orgName, long donorCount) {
        return of(p, orgName, donorCount, null);
    }

    public static ProjectVO of(CharityProject p, String orgName, long donorCount,
                               List<ProgressVO> progressList) {
        return new ProjectVO(p.getProjectNo(), p.getTitle(), p.getSummary(), p.getContent(),
                p.getCoverUrl(), p.getCategoryCode(), orgName,
                p.getTargetAmount(), p.getRaisedAmount(), p.getSpentAmount(), p.getAvailableAmount(),
                donorCount, p.getStatus(), iso(p.getStartAt()), iso(p.getEndAt()),
                p.getReviewRemark(), progressList);
    }
}
