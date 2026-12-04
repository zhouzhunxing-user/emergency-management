package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.jtzn.emergency.common.entity.BaseEntity;
import com.jtzn.emergency.plan.pojo.PlanCaseStep;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

/**
 * 历史处置案例，用于预案与案例比对。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_case")
public class PlanCase extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long caseId;
    private Long orgId;
    private String title;
    private String eventType;
    private String level;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate caseDate;
    private String location;
    private Long planId;
    /** 沉淀来源事件ID */
    private Long sourceEventId;
    private String duration;
    private String summary;
    private String resources;
    private String evaluation;
    private String keywords;
    @JsonIgnore
    private String stepsJson;

    @TableField(exist = false)
    private List<PlanCaseStep> steps;
    @TableField(exist = false)
    private String orgName;
}
