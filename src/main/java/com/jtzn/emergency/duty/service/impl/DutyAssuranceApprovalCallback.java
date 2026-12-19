package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 保障任务验收审批生命周期回调：将统一审批引擎结果回写到 emg_duty_assurance_task。
 */
@Component
@RequiredArgsConstructor
public class DutyAssuranceApprovalCallback implements ApprovalLifecycleCallback {

    private final DutyAssuranceServiceImpl assuranceService;

    @Override
    public String bizType() {
        return "ASSURANCE_TASK";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        assuranceService.onApprovalApproved(orgId, bizId, operatorId, operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        assuranceService.onApprovalRejected(orgId, bizId, operatorId, operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        assuranceService.onApprovalWithdrawn(orgId, bizId, operatorId, operatorName, remark);
    }
}
