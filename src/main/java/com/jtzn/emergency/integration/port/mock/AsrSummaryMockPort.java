package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.AsrSummaryPort;
import com.jtzn.emergency.integration.service.IntegrationOutboundLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 语音识别与摘要的模拟实现。
 * <p>
 * MOCK 模式生成带「【模拟演练转写】」前缀的结构化转写与归纳，并写出站审计；
 * LIVE 模式未接真实 AI 中台时直接报错，避免把模拟文本当成真实识别结果。
 */
@Service
@RequiredArgsConstructor
public class AsrSummaryMockPort implements AsrSummaryPort {

    private static final String LIVE_NOT_READY = "语音识别服务尚未完成真实接入，请先切换为模拟模式";
    private static final String TRANSCRIPT_PREFIX = "【模拟演练转写】";
    private static final String SUMMARY_PREFIX = "【模拟演练摘要】";

    private final IntegrationProperties properties;
    private final IntegrationOutboundLogService outboundLogService;

    @Override
    public String transcribe(String audioRef) {
        return transcribeAndSummarize(null, audioRef, null, null, null).transcript();
    }

    @Override
    public String summarize(String text) {
        return SUMMARY_PREFIX + abbreviate(StringUtils.hasText(text) ? text.strip() : "通话内容", 80);
    }

    @Override
    public AsrResult transcribeAndSummarize(Long callId, String audioRef, String callerName,
                                            String contactNumber, String hint) {
        if (properties.isLive(ExternalCapability.ASR_SUMMARY)) {
            throw new ServiceException(LIVE_NOT_READY);
        }
        String name = StringUtils.hasText(callerName) ? callerName.strip() : "来电人";
        String number = StringUtils.hasText(contactNumber) ? contactNumber.strip() : "未知号码";
        String topic = StringUtils.hasText(hint) ? hint.strip() : "咨询路网运行情况";
        String transcript = TRANSCRIPT_PREFIX
                + "值班员：您好，这里是应急指挥中心，请讲。"
                + name + "（" + number + "）：" + topic + "，请协助处置。"
                + "值班员：已记录您反馈的情况，正在核实并协调相关单位，请保持电话畅通。";
        String summary = SUMMARY_PREFIX + name + "就“" + abbreviate(topic, 60) + "”来电，已记录诉求待跟进。";
        PortResult result = PortResult.simulated("模拟转写与摘要已生成，未调用真实 AI 服务");
        outboundLogService.record(ExternalCapability.ASR_SUMMARY, "ASR_TRANSCRIBE", callId, number,
                "录音引用：" + (StringUtils.hasText(audioRef) ? audioRef : "无") + "；" + summary, result);
        return new AsrResult(transcript, summary, result);
    }

    private String abbreviate(String text, int maxLength) {
        return text.length() <= maxLength ? text : text.substring(0, maxLength) + "…";
    }
}
