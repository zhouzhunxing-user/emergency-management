package com.jtzn.emergency.integration.port;

import com.jtzn.emergency.integration.pojo.PortResult;

import java.util.List;

/**
 * 融合通信端口：来电弹屏、录音回放、强插强拆、会议群呼等。
 * <p>
 * 未接真实网关时由模拟实现返回 {@link PortResult#simulated(String)} 并写出站审计，
 * 待硬件网关上线时仅替换实现类，调用方无需改动。
 */
public interface FusionCommPort {

    /**
     * 订阅通话事件。
     *
     * @return 调用结果
     */
    PortResult subscribeCalls();

    /**
     * 单呼外拨。
     *
     * @param callId     通话ID
     * @param number     被叫号码
     * @param targetName 被叫人
     * @return 调用结果
     */
    PortResult dial(Long callId, String number, String targetName);

    /**
     * 接听来电。
     *
     * @param callId 通话ID
     * @return 调用结果
     */
    PortResult answer(Long callId);

    /**
     * 挂断通话。
     *
     * @param callId 通话ID
     * @return 调用结果
     */
    PortResult hangup(Long callId);

    /**
     * 监听指导。
     *
     * @param callId       通话ID
     * @param operatorName 值班长姓名
     * @return 调用结果
     */
    PortResult monitor(Long callId, String operatorName);

    /**
     * 强插介入。
     *
     * @param callId       通话ID
     * @param operatorName 值班长姓名
     * @return 调用结果
     */
    PortResult bargeIn(Long callId, String operatorName);

    /**
     * 强拆通话。
     *
     * @param callId       通话ID
     * @param operatorName 值班长姓名
     * @param reason       强拆原因
     * @return 调用结果
     */
    PortResult forceDisconnect(Long callId, String operatorName, String reason);

    /**
     * 创建多人电话会议。
     *
     * @param callId  通话ID
     * @param targets 参会号码
     * @return 调用结果
     */
    PortResult createConference(Long callId, List<String> targets);

    /**
     * 发起电话群呼。
     *
     * @param callId       通话ID
     * @param targets      群呼号码
     * @param announcement 播报内容
     * @return 调用结果
     */
    PortResult groupCall(Long callId, List<String> targets, String announcement);

    /**
     * 取录音地址。
     *
     * @param callId 通话ID
     * @return 调用结果，成功时 message 为录音地址
     */
    PortResult recordingUrl(Long callId);
}
