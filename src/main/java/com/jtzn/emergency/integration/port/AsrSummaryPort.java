package com.jtzn.emergency.integration.port;

/**
 * 语音识别与内容摘要端口，由 AI 中台提供。
 */
public interface AsrSummaryPort {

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
}
