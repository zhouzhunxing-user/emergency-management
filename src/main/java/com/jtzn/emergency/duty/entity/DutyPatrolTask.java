package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.LocalDate;

/**
 * 日常巡查任务，对应表 emg_duty_patrol_task
 */
@TableName("emg_duty_patrol_task")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyPatrolTask extends BaseEntity {

    /** 巡查任务ID */
    @TableId(type = IdType.AUTO)
    private Long taskId;

    /** 所属机构ID */
    private Long orgId;

    /** 所属班次ID */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private Long shiftId;

    /** 所属班次日期（跨天夜班凌晨归前一日） */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private LocalDate shiftDate;

    /** 班次名称快照 */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String shiftName;

    /** 巡查点位 */
    private String pointName;

    /** 关联标准巡查点位ID */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private Long pointId;

    /** 巡查内容 */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String patrolItem;

    /** 计划时间 */
    private LocalDateTime planTime;

    /** 责任人ID */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private Long ownerId;

    /** 责任人姓名快照 */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String ownerName;

    /** TODO/RECTIFYING/ACCEPTED */
    private String taskStatus;

    /** 优先级 LOW/NORMAL/HIGH/URGENT */
    private String priority;

    /** 问题类别：EQUIPMENT/ROAD */
    private String issueType;

    /** 发现问题 */
    private String issueDesc;

    /** 整改时限 */
    private LocalDateTime deadline;

    /** 已生成的台账记录ID */
    private Long recordId;

    /** 验收时间 */
    private LocalDateTime acceptedAt;
    /** 来源计划、计划日期与标准快照。 */
    private Long planId;
    private LocalDate occurrenceDate;
    private String planName;
    private String checklist;

    /** 视频点位与任务审批快照。 */
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String cameraCode;
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String cameraName;
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String videoSource;
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private String playbackPath;
    private String videoQuality;
    private String planReviewStatus;
    private String planReviewName;
    private String planReviewRemark;
    private Long planReviewBy;
    private LocalDateTime planReviewAt;

    /** 巡查结果的提交信息。 */
    private String executionNote;
    private LocalDateTime executedAt;
    private Long executedBy;
    private String executorName;
}
