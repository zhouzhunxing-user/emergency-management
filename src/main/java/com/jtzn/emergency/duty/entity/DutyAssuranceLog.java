package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 保障任务流转日志。
 */
@TableName("emg_duty_assurance_log")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyAssuranceLog extends BaseEntity {

    /** 日志ID */
    @TableId(type = IdType.AUTO)
    private Long logId;

    /** 机构ID */
    private Long orgId;

    /** 任务ID */
    private Long taskId;

    /** 动作 */
    private String action;

    /** 操作人ID */
    private Long actorId;

    /** 操作人姓名 */
    private String actorName;

    /** 说明 */
    private String remark;

    /** 原状态 */
    private String fromStatus;

    /** 新状态 */
    private String toStatus;
}
