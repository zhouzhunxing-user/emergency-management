package com.jtzn.emergency.plan.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 应急预案审批生命周期回调：将统一审批引擎结果回写到 emg_plan_doc。
 */
@Component
@RequiredArgsConstructor
public class PlanDocApprovalCallback implements ApprovalLifecycleCallback {

    private final PlanDocService planDocService;
    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public String bizType() {
        return "PLAN_DOC";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        planDocService.onApprovalDecision(orgId, bizId, "APPROVE", operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        planDocService.onApprovalDecision(orgId, bizId, "REJECT", operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        planDocService.onApprovalDecision(orgId, bizId, "WITHDRAW", operatorName, remark);
    }

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT category, event_type, version, owner_name, impact_scope, description "
                        + "FROM emg_plan_doc WHERE plan_id = :id AND deleted = 0 LIMIT 1",
                Map.of("id", bizId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Object> r = rows.get(0);
        List<SummaryField> fields = new ArrayList<>();
        fields.add(SummaryField.of("预案分类", str(r.get("category"))));
        fields.add(SummaryField.of("事件类别", str(r.get("event_type"))));
        fields.add(SummaryField.of("版本号", str(r.get("version"))));
        fields.add(SummaryField.of("责任人", str(r.get("owner_name"))));
        fields.add(SummaryField.of("适用范围", clip(str(r.get("impact_scope")), 80)));
        fields.add(SummaryField.of("预案说明", clip(str(r.get("description")), 120)));
        return fields;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
