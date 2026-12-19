package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 保障任务验收审批生命周期回调：将统一审批引擎结果回写到 emg_duty_assurance_task。
 */
@Component
@RequiredArgsConstructor
public class DutyAssuranceApprovalCallback implements ApprovalLifecycleCallback {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final DutyAssuranceServiceImpl assuranceService;
    private final NamedParameterJdbcTemplate jdbc;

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

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT category, priority, owner_name, due_at, progress, progress_note, description "
                        + "FROM emg_duty_assurance_task WHERE task_id = :id AND deleted = 0 LIMIT 1",
                Map.of("id", bizId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Object> r = rows.get(0);
        List<SummaryField> fields = new ArrayList<>();
        fields.add(SummaryField.of("任务类别", str(r.get("category"))));
        fields.add(SummaryField.of("优先级", priorityLabel(str(r.get("priority")))));
        fields.add(SummaryField.of("承办人", str(r.get("owner_name"))));
        fields.add(SummaryField.of("完成时限", fmtTime(r.get("due_at"))));
        if (r.get("progress") != null) {
            fields.add(SummaryField.of("当前进度", r.get("progress") + "%"));
        }
        String note = str(r.get("progress_note"));
        if (note.isEmpty()) {
            note = str(r.get("description"));
        }
        fields.add(SummaryField.of("办理说明", clip(note, 120)));
        return fields;
    }

    private static String priorityLabel(String p) {
        return switch (p) {
            case "LOW" -> "低";
            case "NORMAL" -> "普通";
            case "HIGH" -> "高";
            case "URGENT" -> "紧急";
            default -> p;
        };
    }

    private static String fmtTime(Object v) {
        if (v instanceof LocalDateTime ldt) return ldt.format(DT_FMT);
        if (v instanceof java.sql.Timestamp ts) return ts.toLocalDateTime().format(DT_FMT);
        return str(v);
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
