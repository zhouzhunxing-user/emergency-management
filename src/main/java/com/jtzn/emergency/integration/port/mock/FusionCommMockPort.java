package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.FusionCommPort;
import org.springframework.stereotype.Service;

/**
 * 融合通信的模拟实现：未接入，录音回放与强插强拆不可用。
 */
@Service
public class FusionCommMockPort implements FusionCommPort {

    private static final String NOT_CONNECTED = "融合通信服务尚未接入";

    @Override
    public PortResult subscribeCalls() {
        return new PortResult("NOT_CONNECTED", NOT_CONNECTED);
    }

    @Override
    public PortResult recordingUrl(Long callId) {
        return new PortResult("NOT_CONNECTED", NOT_CONNECTED);
    }

    @Override
    public PortResult bargeIn(Long callId) {
        return new PortResult("NOT_CONNECTED", NOT_CONNECTED);
    }
}
