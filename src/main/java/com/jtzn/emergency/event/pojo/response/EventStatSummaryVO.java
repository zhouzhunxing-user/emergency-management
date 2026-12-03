package com.jtzn.emergency.event.pojo.response;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 事件核心指标，同时给出参与计算的样本数。
 */
@Data
public class EventStatSummaryVO {

    /** 事件总数 */
    private Long eventCount;
    /** 较大及以上事件数 */
    private Long majorCount;
    /** 平均上报时长（分钟） */
    private Double avgReportMinutes;
    /** 平均到场时长（分钟） */
    private Double avgArriveMinutes;
    /** 平均处置时长（分钟） */
    private Double avgDisposeMinutes;
    /** 直接经济损失（万元） */
    private BigDecimal directLoss;
    /** 间接经济损失（万元） */
    private BigDecimal indirectLoss;
    /** 已核定处置成本（万元） */
    private BigDecimal disposalCost;
    /** 伤亡人数 */
    private Long casualtyCount;
    /** 处置效果评估覆盖率（百分比） */
    private BigDecimal effectCoverageRate;
    /** 已登记处置结果的事件数 */
    private Long outcomeSampleCount;
    /** 上报时长的样本数 */
    private Long reportSampleCount;
    /** 到场时长的样本数 */
    private Long arriveSampleCount;
    /** 处置时长的样本数 */
    private Long disposeSampleCount;
    /** 损失样本数 */
    private Long lossSampleCount;
    /** 成本样本数 */
    private Long costSampleCount;
    /** 已确认的处置效果评估任务数 */
    private Long effectTaskCount;
}
