package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 通信受理来电，对应表 emg_duty_call
 */
@TableName("emg_duty_call")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyCall extends BaseEntity {

    /** 来电ID */
    @TableId(type = IdType.AUTO)
    private Long callId;

    /** 所属机构ID */
    private Long orgId;

    /** 所属班次ID */
    private Long shiftId;

    /** 所属班次日期（跨天夜班凌晨归前一日） */
    private LocalDate shiftDate;

    /** 班次名称快照 */
    private String shiftName;

    /** 受理渠道：VOICE/CUSTOMER */
    private String channel;

    /** 呼入时间 */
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

    private String intakeMode;
    private String eventCategory;

    /** 来源记录稳定ID（外部网关/工单去重键，V46 列） */
    private String sourceRecordId;

    /** 通话类型 INBOUND/OUTBOUND/CONFERENCE/GROUP_CALL */
    private String callDirection;

    /** 语音状态 RINGING/ACTIVE/ENDED */
    private String voiceState;

    /** 录音文件标识或地址 */
    private String recordingRef;

    /** 语音转写文本 */
    private String transcriptText;

    /** 语音智能摘要 */
    private String aiSummary;

    /** 参会人/群呼对象清单 JSON */
    private String participantsJson;

    /** 接听时间 */
    private LocalDateTime answeredAt;

    /** 挂断时间 */
    private LocalDateTime endedAt;
}
