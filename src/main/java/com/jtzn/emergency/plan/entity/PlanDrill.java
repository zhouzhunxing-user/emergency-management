package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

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
    private Long planId;
    private String drillName;
    private String drillType;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate plannedDate;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate actualDate;
    private String organizer;
    private String participants;
    private String status;
    private String result;
    private String issues;

    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String planName;
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String orgName;
}
