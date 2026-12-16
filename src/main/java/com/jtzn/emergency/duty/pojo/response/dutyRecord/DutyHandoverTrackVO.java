package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 交接事项跟踪响应：交接快照与台账当前状态并存。
 */
@Data
public class DutyHandoverTrackVO {

    /** 交接项ID */
    private Long itemId;

    /** 交接单ID */
    private Long handoverId;

    /** 交接单号 */
    private String handoverNo;

    /** 交接日期 */
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate handoverDate;

    /** 班次名称 */
    private String shiftName;

    /** 交接单签字时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime confirmedAt;

    /** 台账记录ID，手工补充为空 */
    private Long recordId;

    /** 关联业务主键：待巡查任务/来电/保障任务/转接任务/收发文ID */
    private Long sourceRefId;

    /** 事项编号快照 */
    private String recordNo;

    /** 事项标题快照 */
    private String recordTitle;

    /** 来源快照 */
    private String source;

    /** 记录人快照 */
    private String ownerName;

    /** 责任人快照 */
    private String assigneeName;

    /** 接班指派人 */
    private String assignedToName;

    /** 分组：UNCLOSED/FOCUS */
    private String itemGroup;

    /** 是否手工补充 */
    private Boolean manualFlag;

    /** 交接时状态快照 */
    private String snapshotStatus;

    /** 台账当前状态 */
    private String currentStatus;

    /** 台账当前复核状态 */
    private String currentReviewStatus;

    /** 台账当前责任人 */
    private String currentAssigneeName;

    /** 整改期限 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime correctionDeadline;

    /** 发生时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime happenTime;

    /** 是否已闭环 */
    private boolean closed;

    /** 是否逾期未闭环 */
    private boolean overdue;
}
