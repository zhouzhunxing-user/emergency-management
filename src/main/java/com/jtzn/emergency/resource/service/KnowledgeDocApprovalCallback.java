package com.jtzn.emergency.resource.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 知识文献审核生命周期回调：将统一审批引擎结果回写到 emg_resource_knowledge_doc。
 */
@Component
@RequiredArgsConstructor
public class KnowledgeDocApprovalCallback implements ApprovalLifecycleCallback {

    private final ResourceKnowledgeService knowledgeService;
    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public String bizType() {
        return "KNOWLEDGE_DOC";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        knowledgeService.onApprovalDecision(orgId, bizId, "APPROVE", operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        knowledgeService.onApprovalDecision(orgId, bizId, "REJECT", operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        knowledgeService.onApprovalDecision(orgId, bizId, "WITHDRAW", operatorName, remark);
    }

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT category, version, owner_name, shared, summary "
                        + "FROM emg_resource_knowledge_doc WHERE doc_id = :id AND deleted = 0 LIMIT 1",
                Map.of("id", bizId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Object> r = rows.get(0);
        List<SummaryField> fields = new ArrayList<>();
        fields.add(SummaryField.of("文献分类", str(r.get("category"))));
        fields.add(SummaryField.of("版本号", str(r.get("version"))));
        fields.add(SummaryField.of("编制人", str(r.get("owner_name"))));
        if (r.get("shared") != null) {
            fields.add(SummaryField.of("共享范围", "1".equals(str(r.get("shared"))) ? "跨机构共享" : "仅本机构可见"));
        }
        fields.add(SummaryField.of("文献摘要", clip(str(r.get("summary")), 120)));
        return fields;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
