package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.FusionCommPort;
import com.jtzn.emergency.integration.service.IntegrationOutboundLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 融合通信的模拟实现。
 * <p>
 * MOCK 模式下按真实指令生成可演示结果并写出站审计（明确标记为模拟）；
 * LIVE 模式尚未接真实网关时直接报错，绝不把模拟结果伪装成真实通话。
 */
@Service
@RequiredArgsConstructor
public class FusionCommMockPort implements FusionCommPort {

    private static final String LIVE_NOT_READY = "融合通信外部网关尚未完成接入配置";

    private final IntegrationProperties properties;
    private final IntegrationOutboundLogService outboundLogService;

    @Override
    public PortResult subscribeCalls() {
        return invoke("VOICE_SUBSCRIBE", null, null, "订阅通话事件", "通话事件订阅已生效");
    }

    @Override
    public PortResult dial(Long callId, String number, String targetName) {
        return invoke("VOICE_DIAL", callId, number,
                "外呼 " + targetName + "（" + number + "）", "外呼任务已建立");
    }

    @Override
    public PortResult answer(Long callId) {
        return invoke("VOICE_ANSWER", callId, null, "接听来电 " + callId, "来电已接听");
    }

    @Override
    public PortResult hangup(Long callId) {
        return invoke("VOICE_HANGUP", callId, null, "挂断通话 " + callId, "通话已挂断");
    }

    @Override
    public PortResult monitor(Long callId, String operatorName) {
        return invoke("VOICE_MONITOR", callId, null,
                operatorName + " 监听通话 " + callId, "监听已建立，原通话保持");
    }

    @Override
    public PortResult bargeIn(Long callId, String operatorName) {
        return invoke("VOICE_BARGE_IN", callId, null,
                operatorName + " 强插通话 " + callId, "强插已建立，原通话保持");
    }

    @Override
    public PortResult forceDisconnect(Long callId, String operatorName, String reason) {
        return invoke("VOICE_FORCE_DISCONNECT", callId, null,
                operatorName + " 强拆通话 " + callId + "，原因：" + reason, "已执行强拆，通话已结束");
    }

    @Override
    public PortResult createConference(Long callId, List<String> targets) {
        int count = targets == null ? 0 : targets.size();
        return invoke("VOICE_CONFERENCE", callId, join(targets),
                "发起多方会议，参会 " + count + " 人", "电话会议已建立");
    }

    @Override
    public PortResult groupCall(Long callId, List<String> targets, String announcement) {
        int count = targets == null ? 0 : targets.size();
        return invoke("VOICE_GROUP_CALL", callId, join(targets),
                "电话群呼 " + count + " 人，播报：" + announcement, "电话群呼已发起");
    }

    @Override
    public PortResult recordingUrl(Long callId) {
        return invoke("VOICE_RECORDING", callId, null,
                "查询录音地址 " + callId, "sim://recording/" + callId);
    }

    private PortResult invoke(String bizType, Long callId, String receivers, String content, String message) {
        if (properties.isLive(ExternalCapability.FUSION_COMM)) {
            throw new ServiceException(LIVE_NOT_READY);
        }
        PortResult result = PortResult.simulated(message);
        outboundLogService.record(ExternalCapability.FUSION_COMM, bizType, callId, receivers, content, result);
        return result;
    }

    private String join(List<String> targets) {
        return targets == null ? null : String.join(",", targets);
    }
}
