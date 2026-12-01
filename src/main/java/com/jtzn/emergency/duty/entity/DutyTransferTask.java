package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_transfer_task")
public class DutyTransferTask extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long taskId;
    private String taskNo;
    private Long orgId;
    private Long callId;
    private Long recordId;
    private String channel;
    private String taskType;
    private String title;
    private String description;
    private String priority;
    private LocalDateTime dueAt;
    private Long assigneeId;
    private String assigneeName;
    private String status;
    private String approvalOpinion;
    private String resolution;
    private String customerFeedback;
    private Integer satisfaction;
    private Integer version;

    /** 发起人标识，仅用于前端显示与按钮控制，不参与持久化。 */
    @TableField(exist = false)
    @JsonProperty("requesterId")
    private Long requesterId;
}
