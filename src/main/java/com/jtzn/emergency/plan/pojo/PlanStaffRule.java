package com.jtzn.emergency.plan.pojo;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 预案联动人员规则。
 */
@Data
@NoArgsConstructor
public class PlanStaffRule {

    private String role;
    private Integer count;
    /** 关联人员ID，优先按该人员精确匹配 */
    private Long staffId;
    /** 关联队伍ID，人员ID为空时优先在该队伍内匹配 */
    private Long teamId;
    private String post;
    private String note;
}
