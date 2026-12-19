package com.jtzn.emergency.resource.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 物资跨机构调拨审批生命周期回调：将统一审批引擎终态回写到 emg_resource_transfer。
 */
@Component
@RequiredArgsConstructor
public class StockTransferApprovalCallback implements ApprovalLifecycleCallback {

    private final ResourceMaterialService materialService;

    @Override
    public String bizType() {
        return "STOCK_TRANSFER";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockTransferApprovalDecision(orgId, bizId, "APPROVE", operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockTransferApprovalDecision(orgId, bizId, "REJECT", operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockTransferApprovalDecision(orgId, bizId, "WITHDRAW", operatorName, remark);
    }
}
