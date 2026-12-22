package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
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
    /** 来源：SYSTEM_PUSH/DUTY_RECORD/MANUAL/HISTORY_IMPORT */
    private String sourceType;
    private String eventNo;
    /** 外部系统事件编号，用于推送去重 */
    private String externalEventNo;
    /** 关联值班记录ID */
    private Long recordId;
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
    /** 关联标准区域ID（emg_visual_region） */
    private Long regionId;
    /** 事发经度 */
    private BigDecimal longitude;
    /** 事发纬度 */
    private BigDecimal latitude;
    private String location;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime occurredAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime reportedAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime confirmedAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime startedAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime closedAt;
    private Integer isHistory;
    private String dataSource;
    /** 处置结果登记状态：NONE 未登记、DRAFT 草稿、CONFIRMED 已确认 */
    private String outcomeStatus;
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
    /** 关联值班记录编号，仅展示用 */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String recordNo;
}
