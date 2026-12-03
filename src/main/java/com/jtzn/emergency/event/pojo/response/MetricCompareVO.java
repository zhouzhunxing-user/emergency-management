package com.jtzn.emergency.event.pojo.response;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 当期与基准期的指标对比。
 */
@Data
public class MetricCompareVO {

    /** 指标编码 */
    private String key;
    /** 指标名称 */
    private String label;
    /** 单位 */
    private String unit;
    /** 当期值 */
    private BigDecimal currentValue;
    /** 基准期值 */
    private BigDecimal baselineValue;
    /** 差值，当期减基准期 */
    private BigDecimal diff;
    /** 变化率（百分比），基准期为 0 时为空 */
    private BigDecimal changeRate;
    /** 基准期为 0 且当期有值，显示“新增” */
    private Boolean newAdded;
}
