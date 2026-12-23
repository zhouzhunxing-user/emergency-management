package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 应急预案模板内容校验规则（org_id=0 为平台默认规则，非0为机构覆盖/自定义规则）。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_template_rule")
public class PlanTemplateRule extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long ruleId;
    private Long orgId;
    private String ruleCode;
    private String ruleName;
    private String ruleType;
    private Integer thresholdVal;
    private String severity;
    private Integer enabled;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;

    @TableField(exist = false)
    private Boolean platformDefault;
    @TableField(exist = false)
    private Boolean overridden;
}
