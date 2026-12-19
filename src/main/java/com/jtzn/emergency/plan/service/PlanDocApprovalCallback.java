package com.jtzn.emergency.plan.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 应急预案审批生命周期回调：将统一审批引擎结果回写到 emg_plan_doc。
 */
@Component
@RequiredArgsConstructor
public class PlanDocApprovalCallback implements ApprovalLifecycleCallback {

    private final PlanDocService planDocService;

    @Override
    public String bizType() {
        return "PLAN_DOC";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        planDocService.onApprovalDecision(orgId, bizId, "APPROVE", operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        planDocService.onApprovalDecision(orgId, bizId, "REJECT", operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        planDocService.onApprovalDecision(orgId, bizId, "WITHDRAW", operatorName, remark);
    }
}
