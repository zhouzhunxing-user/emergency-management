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
 * 事件时间线：上报、确认、生成方案、推送、处置、闭环。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_event_log")
public class PlanEventLog extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long logId;
    private Long orgId;
    private Long eventId;
    private String action;
    private String title;
    private String content;
    private String operator;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime logTime;
}
