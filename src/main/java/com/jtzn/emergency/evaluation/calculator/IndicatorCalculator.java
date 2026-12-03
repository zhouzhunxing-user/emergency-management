package com.jtzn.emergency.evaluation.calculator;

/**
 * 自动取数指标计算器，按编码注册为 Spring Bean。
 */
public interface IndicatorCalculator {

    /**
     * 取数编码。
     *
     * @return 编码
     */
    String code();

    /**
     * 计算指标。
     *
     * @param context 评估上下文
     * @return 取数结果
     */
    CalcResult calculate(EvalCalculatorContext context);
}
