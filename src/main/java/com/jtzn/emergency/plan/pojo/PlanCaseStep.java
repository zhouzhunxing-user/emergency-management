package com.jtzn.emergency.plan.pojo;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 历史案例处置步骤，用于与预案流程逐节点比对。
 */
@Data
@NoArgsConstructor
public class PlanCaseStep {

    private Integer no;
    private String name;
    private String time;
    private String action;
    private String effect;
    private String diff;
}
