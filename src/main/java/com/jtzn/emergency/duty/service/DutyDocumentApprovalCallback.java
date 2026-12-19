package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 收发文审批生命周期回调：将统一审批引擎结果回写到 emg_duty_document。
 */
@Component
@RequiredArgsConstructor
public class DutyDocumentApprovalCallback implements ApprovalLifecycleCallback {

    private final DutyDocumentService documentService;
    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public String bizType() {
        return "DUTY_DOCUMENT";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        documentService.onApprovalApproved(orgId, bizId, operatorId, operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        documentService.onApprovalRejected(orgId, bizId, operatorId, operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        documentService.onApprovalWithdrawn(orgId, bizId, operatorId, operatorName, remark);
    }

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT document_type, category, counterparty_unit, doc_date, confidentiality, content "
                        + "FROM emg_duty_document WHERE document_id = :id AND deleted = 0 LIMIT 1",
                Map.of("id", bizId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Object> r = rows.get(0);
        List<SummaryField> fields = new ArrayList<>();
        String type = str(r.get("document_type"));
        fields.add(SummaryField.of("公文类型", "INCOMING".equals(type) ? "收文" : "OUTGOING".equals(type) ? "发文" : type));
        fields.add(SummaryField.of("文种分类", str(r.get("category"))));
        fields.add(SummaryField.of("来文/发文单位", str(r.get("counterparty_unit"))));
        fields.add(SummaryField.of("成文日期", str(r.get("doc_date"))));
        fields.add(SummaryField.of("密级", str(r.get("confidentiality"))));
        fields.add(SummaryField.of("正文摘要", clip(str(r.get("content")), 120)));
        return fields;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
