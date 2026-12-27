package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.mapper.DutyTransferTaskMapper;
import com.jtzn.emergency.duty.service.DutyTransferService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 值班转办交办（DUTY_TRANSFER）统一审批引擎回调。
 */
@Component
@RequiredArgsConstructor
public class DutyTransferApprovalCallback implements ApprovalLifecycleCallback {

    private final DutyTransferService transferService;
    private final DutyTransferTaskMapper taskMapper;

    @Override
    public String bizType() {
        return "DUTY_TRANSFER";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        transferService.onApprovalDecision(orgId, bizId, "APPROVE", operatorId,
                remark == null ? "审批通过" : remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        transferService.onApprovalDecision(orgId, bizId, "RETURN", operatorId,
                remark == null ? "审批退回" : remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        transferService.onApprovalDecision(orgId, bizId, "CANCEL", operatorId,
                remark == null ? "撤回申请" : remark);
    }

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        DutyTransferTask task = taskMapper.selectById(bizId);
        if (task == null) {
            return List.of();
        }
        return List.of(
                SummaryField.of("转办类型", task.getTaskType() == null ? "—" : task.getTaskType()),
                SummaryField.of("优先级", task.getPriority() == null ? "—" : task.getPriority()),
                SummaryField.of("承办人", task.getAssigneeName() == null ? "—" : task.getAssigneeName()),
                SummaryField.of("截止时间", task.getDueAt() == null ? "—" : task.getDueAt().toString().replace('T', ' '))
        );
    }
}
