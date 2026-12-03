package com.charitychain.stats.dto;

/** 捐赠趋势单点（API-71）：日期为东八区自然日，金额为分。 */
public record TrendPointVO(String date, Long amount, Long count) {
}
