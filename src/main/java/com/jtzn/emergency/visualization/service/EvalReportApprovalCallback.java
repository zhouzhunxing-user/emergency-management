package com.jtzn.emergency.visualization.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 应急评估报告审核生命周期回调：将统一审批引擎终态回写到 emg_report。
 */
@Component
@RequiredArgsConstructor
public class EvalReportApprovalCallback implements ApprovalLifecycleCallback {

    private final ReportService reportService;
    private final NamedParameterJdbcTemplate jdbc;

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

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT report_type, period, version_no, author_name, summary "
                        + "FROM emg_report WHERE report_id = :id AND deleted = 0 LIMIT 1",
                Map.of("id", bizId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Object> r = rows.get(0);
        List<SummaryField> fields = new ArrayList<>();
        fields.add(SummaryField.of("报告类型", reportTypeLabel(str(r.get("report_type")))));
        fields.add(SummaryField.of("统计周期", str(r.get("period"))));
        if (r.get("version_no") != null) {
            fields.add(SummaryField.of("版本号", "v" + r.get("version_no")));
        }
        fields.add(SummaryField.of("编制人", str(r.get("author_name"))));
        fields.add(SummaryField.of("报告摘要", clip(str(r.get("summary")), 120)));
        return fields;
    }

    private static String reportTypeLabel(String t) {
        return switch (t) {
            case "EVAL_SYSTEM" -> "应急体系评估报告";
            case "EVAL_CAPABILITY" -> "应急能力评估报告";
            case "EVAL_TEAM" -> "应急队伍评估报告";
            case "EVAL_RESOURCE" -> "应急资源评估报告";
            case "EVAL_EQUIPMENT" -> "应急装备评估报告";
            case "EVAL_TECH" -> "应急技术评估报告";
            case "EVAL_PLAN" -> "应急预案评估报告";
            case "EVAL_EFFECT" -> "应急处置效果评估报告";
            case "EVAL_LOSS" -> "灾害损失评估报告";
            case "EVAL_REPLAY" -> "应急过程再现报告";
            case "EXTERNAL" -> "外部上传评估报告";
            default -> t;
        };
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
