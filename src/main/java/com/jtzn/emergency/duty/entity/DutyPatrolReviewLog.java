package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 巡查任务审批历史。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_patrol_review_log")
public class DutyPatrolReviewLog extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long logId;
    private Long taskId;
    private Long orgId;
    private String action;
    private String actorName;
    private String remark;
}
