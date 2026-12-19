package com.jtzn.emergency.resource.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 物资库存盘点单审批生命周期回调：将统一审批引擎终态回写到 emg_resource_stock_check 并执行差值调账。
 */
@Component
@RequiredArgsConstructor
public class StockCheckApprovalCallback implements ApprovalLifecycleCallback {

    private final ResourceMaterialService materialService;

    @Override
    public String bizType() {
        return "STOCK_CHECK";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockCheckApprovalDecision(orgId, bizId, "APPROVE", operatorId, operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockCheckApprovalDecision(orgId, bizId, "REJECT", operatorId, operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockCheckApprovalDecision(orgId, bizId, "WITHDRAW", operatorId, operatorName, remark);
    }
}
