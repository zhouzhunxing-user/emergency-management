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
 * 奖励与责任建议的变更日志。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_reward_log")
public class EvalRewardLog extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long logId;
    private Long rewardId;
    /** CREATE/EDIT/CONFIRM/ADJUST/REVOKE */
    private String action;
    private String statusFrom;
    private String statusTo;
    private String note;
    private String operator;
    private Long operatorId;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime logTime;
}
