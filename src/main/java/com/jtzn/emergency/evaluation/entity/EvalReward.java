package com.jtzn.emergency.evaluation.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 评估奖励建议与责任认定建议。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_reward")
public class EvalReward extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long rewardId;
    private Long taskId;
    private Long eventId;
    private Long orgId;
    /** REWARD/DUTY */
    private String kind;
    /** UNIT/PERSON */
    private String targetType;
    /** 关联机构/部门/人员ID（手工录入为NULL） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long targetId;
    private String targetName;
    private String deed;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String basis;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String measure;
    /** PENDING/CONFIRMED/ADJUSTED/REVOKED */
    private String status;
    private Long reviewedBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime reviewedAt;
}
