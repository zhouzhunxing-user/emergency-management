package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 日常巡查审批生命周期回调：将统一审批引擎结果回写到 emg_duty_patrol_task。
 */
@Component
@RequiredArgsConstructor
public class DutyPatrolApprovalCallback implements ApprovalLifecycleCallback {

    private final DutyPatrolServiceImpl patrolService;

    @Override
    public String bizType() {
        return "PATROL_PLAN";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        patrolService.onApprovalDecision(orgId, bizId, "APPROVED", operatorId, operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        patrolService.onApprovalDecision(orgId, bizId, "RETURNED", operatorId, operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        patrolService.onApprovalDecision(orgId, bizId, "RETURNED", operatorId, operatorName, remark);
    }
}
