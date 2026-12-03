package com.jtzn.emergency.plan.pojo;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 预案联动物资。
 */
@Data
@NoArgsConstructor
public class PlanResourceRef {

    /** 关联物资ID，优先按该物资精确匹配 */
    private Long materialId;
    private String name;
    private BigDecimal qty;
    private String unit;
    private String note;
}
