package com.jtzn.emergency.resource.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 物资库存盘点单审批生命周期回调：将统一审批引擎终态回写到 emg_resource_stock_check 并执行差值调账。
 */
@Component
@RequiredArgsConstructor
public class StockCheckApprovalCallback implements ApprovalLifecycleCallback {

    private final ResourceMaterialService materialService;
    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public String bizType() {
        return "STOCK_CHECK";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockCheckApprovalDecision(orgId, bizId, "APPROVE", operatorId, operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockCheckApprovalDecision(orgId, bizId, "REJECT", operatorId, operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockCheckApprovalDecision(orgId, bizId, "WITHDRAW", operatorId, operatorName, remark);
    }

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT c.check_date, c.check_method, c.checker, c.assignee, c.note, w.warehouse_name "
                        + "FROM emg_resource_stock_check c "
                        + "LEFT JOIN emg_resource_warehouse w ON w.warehouse_id = c.warehouse_id "
                        + "WHERE c.check_id = :id AND c.deleted = 0 LIMIT 1",
                Map.of("id", bizId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Object> r = rows.get(0);
        List<SummaryField> fields = new ArrayList<>();
        fields.add(SummaryField.of("盘点仓库", str(r.get("warehouse_name"))));
        fields.add(SummaryField.of("盘点日期", str(r.get("check_date"))));
        String method = str(r.get("check_method"));
        String methodLabel = "FULL".equalsIgnoreCase(method) ? "全盘"
                : "SAMPLE".equalsIgnoreCase(method) ? "抽盘" : method;
        fields.add(SummaryField.of("盘点方式", methodLabel));
        String person = str(r.get("checker"));
        if (person.isEmpty()) {
            person = str(r.get("assignee"));
        }
        fields.add(SummaryField.of("盘点人", person));
        fields.add(SummaryField.of("盘点说明", clip(str(r.get("note")), 120)));
        return fields;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
