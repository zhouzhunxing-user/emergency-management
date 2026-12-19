package com.jtzn.emergency.visualization.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 应急评估报告审核生命周期回调：将统一审批引擎终态回写到 emg_report。
 */
@Component
@RequiredArgsConstructor
public class EvalReportApprovalCallback implements ApprovalLifecycleCallback {

    private final ReportService reportService;

    @Override
    public String bizType() {
        return "EVAL_REPORT";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        reportService.onApprovalDecision(orgId, bizId, "APPROVE", operatorId, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        reportService.onApprovalDecision(orgId, bizId, "REJECT", operatorId, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        reportService.onApprovalDecision(orgId, bizId, "WITHDRAW", operatorId, remark);
    }
}
