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
 * 物资出入库单审批生命周期回调：将统一审批引擎终态回写到 emg_resource_stock_move 并执行库存变动。
 */
@Component
@RequiredArgsConstructor
public class StockMoveApprovalCallback implements ApprovalLifecycleCallback {

    private final ResourceMaterialService materialService;
    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public String bizType() {
        return "STOCK_MOVE";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockMoveApprovalDecision(orgId, bizId, "APPROVE", operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockMoveApprovalDecision(orgId, bizId, "REJECT", operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        materialService.onStockMoveApprovalDecision(orgId, bizId, "WITHDRAW", operatorName, remark);
    }

    @Override
    public List<SummaryField> summaryFields(Long orgId, Long bizId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT m.move_type, m.quantity, m.note, mat.material_name, mat.unit, mat.quantity AS current_stock, "
                        + "w.warehouse_name "
                        + "FROM emg_resource_stock_move m "
                        + "LEFT JOIN emg_resource_material mat ON mat.material_id = m.material_id "
                        + "LEFT JOIN emg_resource_warehouse w ON w.warehouse_id = m.warehouse_id "
                        + "WHERE m.move_id = :id AND m.deleted = 0 LIMIT 1",
                Map.of("id", bizId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Object> r = rows.get(0);
        List<SummaryField> fields = new ArrayList<>();
        String type = str(r.get("move_type"));
        String unit = str(r.get("unit"));
        fields.add(SummaryField.of("业务类型", "IN".equalsIgnoreCase(type) ? "入库" : "OUT".equalsIgnoreCase(type) ? "出库" : type));
        fields.add(SummaryField.of("物资名称", str(r.get("material_name"))));
        fields.add(SummaryField.of("所属仓库", str(r.get("warehouse_name"))));
        fields.add(SummaryField.of("本次数量", fmtQty(r.get("quantity"), unit)));
        fields.add(SummaryField.of("当前库存", fmtQty(r.get("current_stock"), unit)));
        fields.add(SummaryField.of("备注说明", clip(str(r.get("note")), 120)));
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
