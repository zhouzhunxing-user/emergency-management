package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 通信来电响应
 */
@Data
public class DutyCallVO {

    /** 来电ID */
    private Long callId;

    /** 渠道：VOICE/CUSTOMER */
    private String channel;

    /** 所属班次ID */
    private Long shiftId;

    /** 所属班次日期（跨天夜班凌晨归前一日） */
    private LocalDate shiftDate;

    /** 班次名称快照 */
    private String shiftName;

    /** 呼入时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime callTime;

    /** 来电号码或工单号 */
    private String contactNumber;

    /** 来电方 */
    private String callerName;

    /** 受理人ID */
    private Long receiverId;

    /** 受理人姓名 */
    private String receiverName;

    /** 通话摘要 */
    private String callSummary;

    /** 通话时长（秒） */
    private Integer durationSeconds;

    /** 客服工单号 */
    private String workOrderNo;

    /** WAITING/REGISTERED */
    private String callStatus;

    /** 已生成的台账记录ID */
    private Long recordId;

    /** 台账编号 */
    private String recordNo;

    /** 台账状态 */
    private String recordStatus;
    private Long orgId;
    private String intakeMode;
    private String eventCategory;

    /** 通话类型 INBOUND/OUTBOUND/CONFERENCE/GROUP_CALL */
    private String callDirection;

    /** 语音状态 RINGING/ACTIVE/ENDED */
    private String voiceState;

    /** 录音标识或模拟地址 */
    private String recordingRef;

    /** 语音智能摘要 */
    private String aiSummary;

    /** 参会人数 */
    private Integer participantCount;

    /** 接听时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime answeredAt;

    /** 挂断时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime endedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime updateTime;
}
