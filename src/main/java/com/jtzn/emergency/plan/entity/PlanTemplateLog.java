package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 预案模板修改记录。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_template_log")
public class PlanTemplateLog extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long logId;
    private Long orgId;
    private Long templateId;
    private String action;
    private String version;
    private String operator;
    private String note;
}
