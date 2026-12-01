package com.jtzn.emergency.plan.pojo;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 预案处置流程节点。
 */
@Data
@NoArgsConstructor
public class PlanNode {

    private Integer no;
    private String name;
    private String duration;
    private String owner;
    private String output;
    private String standard;
}
