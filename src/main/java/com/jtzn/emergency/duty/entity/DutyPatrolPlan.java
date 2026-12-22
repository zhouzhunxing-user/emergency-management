package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalTime;

/** 机构级巡查标准与周期计划。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_patrol_plan")
public class DutyPatrolPlan extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long planId;
    private Long orgId;
    private String planName;
    private String pointName;
    /** 关联标准巡查点位ID */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private Long pointId;
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private Long cameraId;
    private String checklist;
    private Long ownerId;
    private String frequency;
    private Integer weekday;
    @JsonFormat(pattern = "HH:mm")
    private LocalTime planAt;
    private LocalDate startsOn;
    private Boolean enabled;
}
