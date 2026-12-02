package com.jtzn.emergency.integration.port;

import com.jtzn.emergency.integration.pojo.PortResult;

/**
 * 融合通信端口：来电弹屏、录音回放、强插强拆、会议群呼等。
 */
public interface FusionCommPort {

    /**
     * 订阅通话事件。
     *
     * @return 调用结果
     */
    PortResult subscribeCalls();

    /**
     * 取录音地址。
     *
     * @param callId 通话ID
     * @return 调用结果，成功时 message 为录音地址
     */
    PortResult recordingUrl(Long callId);

    /**
     * 强插或强拆。
     *
     * @param callId 通话ID
     * @return 调用结果
     */
    PortResult bargeIn(Long callId);
}
