package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.CrossProvinceSharePort;
import com.jtzn.emergency.integration.service.IntegrationOutboundLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 跨省应急资源共享的模拟实现。
 */
@Service
@RequiredArgsConstructor
public class CrossProvinceSharePortMock implements CrossProvinceSharePort {

    private final IntegrationProperties properties;
    private final IntegrationOutboundLogService outboundLogService;

    @Override
    public PortResult push(Long recordId) {
        ExternalCapability capability = ExternalCapability.CROSS_PROVINCE_SHARE;
        if (properties.isLive(capability)) {
            throw new ServiceException("跨省应急资源共享尚未接入，不能使用 LIVE 模式");
        }
        PortResult result = PortResult.simulated("模拟推送跨省共享记录，数据中台尚未接入");
        outboundLogService.record(capability, "RESOURCE_SHARE", recordId, "邻省",
                "跨省共享记录 #" + recordId, result);
        return result;
    }
}
