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
 * 日常巡查审批生命周期回调：将统一审批引擎结果回写到 emg_duty_patrol_task。
 */
@Component
@RequiredArgsConstructor
public class DutyPatrolApprovalCallback implements ApprovalLifecycleCallback {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final DutyPatrolServiceImpl patrolService;
    private final NamedParameterJdbcTemplate jdbc;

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

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT point_name, patrol_item, plan_time, owner_name, priority, checklist "
                        + "FROM emg_duty_patrol_task WHERE task_id = :id AND deleted = 0 LIMIT 1",
                Map.of("id", bizId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Object> r = rows.get(0);
        List<SummaryField> fields = new ArrayList<>();
        fields.add(SummaryField.of("巡查点位", str(r.get("point_name"))));
        fields.add(SummaryField.of("责任人", str(r.get("owner_name"))));
        fields.add(SummaryField.of("计划时间", fmtTime(r.get("plan_time"))));
        fields.add(SummaryField.of("优先级", priorityLabel(str(r.get("priority")))));
        String content = str(r.get("patrol_item"));
        if (content.isEmpty()) {
            content = str(r.get("checklist"));
        }
        fields.add(SummaryField.of("巡查内容", clip(content, 120)));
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
