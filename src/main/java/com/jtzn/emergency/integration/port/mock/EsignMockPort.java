package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.EsignPort;
import com.jtzn.emergency.integration.service.IntegrationOutboundLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 电子签章的模拟实现。
 */
@Service
@RequiredArgsConstructor
public class EsignMockPort implements EsignPort {

    private final IntegrationProperties properties;
    private final IntegrationOutboundLogService outboundLogService;

    @Override
    public PortResult sign(String docRef, Long userId) {
        ExternalCapability capability = ExternalCapability.E_SIGN;
        if (properties.isLive(capability)) {
            throw new ServiceException("电子签章服务尚未接入，不能使用 LIVE 模式");
        }
        PortResult result = PortResult.simulated("模拟签署，电子签章服务尚未接入");
        outboundLogService.record(capability, "ESIGN", userId, null, "签署文件 " + docRef, result);
        return result;
    }
}
