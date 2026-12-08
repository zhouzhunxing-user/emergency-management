package com.jtzn.emergency.duty.pojo.response.dutyRecord;

/**
 * 通信受理页使用的融合通信/语音识别/客服工单接入模式。
 *
 * @param fusionCommMode   融合通信 MOCK/LIVE
 * @param fusionCommStatus 融合通信状态
 * @param asrMode          语音识别 MOCK/LIVE
 * @param complaintMode    客服工单 MOCK/LIVE
 * @param complaintStatus  客服工单状态
 */
public record VoiceIntegrationModeVO(String fusionCommMode, String fusionCommStatus,
                                     String asrMode, String complaintMode, String complaintStatus) {
}
