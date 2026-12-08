package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.jtzn.emergency.duty.entity.DutyVoiceAction;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceParticipant;
import lombok.Data;

import java.util.List;

/**
 * 语音详情：通话、参会人、录音模式、转写摘要与指令时间线。
 */
@Data
public class DutyVoiceDetailVO {

    /** 通话信息 */
    private DutyCallVO call;

    /** 参会人 */
    private List<VoiceParticipant> participants;

    /** 录音模式 SIMULATED/LIVE/NONE */
    private String recordingMode;

    /** 录音地址 */
    private String recordingUrl;

    /** 转写文本 */
    private String transcriptText;

    /** 智能摘要 */
    private String aiSummary;

    /** 指令时间线 */
    private List<DutyVoiceAction> actions;
}
