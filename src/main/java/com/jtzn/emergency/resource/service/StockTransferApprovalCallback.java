package com.jtzn.emergency.resource.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 物资跨机构调拨审批生命周期回调：将统一审批引擎终态回写到 emg_resource_transfer。
 */
@Component
@RequiredArgsConstructor
public class StockTransferApprovalCallback implements ApprovalLifecycleCallback {

    private final ResourceMaterialService materialService;
    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public String bizType() {
        return "STOCK_TRANSFER";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockTransferApprovalDecision(orgId, bizId, "APPROVE", operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockTransferApprovalDecision(orgId, bizId, "REJECT", operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockTransferApprovalDecision(orgId, bizId, "WITHDRAW", operatorName, remark);
    }

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT t.quantity, t.priority, t.reason, mat.material_name, mat.unit, mat.quantity AS current_stock, "
                        + "fo.org_name AS from_org_name, to_org.org_name AS to_org_name "
                        + "FROM emg_resource_transfer t "
                        + "LEFT JOIN emg_resource_material mat ON mat.material_id = t.material_id "
                        + "LEFT JOIN sys_org fo ON fo.org_id = t.from_org_id "
                        + "LEFT JOIN sys_org to_org ON to_org.org_id = t.to_org_id "
                        + "WHERE t.transfer_id = :id AND t.deleted = 0 LIMIT 1",
                Map.of("id", bizId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Object> r = rows.get(0);
        List<SummaryField> fields = new ArrayList<>();
        String unit = str(r.get("unit"));
        fields.add(SummaryField.of("调拨物资", str(r.get("material_name"))));
        fields.add(SummaryField.of("调拨数量", fmtQty(r.get("quantity"), unit)));
        fields.add(SummaryField.of("调出机构库存", fmtQty(r.get("current_stock"), unit)));
        fields.add(SummaryField.of("调出机构", str(r.get("from_org_name"))));
        fields.add(SummaryField.of("调入机构", str(r.get("to_org_name"))));
        fields.add(SummaryField.of("调拨事由", clip(str(r.get("reason")), 120)));
        return fields;
    }

    private static String fmtQty(Object qty, String unit) {
        if (qty == null) return "";
        String num = qty instanceof BigDecimal bd ? bd.stripTrailingZeros().toPlainString() : String.valueOf(qty);
        return unit.isEmpty() ? num : num + " " + unit;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
