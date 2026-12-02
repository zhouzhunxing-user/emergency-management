package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.integration.port.AsrSummaryPort;
import org.springframework.stereotype.Service;

/**
 * 语音识别与摘要的模拟实现：未接入时返回空，不伪造转写结果。
 */
@Service
public class AsrSummaryMockPort implements AsrSummaryPort {

    @Override
    public String transcribe(String audioRef) {
        return null;
    }

    @Override
    public String summarize(String text) {
        return null;
    }
}
