package com.charitychain.chain.dto;

/**
 * 单字段比对结果（文档 4.6「逐字段比对」）。
 *
 * <p>摘要不一致时，只告诉用户「不一致」没有说服力；这里把参与摘要的关键字段
 * 逐个列出，让页面高亮「链下被改过」的那一列。字段值统一用字符串承载，
 * 避免金额（分）/时间戳（epoch 秒）混用同一 Object 造成前端误渲染。</p>
 *
 * @param field    字段名（英文，稳定标识）
 * @param label    中文说明
 * @param offChain 链下当前值
 * @param onChain  链上存证值（来自链上任务 payload 快照）
 * @param matched  是否一致
 */
public record FieldDiffVO(String field, String label, String offChain, String onChain, boolean matched) {

    public static FieldDiffVO of(String field, String label, Object offChain, Object onChain) {
        String left = offChain == null ? null : offChain.toString();
        String right = onChain == null ? null : onChain.toString();
        boolean matched = left == null ? right == null : left.equals(right);
        return new FieldDiffVO(field, label, left, right, matched);
    }
}
