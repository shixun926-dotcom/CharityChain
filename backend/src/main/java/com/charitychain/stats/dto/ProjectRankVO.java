package com.charitychain.stats.dto;

/** 项目排行（API-72）。 */
public record ProjectRankVO(String projectNo, String title, Long raisedAmount, Long donorCount) {
}
