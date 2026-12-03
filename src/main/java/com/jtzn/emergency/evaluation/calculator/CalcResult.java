package com.jtzn.emergency.evaluation.calculator;

import java.math.BigDecimal;

/**
 * 自动取数结果。
 *
 * @param valueText 实际值描述
 * @param score     分数
 * @param hasData   是否有数据
 */
public record CalcResult(String valueText, BigDecimal score, boolean hasData) {

    /**
     * 无数据结果。
     *
     * @param valueText 说明
     * @return 结果
     */
    public static CalcResult noData(String valueText) {
        return new CalcResult(valueText, null, false);
    }
}
