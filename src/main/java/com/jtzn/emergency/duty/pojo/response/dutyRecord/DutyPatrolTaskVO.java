package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 日常巡查任务响应
 */
@Data
public class DutyPatrolTaskVO {

    /** 巡查任务ID */
    private Long taskId;

    /** 巡查点位 */
    private String pointName;

    /** 关联标准巡查点位ID */
    private Long pointId;

    /** 所属班次ID */
    private Long shiftId;

    /** 所属班次日期（跨天夜班凌晨归前一日） */
    private LocalDate shiftDate;

    /** 班次名称快照 */
    private String shiftName;

    /** 巡查内容 */
    private String patrolItem;

    /** 计划时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime planTime;

    /** 责任人ID */
    private Long ownerId;

    /** 责任人姓名 */
    private String ownerName;

    /** TODO/RECTIFYING/PENDING_REVIEW/RETURNED/ACCEPTED/UNAVAILABLE */
    private String taskStatus;

    /** 优先级 LOW/NORMAL/HIGH/URGENT */
    private String priority;

    /** 问题类别 */
    private String issueType;

    /** 发现问题 */
    private String issueDesc;

    /** 整改时限 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime deadline;

    /** 已生成的台账记录ID */
    private Long recordId;

    /** 台账编号 */
    private String recordNo;

    /** 台账状态 */
    private String recordStatus;

    /** 当前台账中的整改责任人 */
    private String rectificationAssigneeName;

    /** 验收时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime acceptedAt;
    private Long orgId;
    private String planName;
    private java.util.List<String> checklist;
    private String executionNote;
    private String executorName;
    /** 视频点位与任务审批快照。 */
    private String cameraCode;
    private String cameraName;
    private String videoSource;
    private String playbackPath;
    private String videoQuality;
    private String planReviewStatus;
    private String planReviewName;
    private String planReviewRemark;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime planReviewAt;
    private boolean executable;
    private boolean reviewable;
    /** 点位摄像机离线或不可用，正常办结需人工核验 */
    private boolean cameraOffline;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime executedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime updateTime;
}
