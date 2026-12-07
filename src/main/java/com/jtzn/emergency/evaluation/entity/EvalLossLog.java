package com.jtzn.emergency.evaluation.entity;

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
 * 处置成本与灾害损失的操作日志：保存、核定、撤销均留痕，操作说明不再静默丢弃。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_loss_log")
public class EvalLossLog extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long logId;
    private Long taskId;
    private Long orgId;
    /** COST/LOSS */
    private String bizType;
    /** SAVE/CONFIRM/REVOKE */
    private String action;
    private String statusFrom;
    private String statusTo;
    private String note;
    private String operator;
    private Long operatorId;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime logTime;
}
