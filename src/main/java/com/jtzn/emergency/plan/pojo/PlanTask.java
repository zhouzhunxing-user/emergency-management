package com.jtzn.emergency.plan.pojo;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 预案任务分发规则。
 */
@Data
@NoArgsConstructor
public class PlanTask {

    private Integer no;
    private String task;
    private String owner;
    private String due;
    private String standard;
}
