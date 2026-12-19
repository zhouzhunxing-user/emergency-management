package com.jtzn.emergency.resource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanDisposal;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.mapper.PlanDisposalMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceStockMove;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.mapper.ResourceStockMoveMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 按处置方案中的物资需求生成出库申请，自动关联事件并按已申请量幂等防重。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceEventStockService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final Set<String> ALLOW_EVENT_STATUS = Set.of("GENERATED", "PUSHED", "HANDLING");

    private final PlanEventMapper eventMapper;
    private final PlanDisposalMapper disposalMapper;
    private final ResourceMaterialMapper materialMapper;
    private final ResourceStockMoveMapper moveMapper;
    private final ResourceMaterialService materialService;
    private final ResourceSupport support;
    private final ObjectMapper objectMapper;
    private final com.jtzn.emergency.system.mapper.SysOrgMapper orgMapper;

    /**
     * 从方案快照的物资需求生成待审批出库单：
     * 1. 限定仅 GENERATED/PUSHED/HANDLING 状态的本机构事件可发起；
     * 2. 优先按快照 materialId 精确匹配台账物资，再退回名称匹配；
     * 3. 按 (eventId, materialId) 统计未驳回出库单数量防重，支持差额补申并明示缺口。
     *
     * @param eventId 事件ID
     * @return 生成结果：created 生成明细，skipped 未生成/部分缺口说明，shortfalls 缺口明细，count 生成条数
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createFromEvent(Long eventId) {
        support.assertLocalWrite();
        if (eventId == null) {
            throw new ServiceException("请选择事件");
        }
        Long orgId = support.currentOrgId();
        PlanEvent event = eventMapper.selectById(eventId);
        if (event == null || !Objects.equals(orgId, event.getOrgId())) {
            throw new ServiceException("事件不存在或不属于本机构");
        }
        if (!ALLOW_EVENT_STATUS.contains(event.getStatus())) {
            throw new ServiceException("仅已生成方案、已推送或处置中的事件可发起出库申请");
        }
        // P-11：机构行锁防双击并发重复建单
        if (orgMapper.lockDutyConfiguration(orgId) == null) {
            throw new ServiceException("当前机构不存在");
        }
        PlanDisposal disposal = disposalMapper.selectOne(new LambdaQueryWrapper<PlanDisposal>()
                .eq(PlanDisposal::getEventId, eventId)
                .eq(PlanDisposal::getOrgId, orgId)
                .orderByDesc(PlanDisposal::getDisposalId)
                .last("LIMIT 1"));
        if (disposal == null) {
            throw new ServiceException("该事件还没有生成处置方案");
        }
        List<Map<String, Object>> resources = readResources(disposal.getResourcesJson());
        if (resources.isEmpty()) {
            throw new ServiceException("处置方案中没有物资需求");
        }
        List<ResourceMaterial> materials = materialMapper.selectList(new LambdaQueryWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getOrgId, orgId)
                .eq(ResourceMaterial::getStatus, 1));
        Map<Long, BigDecimal> alreadyRequested = new HashMap<>();
        moveMapper.selectList(new LambdaQueryWrapper<ResourceStockMove>()
                        .eq(ResourceStockMove::getOrgId, orgId)
                        .eq(ResourceStockMove::getEventId, eventId)
                        .eq(ResourceStockMove::getMoveType, "OUT")
                        .notIn(ResourceStockMove::getStatus, List.of("REJECTED", "CANCELLED")))
                .forEach(item -> {
                    if (item.getMaterialId() != null && item.getQuantity() != null) {
                        alreadyRequested.merge(item.getMaterialId(), item.getQuantity(), BigDecimal::add);
                    }
                });
        List<Map<String, Object>> created = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        List<Map<String, Object>> shortfalls = new ArrayList<>();
        // 1) 同一物资在方案里出现多行时先合并求和，未匹配行记入说明
        Map<Long, BigDecimal> mergedNeed = new LinkedHashMap<>();
        for (Map<String, Object> row : resources) {
            Long snapshotMaterialId = parseLong(row.get("materialId"));
            String name = text(row.get("name"));
            BigDecimal need = decimal(row.get("qty"));
            if ((snapshotMaterialId == null && !StringUtils.hasText(name)) || need.compareTo(ZERO) <= 0) {
                continue;
            }
            ResourceMaterial material = match(materials, snapshotMaterialId, name);
            if (material == null) {
                skipped.add((StringUtils.hasText(name) ? name : "物资#" + snapshotMaterialId) + "：物资台账中没有匹配启用物资");
                continue;
            }
            mergedNeed.merge(material.getMaterialId(), need, BigDecimal::add);
        }
        // 2) 本机构在途待审出库占用，按物资汇总
        Map<Long, BigDecimal> pendingOut = new HashMap<>();
        moveMapper.selectList(new LambdaQueryWrapper<ResourceStockMove>()
                        .eq(ResourceStockMove::getOrgId, orgId)
                        .eq(ResourceStockMove::getMoveType, "OUT")
                        .eq(ResourceStockMove::getStatus, "PENDING")
                        .isNotNull(ResourceStockMove::getMaterialId))
                .forEach(item -> {
                    if (item.getQuantity() != null) {
                        pendingOut.merge(item.getMaterialId(), item.getQuantity(), BigDecimal::add);
                    }
                });
        // 3) 逐物资生成出库申请，可用量扣除在途占用
        for (Map.Entry<Long, BigDecimal> entry : mergedNeed.entrySet()) {
            ResourceMaterial material = materials.stream()
                    .filter(item -> entry.getKey().equals(item.getMaterialId()))
                    .findFirst().orElse(null);
            if (material == null) {
                continue;
            }
            BigDecimal need = entry.getValue();
            String unit = StringUtils.hasText(material.getUnit()) ? material.getUnit() : "";
            BigDecimal already = alreadyRequested.getOrDefault(material.getMaterialId(), ZERO);
            BigDecimal remaining = need.subtract(already);
            if (remaining.compareTo(ZERO) <= 0) {
                skipped.add(material.getMaterialName() + "：已申请 " + fmt(already) + unit + "，满足需求无需重复申请");
                continue;
            }
            BigDecimal stock = material.getQuantity() == null ? ZERO : material.getQuantity();
            BigDecimal occupied = pendingOut.getOrDefault(material.getMaterialId(), ZERO);
            BigDecimal available = stock.subtract(occupied).max(ZERO);
            BigDecimal qty = remaining.min(available);
            if (available.compareTo(ZERO) <= 0) {
                String reason = stock.compareTo(ZERO) <= 0
                        ? "当前库存为 0，仍缺 "
                        : "现有库存已被在途待审批出库单占用，仍缺 ";
                skipped.add(material.getMaterialName() + "：" + reason + fmt(remaining) + unit);
                shortfalls.add(shortfallRow(material, need, already, ZERO, remaining));
                continue;
            }
            ResourceStockMove move = new ResourceStockMove();
            move.setMoveType("OUT");
            move.setMaterialId(material.getMaterialId());
            move.setQuantity(qty);
            move.setWarehouseId(material.getWarehouseId());
            move.setEventId(eventId);
            move.setNote("方案物资需求生成：总需求 " + fmt(need) + unit
                    + (already.compareTo(ZERO) > 0 ? "（此前已申 " + fmt(already) + unit + "）" : "")
                    + (occupied.compareTo(ZERO) > 0 ? "（库存已被在途申请占用 " + fmt(occupied) + unit + "）" : ""));
            Long moveId = materialService.createMoveFromEvent(move);
            alreadyRequested.merge(material.getMaterialId(), qty, BigDecimal::add);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("moveId", moveId);
            item.put("materialId", material.getMaterialId());
            item.put("materialName", material.getMaterialName());
            item.put("quantity", qty);
            item.put("unit", unit);
            created.add(item);
            if (available.compareTo(remaining) < 0) {
                BigDecimal gap = remaining.subtract(available);
                skipped.add(material.getMaterialName() + "：按现有可用库存仅申请 " + fmt(qty) + unit + "，仍有缺口 " + fmt(gap) + unit);
                shortfalls.add(shortfallRow(material, need, already, qty, gap));
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", created.size());
        result.put("created", created);
        result.put("skipped", skipped);
        result.put("shortfalls", shortfalls);
        log.info("按事件生成出库申请：eventId={}，生成={}，说明={}，缺口={}",
                eventId, created.size(), skipped.size(), shortfalls.size());
        return result;
    }

    private Map<String, Object> shortfallRow(ResourceMaterial material, BigDecimal need, BigDecimal already,
                                             BigDecimal requestedNow, BigDecimal gap) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("materialId", material.getMaterialId());
        row.put("materialName", material.getMaterialName());
        row.put("unit", material.getUnit());
        row.put("need", need);
        row.put("alreadyRequested", already);
        row.put("requestedNow", requestedNow);
        row.put("gap", gap);
        return row;
    }

    private List<Map<String, Object>> readResources(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (Exception ex) {
            throw new ServiceException("处置方案物资需求解析失败");
        }
    }

    private ResourceMaterial match(List<ResourceMaterial> materials, Long materialId, String name) {
        if (materialId != null) {
            ResourceMaterial byId = materials.stream()
                    .filter(item -> materialId.equals(item.getMaterialId()))
                    .findFirst().orElse(null);
            if (byId != null) {
                return byId;
            }
        }
        if (!StringUtils.hasText(name)) {
            return null;
        }
        return materials.stream()
                .filter(item -> name.equals(item.getMaterialName()))
                .findFirst()
                .orElseGet(() -> materials.stream()
                        .filter(item -> item.getMaterialName() != null
                                && (item.getMaterialName().contains(name) || name.contains(item.getMaterialName())))
                        .findFirst()
                        .orElse(null));
    }

    private Long parseLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            String raw = String.valueOf(value).strip();
            return raw.isEmpty() ? null : Long.parseLong(raw);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String text(Object value) {
        return value == null ? null : String.valueOf(value).strip();
    }

    private String fmt(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private BigDecimal decimal(Object value) {
        if (value == null) {
            return ZERO;
        }
        try {
            return new BigDecimal(String.valueOf(value).strip());
        } catch (NumberFormatException ex) {
            return ZERO;
        }
    }
}
