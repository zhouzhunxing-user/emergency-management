package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceConferenceRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceControlRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceDialRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceGroupCallRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceSimulateInboundRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyCallVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyVoiceDetailVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.VoiceIntegrationModeVO;

import java.util.List;

/**
 * 融合语音调度台服务：呼入、外呼、会议、群呼、监听强插强拆与 AI 转写。
 */
public interface DutyVoiceService {

    /** 当前融合通信/语音识别/客服工单接入模式。 */
    VoiceIntegrationModeVO integrationMode();

    /** 当前可读范围内的实时通话。 */
    List<DutyCallVO> active();

    /** 模拟呼入，仅 MOCK 模式可用。 */
    DutyCallVO simulateInbound(VoiceSimulateInboundRequest request);

    /** 单人外呼。 */
    DutyCallVO dial(VoiceDialRequest request);

    /** 多人电话会议。 */
    DutyCallVO conference(VoiceConferenceRequest request);

    /** 电话群呼。 */
    DutyCallVO groupCall(VoiceGroupCallRequest request);

    /** 接听来电。 */
    DutyCallVO answer(Long callId);

    /** 挂断通话。 */
    DutyCallVO hangup(Long callId);

    /** 监听/强插/强拆。 */
    DutyCallVO control(Long callId, VoiceControlRequest request);

    /** AI 转写与摘要，返回最新详情。 */
    DutyVoiceDetailVO transcribe(Long callId);

    /** 语音详情。 */
    DutyVoiceDetailVO detail(Long callId);
}
