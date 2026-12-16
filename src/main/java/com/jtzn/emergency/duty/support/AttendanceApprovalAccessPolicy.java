package com.jtzn.emergency.duty.support;

import com.jtzn.emergency.common.approval.ApprovalAccessPolicy;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.mapper.DutyAttendanceApplicationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 考勤申请审批历史访问策略：普通申请人只能查看本人且在当前机构可读范围内的申请记录。
 */
@Component
@RequiredArgsConstructor
public class AttendanceApprovalAccessPolicy implements ApprovalAccessPolicy {

    private static final String BIZ_TYPE = "ATTENDANCE_APP";

    private final DutyAttendanceApplicationMapper applicationMapper;

    @Override
    public boolean supports(String bizType) {
        return BIZ_TYPE.equals(bizType);
    }

    @Override
    public boolean canView(Long bizId, BizScope bizScope) {
        if (bizId == null || bizScope == null) {
            return false;
        }
        DutyAttendanceApplication application = applicationMapper.selectById(bizId);
        if (application == null) {
            return false;
        }
        return Objects.equals(application.getApplicantId(), bizScope.userId())
                && bizScope.readableOrgIds().contains(application.getOrgId());
    }
}
