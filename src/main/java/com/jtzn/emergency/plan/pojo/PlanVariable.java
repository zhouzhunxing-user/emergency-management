package com.jtzn.emergency.plan.pojo;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 预案模板变量，用于半自动化生成时替换。
 */
@Data
@NoArgsConstructor
public class PlanVariable {

    private String name;
    private String value;
}
