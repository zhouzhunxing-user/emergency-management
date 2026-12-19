package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 收发文审批生命周期回调：将统一审批引擎结果回写到 emg_duty_document。
 */
@Component
@RequiredArgsConstructor
public class DutyDocumentApprovalCallback implements ApprovalLifecycleCallback {

    private final DutyDocumentService documentService;

    @Override
    public String bizType() {
        return "DUTY_DOCUMENT";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        documentService.onApprovalApproved(orgId, bizId, operatorId, operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        documentService.onApprovalRejected(orgId, bizId, operatorId, operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        documentService.onApprovalWithdrawn(orgId, bizId, operatorId, operatorName, remark);
    }
}
