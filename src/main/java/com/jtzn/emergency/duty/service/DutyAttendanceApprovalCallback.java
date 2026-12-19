package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 考勤请假/加班/申诉审批生命周期回调：将统一审批引擎结果回写到 emg_duty_attendance_application。
 */
@Component
@RequiredArgsConstructor
public class DutyAttendanceApprovalCallback implements ApprovalLifecycleCallback {

    private final DutyAttendanceApplicationService attendanceApplicationService;

    @Override
    public String bizType() {
        return "ATTENDANCE_APP";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        attendanceApplicationService.onApprovalDecision(orgId, bizId, "APPROVE", operatorId, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        attendanceApplicationService.onApprovalDecision(orgId, bizId, "REJECT", operatorId, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        attendanceApplicationService.onApprovalDecision(orgId, bizId, "WITHDRAW", operatorId, remark);
    }
}
