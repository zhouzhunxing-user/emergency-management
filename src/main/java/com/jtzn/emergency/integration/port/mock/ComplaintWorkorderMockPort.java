package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.ComplaintWorkorderPort;
import com.jtzn.emergency.integration.service.IntegrationOutboundLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 客服工单系统的模拟实现。
 * <p>
 * MOCK 模式生成回写内容并记出站审计（明确标注模拟），LIVE 模式未接真实 96122 时直接报错。
 */
@Service
@RequiredArgsConstructor
public class ComplaintWorkorderMockPort implements ComplaintWorkorderPort {

    private static final String LIVE_NOT_READY = "客服工单系统尚未完成真实接入，请先切换为模拟模式";

    private final IntegrationProperties properties;
    private final IntegrationOutboundLogService outboundLogService;

    @Override
    public PortResult pushFeedback(DutyComplaint ticket) {
        if (properties.isLive(ExternalCapability.COMPLAINT_WORKORDER)) {
            throw new ServiceException(LIVE_NOT_READY);
        }
        String orderNo = StringUtils.hasText(ticket.getSourceOrderNo())
                ? ticket.getSourceOrderNo() : ticket.getComplaintNo();
        String feedback = StringUtils.hasText(ticket.getPublicFeedback())
                ? ticket.getPublicFeedback() : "工单已办结";
        String content = "工单 " + orderNo + " 回写状态：" + ticket.getStatus() + "；对外反馈：" + feedback;
        PortResult result = PortResult.simulated("回写内容已生成，未真正推送到 96122 客服系统");
        outboundLogService.record(ExternalCapability.COMPLAINT_WORKORDER, "COMPLAINT_FEEDBACK",
                ticket.getComplaintId(), orderNo, content, result);
        return result;
    }
}
