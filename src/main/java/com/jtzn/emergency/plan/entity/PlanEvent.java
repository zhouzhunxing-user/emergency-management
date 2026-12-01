package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 突发事件：上游推送或人工登记，用于匹配预案并生成处置方案。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_event")
public class PlanEvent extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long eventId;
    private Long orgId;
    private String eventNo;
    private String title;
    private String category;
    private String eventType;
    private String level;
    private String levelSource;
    private String impactDegree;
    private String impactSource;
    private String impactScope;
    private String road;
    private String direction;
    private String region;
    private String location;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime occurredAt;
    private String sourceSystem;
    private String reporter;
    private String status;
    private String description;
    private String keywords;
    private String casualties;
    private String weather;
    private String vehicles;
    private Long linkedPlanId;
    private Long linkedTemplateId;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime generatedAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime pushedAt;
    private String receipt;

    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String orgName;
}
