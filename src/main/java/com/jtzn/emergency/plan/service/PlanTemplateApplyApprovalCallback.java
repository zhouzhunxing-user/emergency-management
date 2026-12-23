package com.jtzn.emergency.plan.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 应急预案模板使用申请审批回调：将统一审批引擎结果回写至 emg_plan_template_apply。
 */
@Component
@RequiredArgsConstructor
public class PlanTemplateApplyApprovalCallback implements ApprovalLifecycleCallback {

    private final PlanTemplateApplyService applyService;
    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public String bizType() {
        return PlanTemplateApplyService.BIZ_TYPE;
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        applyService.onApprovalDecision(orgId, bizId, "APPROVE", operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        applyService.onApprovalDecision(orgId, bizId, "REJECT", operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        applyService.onApprovalDecision(orgId, bizId, "WITHDRAW", operatorName, remark);
    }

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT apply_no, template_name, valid_until, applicant_unit_mask, usage_scene_mask "
                        + "FROM emg_plan_template_apply WHERE apply_id = :id AND deleted = 0 LIMIT 1",
                Map.of("id", bizId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Object> r = rows.get(0);
        List<SummaryField> fields = new ArrayList<>();
        fields.add(SummaryField.of("申请单号", str(r.get("apply_no"))));
        fields.add(SummaryField.of("模板名称", str(r.get("template_name"))));
        fields.add(SummaryField.of("有效期至", str(r.get("valid_until"))));
        fields.add(SummaryField.of("申请单位（脱敏）", str(r.get("applicant_unit_mask"))));
        fields.add(SummaryField.of("使用场景（脱敏）", clip(str(r.get("usage_scene_mask")), 100)));
        return fields;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
