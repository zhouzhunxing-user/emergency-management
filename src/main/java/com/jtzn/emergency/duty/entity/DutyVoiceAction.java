package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 语音调度控制与审计流水，对应表 emg_duty_voice_action
 */
@TableName("emg_duty_voice_action")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyVoiceAction extends BaseEntity {

    /** 指令ID */
    @TableId(type = IdType.AUTO)
    private Long actionId;

    /** 所属机构ID */
    private Long orgId;

    /** 关联通话ID */
    private Long callId;

    /** DIAL/ANSWER/HANGUP/MONITOR/BARGE_IN/FORCE_DISCONNECT/CONFERENCE/GROUP_CALL/ASR_TRANSCRIBE */
    private String actionType;

    /** 操作人ID */
    private Long operatorId;

    /** 操作人姓名 */
    private String operatorName;

    /** 目标号码/参会人摘要 */
    private String targetInfo;

    /** SIMULATED/LIVE */
    private String dispatchMode;

    /** SUCCESS/FAILED */
    private String resultStatus;

    /** 调度说明或原因 */
    private String remark;
}
