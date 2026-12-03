package com.jtzn.emergency.event.pojo.response;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 分组统计结果，支持主维度与子维度的组合。
 */
@Data
public class EventStatGroupVO {

    /** 主维度分组值 */
    private String group;
    /** 子维度分组值，单一维度时为空 */
    private String subGroup;
    /** 事件数 */
    private Long eventCount;
    /** 较大及以上数量 */
    private Long majorCount;
    /** 直接损失（万元） */
    private BigDecimal directLoss;
    /** 已核定处置成本（万元） */
    private BigDecimal disposalCost;
    /** 平均上报时长（分钟） */
    private Double avgReportMinutes;
    /** 平均处置时长（分钟） */
    private Double avgDisposeMinutes;
    /** 伤亡人数 */
    private Long casualtyCount;
}
