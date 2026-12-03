package com.jtzn.emergency.event.pojo.response;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 区域风险：事件数、较大及以上数量、风险指数与首要事件类别。
 */
@Data
public class EventStatRegionVO {

    /** 区域名称，坐标表中没有的区域归入“其他” */
    private String region;
    /** 事件数 */
    private Long eventCount;
    /** 较大及以上数量 */
    private Long majorCount;
    /** 直接损失（万元） */
    private BigDecimal directLoss;
    /** 风险指数，最高 100 */
    private BigDecimal riskIndex;
    /** 风险等级：高风险、中风险、低风险 */
    private String riskLevel;
    /** 数量最多的事件类别 */
    private String topCategory;
}
