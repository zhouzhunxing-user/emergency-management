package com.jtzn.emergency.event.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 统计口径的纯计算方法：风险指数、风险等级、损失等级与百分比。
 * <p>
 * 定义见《开发总纲》4.1.2 节与 4.2.3 节，单独成类便于单元测试。
 */
public final class EventStatCalculator {

    /** 风险指数上限 */
    private static final BigDecimal RISK_CAP = new BigDecimal("100");
    /** 高风险阈值 */
    private static final BigDecimal HIGH_RISK = new BigDecimal("70");
    /** 中风险阈值 */
    private static final BigDecimal MEDIUM_RISK = new BigDecimal("45");

    private EventStatCalculator() {
    }

    /**
     * 区域风险指数：平滑渐近映射，{@code 100 × raw / (raw + 80)}，
     * 其中 {@code raw = 7 × 事件数 + 18 × 较大及以上 + 直接损失 ÷ 8}。
     * <p>
     * 采用渐近曲线而非线性截断，避免十余起普通事件就全部顶格 100，
     * 同时保留 45 / 70 阈值区间的区分度。
     *
     * @param eventCount 事件数
     * @param majorCount 较大及以上数量
     * @param directLoss 直接损失（万元），可空
     * @return 风险指数，保留一位小数
     */
    public static BigDecimal riskIndex(long eventCount, long majorCount, BigDecimal directLoss) {
        BigDecimal loss = directLoss == null || directLoss.compareTo(BigDecimal.ZERO) < 0
                ? BigDecimal.ZERO : directLoss;
        BigDecimal raw = BigDecimal.valueOf(eventCount).multiply(BigDecimal.valueOf(7))
                .add(BigDecimal.valueOf(majorCount).multiply(BigDecimal.valueOf(18)))
                .add(loss.divide(BigDecimal.valueOf(8), 2, RoundingMode.HALF_UP));
        if (raw.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return raw.multiply(RISK_CAP)
                .divide(raw.add(BigDecimal.valueOf(80)), 1, RoundingMode.HALF_UP)
                .min(RISK_CAP);
    }

    /**
     * 风险等级：70 及以上高风险，45 至 69 中风险，45 以下低风险。
     *
     * @param riskIndex 风险指数
     * @return 风险等级
     */
    public static String riskLevel(BigDecimal riskIndex) {
        if (riskIndex == null) {
            return "低风险";
        }
        if (riskIndex.compareTo(HIGH_RISK) >= 0) {
            return "高风险";
        }
        if (riskIndex.compareTo(MEDIUM_RISK) >= 0) {
            return "中风险";
        }
        return "低风险";
    }

    /**
     * 单次事件的损失等级：50 万元以上重大，20 万元以上较大，5 万元以上一般，大于 0 轻微，否则无损失。
     *
     * @param directLoss 直接损失（万元），可空
     * @return 损失等级
     */
    public static String lossBand(BigDecimal directLoss) {
        if (directLoss == null || directLoss.compareTo(BigDecimal.ZERO) <= 0) {
            return "无损失";
        }
        if (directLoss.compareTo(new BigDecimal("50")) >= 0) {
            return "重大";
        }
        if (directLoss.compareTo(new BigDecimal("20")) >= 0) {
            return "较大";
        }
        if (directLoss.compareTo(new BigDecimal("5")) >= 0) {
            return "一般";
        }
        return "轻微";
    }

    /**
     * 百分比：分母为 0 时返回空。
     *
     * @param numerator   分子
     * @param denominator 分母
     * @return 百分比，保留一位小数
     */
    public static BigDecimal percent(long numerator, long denominator) {
        if (denominator <= 0) {
            return null;
        }
        return BigDecimal.valueOf(numerator).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 1, RoundingMode.HALF_UP);
    }

    /**
     * 元换算为万元，保留两位小数。
     *
     * @param yuan 金额（元）
     * @return 金额（万元）
     */
    public static BigDecimal toWan(BigDecimal yuan) {
        if (yuan == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return yuan.divide(BigDecimal.valueOf(10000), 2, RoundingMode.HALF_UP);
    }
}
