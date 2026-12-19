package com.jtzn.emergency.resource.service;

import com.jtzn.emergency.common.approval.ApprovalAccessPolicy;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.resource.entity.ResourceTransfer;
import com.jtzn.emergency.resource.mapper.ResourceTransferMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 跨机构物资调拨审批访问策略：调拨审批实例归属调出机构，允许调入机构的相关人员查看审批进度与记录。
 */
@Component
@RequiredArgsConstructor
public class StockTransferApprovalAccessPolicy implements ApprovalAccessPolicy {

    private static final String BIZ_TYPE = "STOCK_TRANSFER";

    private final ResourceTransferMapper transferMapper;

    @Override
    public boolean supports(String bizType) {
        return BIZ_TYPE.equals(bizType);
    }

    @Override
    public boolean canView(Long bizId, BizScope bizScope) {
        if (bizId == null || bizScope == null) {
            return false;
        }
        ResourceTransfer transfer = transferMapper.selectById(bizId);
        if (transfer == null) {
            return false;
        }
        List<Long> readable = bizScope.readableOrgIds();
        return (transfer.getOrgId() != null && readable.contains(transfer.getOrgId()))
                || (transfer.getFromOrgId() != null && readable.contains(transfer.getFromOrgId()))
                || (transfer.getToOrgId() != null && readable.contains(transfer.getToOrgId()));
    }
}
