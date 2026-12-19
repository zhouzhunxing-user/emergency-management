package com.jtzn.emergency.resource.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 物资出入库单审批生命周期回调：将统一审批引擎终态回写到 emg_resource_stock_move 并执行库存变动。
 */
@Component
@RequiredArgsConstructor
public class StockMoveApprovalCallback implements ApprovalLifecycleCallback {

    private final ResourceMaterialService materialService;

    @Override
    public String bizType() {
        return "STOCK_MOVE";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockMoveApprovalDecision(orgId, bizId, "APPROVE", operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockMoveApprovalDecision(orgId, bizId, "REJECT", operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockMoveApprovalDecision(orgId, bizId, "WITHDRAW", operatorName, remark);
    }
}
