package com.jtzn.emergency.integration.port.mock;

import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.LogisticsFinancePort;
import com.jtzn.emergency.integration.service.IntegrationOutboundLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 物流/财务端口的模拟实现：写一条 SIMULATED 出站日志即返回，绝不影响库存与调拨主流程。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LogisticsFinanceMockPort implements LogisticsFinancePort {

    private final IntegrationProperties properties;
    private final IntegrationOutboundLogService outboundLogService;

    @Override
    public PortResult syncTransfer(TransferSyncCommand command) {
        ExternalCapability capability = ExternalCapability.LOGISTICS_FINANCE;
        if (command == null) {
            return PortResult.failed("调拨同步参数为空");
        }
        // 即便未来配置成 LIVE，本 Mock 也只如实返回模拟结果，不伪装成真实同步
        boolean live = properties.isLive(capability);
        PortResult result = PortResult.simulated(live
                ? "物流/财务平台尚未接入，LIVE 模式下仍为模拟同步"
                : "模拟同步调拨出库到物流/财务平台，外部系统尚未接入");
        String content = "调拨单 " + command.transferNo() + "：" + command.materialName() + " "
                + (command.quantity() == null ? "0" : command.quantity().stripTrailingZeros().toPlainString())
                + (command.unit() == null ? "" : command.unit())
                + "，调出 " + command.fromOrgName() + " → 调入 " + command.toOrgName();
        outboundLogService.record(capability, "RESOURCE_TRANSFER", command.transferId(),
                command.toOrgName(), content, result, command.orgId());
        log.info("物流财务模拟同步：transferNo={}，result={}", command.transferNo(), result.result());
        return result;
    }

    @Override
    public PortResult syncCost(CostSyncCommand command) {
        ExternalCapability capability = ExternalCapability.LOGISTICS_FINANCE;
        if (command == null) {
            return PortResult.failed("成本同步参数为空");
        }
        PortResult result = PortResult.simulated("模拟同步成本到财务平台，外部系统尚未接入");
        String content = "成本填报 " + (command.bizNo() == null ? "" : command.bizNo())
                + "：" + (command.category() == null ? "其他" : command.category())
                + " " + (command.amount() == null ? "0" : command.amount().toPlainString()) + " 元";
        outboundLogService.record(capability, command.bizType(), command.bizId(), null, content, result,
                command.orgId());
        return result;
    }
}
