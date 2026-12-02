package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.DispatchPushPort;
import com.jtzn.emergency.integration.service.IntegrationOutboundLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 协同指挥调度推送的模拟实现：回执明确标注模拟，不再伪造“已接收”。
 */
@Service
@RequiredArgsConstructor
public class DispatchPushMockPort implements DispatchPushPort {

    private final IntegrationProperties properties;
    private final IntegrationOutboundLogService outboundLogService;

    @Override
    public PortResult push(Long disposalId, Map<String, Object> payload) {
        ExternalCapability capability = ExternalCapability.DISPATCH_PUSH;
        if (properties.isLive(capability)) {
            throw new ServiceException("协同指挥调度尚未接入，不能使用 LIVE 模式");
        }
        int tasks = number(payload.get("taskCount"));
        int nodes = number(payload.get("nodeCount"));
        String message = "模拟推送：任务 %d 项、流程节点 %d 个；协同指挥调度尚未接入，未真正送达"
                .formatted(tasks, nodes);
        PortResult result = PortResult.simulated(message);
        outboundLogService.record(capability, "PLAN_DISPOSAL", disposalId, "协同指挥调度",
                "任务 " + tasks + " 项，流程节点 " + nodes + " 个", result);
        return result;
    }

    private int number(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }
}
