package com.jtzn.emergency.evaluation.calculator;

/**
 * 自动取数的评估上下文。
 *
 * @param orgId   机构ID
 * @param eventId 事件ID，事件类评估填写
 * @param planId  预案ID，预案评估填写
 * @param period  评估期间
 */
public record EvalCalculatorContext(Long orgId, Long eventId, Long planId, String period) {
}
