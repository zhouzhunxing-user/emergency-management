package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 考勤请假/加班/申诉审批生命周期回调：将统一审批引擎结果回写到 emg_duty_attendance_application。
 */
@Component
@RequiredArgsConstructor
public class DutyAttendanceApprovalCallback implements ApprovalLifecycleCallback {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final DutyAttendanceApplicationService attendanceApplicationService;
    private final NamedParameterJdbcTemplate jdbc;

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

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT application_type, start_time, end_time, reason "
                        + "FROM emg_duty_attendance_application WHERE application_id = :id LIMIT 1",
                Map.of("id", bizId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Object> r = rows.get(0);
        List<SummaryField> fields = new ArrayList<>();
        String type = str(r.get("application_type"));
        String typeLabel = switch (type) {
            case "LEAVE" -> "请假";
            case "OVERTIME" -> "加班";
            case "APPEAL" -> "考勤申诉";
            default -> type;
        };
        fields.add(SummaryField.of("申请类型", typeLabel));
        LocalDateTime start = toLdt(r.get("start_time"));
        LocalDateTime end = toLdt(r.get("end_time"));
        if (start != null && end != null) {
            fields.add(SummaryField.of("起止时间", start.format(DT_FMT) + " ~ " + end.format(DT_FMT)));
            long mins = Duration.between(start, end).toMinutes();
            if (mins > 0) {
                double hours = Math.round(mins / 6.0) / 10.0;
                fields.add(SummaryField.of("申请时长", hours + " 小时"));
            }
        } else if (start != null) {
            fields.add(SummaryField.of("开始时间", start.format(DT_FMT)));
        }
        fields.add(SummaryField.of("申请事由", clip(str(r.get("reason")), 120)));
        return fields;
    }

    private static LocalDateTime toLdt(Object v) {
        if (v instanceof LocalDateTime ldt) {
            return ldt;
        }
        if (v instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return null;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
