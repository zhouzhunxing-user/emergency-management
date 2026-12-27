package com.jtzn.emergency.evaluation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 应急评估任务：五类评估共用。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_task")
public class EvalTask extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long taskId;
    private String taskNo;
    /** SYSTEM/CAPABILITY/PLAN/EFFECT/LOSS */
    private String evalType;
    private Long orgId;
    /** ORG/PLAN/EVENT */
    private String objectType;
    private Long objectId;
    private String objectName;
    private String period;
    private Long eventId;
    private Long planId;
    private String title;
    /** DRAFT/CONFIRMED/REPORTED/ARCHIVED/CANCELLED */
    private String status;
    /** NOT_REQUIRED/NONE/REPLAYED */
    private String replayStatus;
    private Long indicatorSystemId;
    private BigDecimal totalScore;
    private String grade;
    private String harmLevel;
    private String conclusion;
    private String problems;
    private String suggestions;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime deadline;
    private String costStatus;
    private String lossStatus;
    private Long evaluatorId;
    private String evaluatorName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime evaluatedAt;
    private Long confirmedBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime confirmedAt;
    private String cancelReason;
    private Long reportId;
    private Long prevTaskId;
    /** 是否历史导入（隔离历史事件合成的成本/损失任务，不进入真实列表与覆盖率） */
    private Integer isHistory;

    @TableField(exist = false)
    private String orgName;
    @TableField(exist = false)
    private Boolean overdue;
    @TableField(exist = false)
    private List<EvalIndicator> dimensions;
    @TableField(exist = false)
    private String eventLevel;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    @TableField(exist = false)
    private LocalDateTime eventOccurredAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    @TableField(exist = false)
    private LocalDateTime eventClosedAt;
    @TableField(exist = false)
    private String relatedLossStatus;
    @TableField(exist = false)
    private Long replayReportId;
}
