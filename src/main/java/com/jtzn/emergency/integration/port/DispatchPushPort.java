package com.jtzn.emergency.integration.port;

import com.jtzn.emergency.integration.pojo.PortResult;

import java.util.Map;

/**
 * 协同指挥调度推送端口。
 */
public interface DispatchPushPort {

    /**
     * 推送处置方案。
     *
     * @param disposalId 方案ID
     * @param payload    推送内容
     * @return 回执结果
     */
    PortResult push(Long disposalId, Map<String, Object> payload);
}
