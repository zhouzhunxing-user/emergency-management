package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 预案演练与培训计划。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_drill")
public class PlanDrill extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long drillId;
    private Long orgId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long planId;
    private String drillName;
    private String drillType;
    private String drillMode;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate plannedDate;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate actualDate;
    private String organizer;
    private String participants;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String participantIds;
    private String status;
    private String result;
    private String issues;
    @JsonIgnore
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String simStepsJson;
    private String rectifyStatus;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String rectifyOwner;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate rectifyDueDate;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String rectifyNote;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long revisedPlanId;

    @TableField(exist = false)
    private String planName;
    @TableField(exist = false)
    private String orgName;
    @TableField(exist = false)
    private String revisedPlanVersion;
    @TableField(exist = false)
    private String revisedPlanName;
    @TableField(exist = false)
    private List<Map<String, Object>> simSteps;
}
