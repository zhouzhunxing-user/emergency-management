package com.jtzn.emergency.resource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanDisposal;
import com.jtzn.emergency.plan.mapper.PlanDisposalMapper;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceStockMove;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 按处置方案中的物资需求生成出库申请，自动关联事件。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceEventStockService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final PlanDisposalMapper disposalMapper;
    private final ResourceMaterialMapper materialMapper;
    private final ResourceMaterialService materialService;
    private final ResourceSupport support;
    private final ObjectMapper objectMapper;

    /**
     * 从方案快照的物资需求生成待审批出库单。
     *
     * @param eventId 事件ID
     * @return 生成结果：created 生成明细，skipped 未生成原因，count 生成条数
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createFromEvent(Long eventId) {
        support.assertLocalWrite();
        if (eventId == null) {
            throw new ServiceException("请选择事件");
        }
        PlanDisposal disposal = disposalMapper.selectOne(new LambdaQueryWrapper<PlanDisposal>()
                .eq(PlanDisposal::getEventId, eventId)
                .eq(PlanDisposal::getOrgId, support.currentOrgId())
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
                .eq(ResourceMaterial::getOrgId, support.currentOrgId())
                .eq(ResourceMaterial::getStatus, 1));
        List<Map<String, Object>> created = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (Map<String, Object> row : resources) {
            String name = text(row.get("name"));
            BigDecimal need = decimal(row.get("qty"));
            if (!StringUtils.hasText(name) || need.compareTo(ZERO) <= 0) {
                continue;
            }
            ResourceMaterial material = match(materials, name);
            if (material == null) {
                skipped.add(name + "：物资台账中没有匹配物资");
                continue;
            }
            BigDecimal stock = material.getQuantity() == null ? ZERO : material.getQuantity();
            BigDecimal qty = need.min(stock);
            if (qty.compareTo(ZERO) <= 0) {
                skipped.add(name + "：库存为 0，无法出库");
                continue;
            }
            ResourceStockMove move = new ResourceStockMove();
            move.setMoveType("OUT");
            move.setMaterialId(material.getMaterialId());
            move.setQuantity(qty);
            move.setWarehouseId(material.getWarehouseId());
            move.setEventId(eventId);
            move.setNote("方案物资需求生成：需求 " + need.stripTrailingZeros().toPlainString()
                    + (StringUtils.hasText(material.getUnit()) ? material.getUnit() : ""));
            Long moveId = materialService.createMove(move);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("moveId", moveId);
            item.put("materialName", material.getMaterialName());
            item.put("quantity", qty);
            item.put("unit", material.getUnit());
            created.add(item);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", created.size());
        result.put("created", created);
        result.put("skipped", skipped);
        log.info("按事件生成出库申请：eventId={}，生成={}，跳过={}", eventId, created.size(), skipped.size());
        return result;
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

    private ResourceMaterial match(List<ResourceMaterial> materials, String name) {
        return materials.stream()
                .filter(item -> name.equals(item.getMaterialName()))
                .findFirst()
                .orElseGet(() -> materials.stream()
                        .filter(item -> item.getMaterialName() != null
                                && (item.getMaterialName().contains(name) || name.contains(item.getMaterialName())))
                        .findFirst()
                        .orElse(null));
    }

    private String text(Object value) {
        return value == null ? null : String.valueOf(value).strip();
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
