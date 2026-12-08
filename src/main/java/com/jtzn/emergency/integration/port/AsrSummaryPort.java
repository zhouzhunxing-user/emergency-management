package com.jtzn.emergency.integration.port;

import com.jtzn.emergency.integration.pojo.PortResult;

/**
 * 语音识别与内容摘要端口，由 AI 中台提供。
 */
public interface AsrSummaryPort {

    /**
     * 语音转写与归纳结果。
     *
     * @param transcript 转写文本
     * @param summary    智能摘要
     * @param portResult 端口调用结果
     */
    record AsrResult(String transcript, String summary, PortResult portResult) {
    }

    /**
     * 语音转写。
     *
     * @param audioRef 音频引用
     * @return 转写文本，未接入时为空
     */
    String transcribe(String audioRef);

    /**
     * 内容摘要。
     *
     * @param text 原文
     * @return 摘要，未接入时为空
     */
    String summarize(String text);

    /**
     * 按通话上下文转写并归纳，供语音调度台使用。
     *
     * @param callId        通话ID
     * @param audioRef      录音引用
     * @param callerName    来电人
     * @param contactNumber 来电号码
     * @param hint          通话摘要/事由
     * @return 转写与摘要结果
     */
    AsrResult transcribeAndSummarize(Long callId, String audioRef, String callerName,
                                     String contactNumber, String hint);
}
