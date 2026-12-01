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
    private String post;
    private String note;
}
