package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 保障任务，对应表 emg_duty_assurance_task。
 */
@TableName("emg_duty_assurance_task")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyAssuranceTask extends BaseEntity {

    /** 任务ID */
    @TableId(type = IdType.AUTO)
    private Long taskId;

    /** 机构ID */
    private Long orgId;

    /** 任务编号 */
    private String taskNo;

    /** 任务类别 */
    private String category;

    /** 任务标题 */
    private String title;

    /** 任务描述 */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String description;

    /** 优先级 LOW/NORMAL/HIGH/URGENT */
    private String priority;

    /** 承办人ID */
    private Long ownerId;

    /** 承办人姓名快照 */
    private String ownerName;

    /** 计划开始时间 */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private LocalDateTime startAt;

    /** 完成时限 */
    private LocalDateTime dueAt;

    /** 状态 ASSIGNED/IN_PROGRESS/PENDING_ACCEPT/RETURNED/COMPLETED/CANCELLED */
    private String status;

    /** 进度百分比 */
    private Integer progress;

    /** 最新进展说明 */
    private String progressNote;

    /** 完成时间 */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private LocalDateTime completedAt;

    /** 验收意见 */
    private String acceptRemark;

    /** 验收人 */
    private Long acceptedBy;

    /** 验收时间 */
    private LocalDateTime acceptedAt;
}
