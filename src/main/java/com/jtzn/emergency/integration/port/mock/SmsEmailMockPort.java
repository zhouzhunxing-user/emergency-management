package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.SmsEmailPort;
import com.jtzn.emergency.integration.service.IntegrationOutboundLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 短信、邮件、企业微信发送的模拟实现：只写出站日志，如实返回 SIMULATED。
 */
@Service
@RequiredArgsConstructor
public class SmsEmailMockPort implements SmsEmailPort {

    private final IntegrationProperties properties;
    private final IntegrationOutboundLogService outboundLogService;

    @Override
    public PortResult send(String channel, List<String> receivers, String title, String content) {
        ExternalCapability capability = ExternalCapability.SMS_EMAIL;
        if (properties.isLive(capability)) {
            throw new ServiceException("短信邮件服务尚未接入，不能使用 LIVE 模式");
        }
        PortResult result = PortResult.simulated("模拟发送 " + channel + " 消息，业务中台尚未接入");
        outboundLogService.record(capability, "NOTICE", null,
                receivers == null ? "" : String.join("、", receivers),
                title + "：" + (content == null ? "" : content), result);
        return result;
    }
}
