package com.jtzn.emergency.resource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.resource.entity.EmergencyExpert;
import com.jtzn.emergency.resource.entity.EmergencyOrg;
import com.jtzn.emergency.resource.entity.ResourceCategory;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceWarehouse;
import com.jtzn.emergency.resource.entity.RescueTeam;
import com.jtzn.emergency.resource.entity.TransportVehicle;
import com.jtzn.emergency.resource.mapper.EmergencyExpertMapper;
import com.jtzn.emergency.resource.mapper.EmergencyOrgMapper;
import com.jtzn.emergency.resource.mapper.ResourceCategoryMapper;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.mapper.ResourceWarehouseMapper;
import com.jtzn.emergency.resource.mapper.RescueTeamMapper;
import com.jtzn.emergency.resource.mapper.TransportVehicleMapper;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 应急资源总览：以仓库为唯一空间坐标锚点，聚合五类资源的地图锚点与仓库资源明细。
 * <p>
 * 所有取数均按机构范围一次批量查询，严禁逐仓查库；未绑定仓库、绑定停用仓库或绑定无坐标仓库的
 * 有效资源统一计入未上图统计，不做静默丢弃。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceOverviewService {

    private final ResourceWarehouseMapper warehouseMapper;
    private final ResourceMaterialMapper materialMapper;
    private final ResourceCategoryMapper categoryMapper;
    private final EmergencyOrgMapper orgMapper;
    private final RescueTeamMapper teamMapper;
    private final TransportVehicleMapper vehicleMapper;
    private final EmergencyExpertMapper expertMapper;
    private final SysOrgMapper sysOrgMapper;
    private final ResourceSupport support;

    /** 五类挂载资源的未上图计数键 */
    private static final List<String> UNMOUNTED_KEYS = List.of("material", "org", "team", "vehicle", "expert");

    /**
     * 资源总览地图聚合：仓库锚点 + 每仓五类资源明细 + 图层合计与未上图统计。
     *
     * @return 聚合结果
     */
    public Map<String, Object> distribution() {
        Set<Long> orgIds = support.readableOrgIds();
        if (orgIds.isEmpty()) {
            return emptyResult();
        }
        List<ResourceWarehouse> warehouses = warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                .in(ResourceWarehouse::getOrgId, orgIds)
                .and(wrapper -> wrapper.isNull(ResourceWarehouse::getStatus)
                        .or().eq(ResourceWarehouse::getStatus, 1))
                .orderByAsc(ResourceWarehouse::getWarehouseId));
        List<ResourceWarehouse> located = warehouses.stream()
                .filter(item -> item.getLongitude() != null && item.getLatitude() != null).toList();
        int unlocatedWarehouseCount = warehouses.size() - located.size();
        Map<Long, String> orgNames = orgNamesOf(orgIds);
        Map<Long, WarehouseHub> hubs = new LinkedHashMap<>();
        for (ResourceWarehouse warehouse : located) {
            hubs.put(warehouse.getWarehouseId(),
                    new WarehouseHub(warehouse, orgNames.getOrDefault(warehouse.getOrgId(), "")));
        }
        Map<String, Object> unmounted = unmountedOf(unlocatedWarehouseCount);

        List<ResourceMaterial> materials = materialMapper.selectList(new LambdaQueryWrapper<ResourceMaterial>()
                .in(ResourceMaterial::getOrgId, orgIds)
                .eq(ResourceMaterial::getStatus, 1));
        Map<Long, String> categoryNames = categoryNamesOf(materials);
        for (ResourceMaterial material : materials) {
            WarehouseHub hub = hubs.get(material.getWarehouseId());
            if (hub == null) {
                countUnmounted(unmounted, "material");
                continue;
            }
            hub.materials.add(materialRow(material, categoryNames));
            if (isMaterialWarn(material)) {
                hub.materialWarn++;
            }
        }

        List<EmergencyOrg> orgs = orgMapper.selectList(new LambdaQueryWrapper<EmergencyOrg>()
                .in(EmergencyOrg::getOrgId, orgIds)
                .eq(EmergencyOrg::getAuditStatus, "APPROVED"));
        for (EmergencyOrg org : orgs) {
            WarehouseHub hub = hubs.get(org.getWarehouseId());
            if (hub == null) {
                countUnmounted(unmounted, "org");
                continue;
            }
            hub.orgs.add(orgRow(org));
        }

        List<RescueTeam> teams = teamMapper.selectList(new LambdaQueryWrapper<RescueTeam>()
                .in(RescueTeam::getOrgId, orgIds)
                .eq(RescueTeam::getAuditStatus, "APPROVED"));
        for (RescueTeam team : teams) {
            WarehouseHub hub = hubs.get(team.getWarehouseId());
            if (hub == null) {
                countUnmounted(unmounted, "team");
                continue;
            }
            hub.teams.add(teamRow(team));
        }

        List<TransportVehicle> vehicles = vehicleMapper.selectList(new LambdaQueryWrapper<TransportVehicle>()
                .in(TransportVehicle::getOrgId, orgIds)
                .eq(TransportVehicle::getAuditStatus, "APPROVED")
                .and(wrapper -> wrapper.isNull(TransportVehicle::getVehicleStatus)
                        .or().ne(TransportVehicle::getVehicleStatus, "DISABLED")));
        for (TransportVehicle vehicle : vehicles) {
            WarehouseHub hub = hubs.get(vehicle.getWarehouseId());
            if (hub == null) {
                countUnmounted(unmounted, "vehicle");
                continue;
            }
            hub.vehicles.add(vehicleRow(vehicle));
        }

        List<EmergencyExpert> experts = expertMapper.selectList(new LambdaQueryWrapper<EmergencyExpert>()
                .in(EmergencyExpert::getOrgId, orgIds)
                .eq(EmergencyExpert::getAuditStatus, "APPROVED"));
        for (EmergencyExpert expert : experts) {
            WarehouseHub hub = hubs.get(expert.getWarehouseId());
            if (hub == null) {
                countUnmounted(unmounted, "expert");
                continue;
            }
            hub.experts.add(expertRow(expert));
        }

        List<Map<String, Object>> warehouseRows = new ArrayList<>();
        Map<String, Object> layerTotals = new LinkedHashMap<>();
        layerTotals.put("warehouse", located.size());
        for (String key : UNMOUNTED_KEYS) {
            layerTotals.put(key, 0);
        }
        for (WarehouseHub hub : hubs.values()) {
            warehouseRows.add(hub.toMap());
            layerTotals.put("material", (Integer) layerTotals.get("material") + hub.materials.size());
            layerTotals.put("org", (Integer) layerTotals.get("org") + hub.orgs.size());
            layerTotals.put("team", (Integer) layerTotals.get("team") + hub.teams.size());
            layerTotals.put("vehicle", (Integer) layerTotals.get("vehicle") + hub.vehicles.size());
            layerTotals.put("expert", (Integer) layerTotals.get("expert") + hub.experts.size());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("warehouses", warehouseRows);
        result.put("layerTotals", layerTotals);
        result.put("unmounted", unmounted);
        return result;
    }

    /**
     * 无任何可读机构时的空结果：地图无锚点，未上图计数全为 0。
     */
    private Map<String, Object> emptyResult() {
        Map<String, Object> layerTotals = new LinkedHashMap<>();
        layerTotals.put("warehouse", 0);
        for (String key : UNMOUNTED_KEYS) {
            layerTotals.put(key, 0);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("warehouses", List.of());
        result.put("layerTotals", layerTotals);
        result.put("unmounted", unmountedOf(0));
        return result;
    }

    /**
     * 初始化未上图统计。
     *
     * @param warehouseWithoutCoord 启用但未标注坐标的仓库数
     * @return 未上图统计
     */
    private Map<String, Object> unmountedOf(int warehouseWithoutCoord) {
        Map<String, Object> unmounted = new LinkedHashMap<>();
        unmounted.put("warehouseWithoutCoord", warehouseWithoutCoord);
        for (String key : UNMOUNTED_KEYS) {
            unmounted.put(key, 0);
        }
        unmounted.put("total", 0);
        return unmounted;
    }

    /**
     * 累加某类未上图资源计数。
     *
     * @param unmounted 未上图统计
     * @param key       资源类型
     */
    private void countUnmounted(Map<String, Object> unmounted, String key) {
        unmounted.put(key, (Integer) unmounted.get(key) + 1);
        unmounted.put("total", (Integer) unmounted.get("total") + 1);
    }

    /**
     * 批量取机构名称，避免逐仓查库。
     *
     * @param orgIds 机构范围
     * @return 机构ID与名称映射
     */
    private Map<Long, String> orgNamesOf(Set<Long> orgIds) {
        return sysOrgMapper.selectList(new LambdaQueryWrapper<SysOrg>().in(SysOrg::getOrgId, orgIds)).stream()
                .collect(Collectors.toMap(SysOrg::getOrgId, SysOrg::getOrgName, (a, b) -> a));
    }

    /**
     * 批量取物资分类名称。
     *
     * @param materials 物资列表
     * @return 分类ID与名称映射
     */
    private Map<Long, String> categoryNamesOf(List<ResourceMaterial> materials) {
        Set<Long> categoryIds = materials.stream()
                .map(ResourceMaterial::getCategoryId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (categoryIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return categoryMapper.selectBatchIds(categoryIds).stream()
                .collect(Collectors.toMap(ResourceCategory::getCategoryId, ResourceCategory::getCategoryName,
                        (a, b) -> a));
    }

    /**
     * 物资库存预警：库存不高于阈值且阈值大于 0。
     *
     * @param material 物资
     * @return 是否预警
     */
    private boolean isMaterialWarn(ResourceMaterial material) {
        return material.getQuantity() != null && material.getWarnThreshold() != null
                && material.getWarnThreshold().compareTo(BigDecimal.ZERO) > 0
                && material.getQuantity().compareTo(material.getWarnThreshold()) <= 0;
    }

    private Map<String, Object> materialRow(ResourceMaterial material, Map<Long, String> categoryNames) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", material.getMaterialId());
        row.put("name", material.getMaterialName());
        row.put("categoryName",
                material.getCategoryId() == null ? null : categoryNames.get(material.getCategoryId()));
        row.put("spec", material.getSpec());
        row.put("quantity", material.getQuantity());
        row.put("warnThreshold", material.getWarnThreshold());
        row.put("unit", material.getUnit());
        row.put("location", material.getLocation());
        row.put("warn", isMaterialWarn(material));
        return row;
    }

    private Map<String, Object> orgRow(EmergencyOrg org) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", org.getEmergencyOrgId());
        row.put("name", org.getOrgName());
        row.put("type", org.getOrgType());
        row.put("leader", org.getLeader());
        row.put("phone", org.getPhone());
        row.put("staffCount", org.getStaffCount());
        return row;
    }

    private Map<String, Object> teamRow(RescueTeam team) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", team.getTeamId());
        row.put("name", team.getTeamName());
        row.put("type", team.getTeamType());
        row.put("leader", team.getLeader());
        row.put("phone", team.getPhone());
        row.put("peopleCount", team.getPeopleCount());
        row.put("status", team.getTeamStatus());
        row.put("location", team.getLocation());
        return row;
    }

    private Map<String, Object> vehicleRow(TransportVehicle vehicle) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", vehicle.getVehicleId());
        row.put("plate", vehicle.getPlate());
        row.put("type", vehicle.getVehicleType());
        row.put("capacity", vehicle.getCapacity());
        row.put("driver", vehicle.getDriver());
        row.put("status", vehicle.getVehicleStatus());
        row.put("location", vehicle.getLocation());
        return row;
    }

    private Map<String, Object> expertRow(EmergencyExpert expert) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", expert.getExpertId());
        row.put("name", expert.getExpertName());
        row.put("unit", expert.getUnit());
        row.put("title", expert.getTitle());
        row.put("field", expert.getField());
        row.put("phone", expert.getPhone());
        return row;
    }

    private static String iotStatus(String status) {
        if (status == null || status.isBlank()) {
            return "UNKNOWN";
        }
        return switch (status) {
            case "ONLINE", "ALARM", "OFFLINE" -> status;
            default -> "UNKNOWN";
        };
    }

    private static String iotStatusLabel(String status) {
        return switch (status) {
            case "ONLINE" -> "已接入";
            case "ALARM" -> "告警";
            case "OFFLINE" -> "离线";
            default -> "未接入";
        };
    }

    /**
     * 单仓库聚合锚点：基础档案 + 五类挂载资源明细 + 计数。
     */
    private static final class WarehouseHub {

        private final ResourceWarehouse warehouse;
        private final String orgName;
        private final List<Map<String, Object>> materials = new ArrayList<>();
        private final List<Map<String, Object>> orgs = new ArrayList<>();
        private final List<Map<String, Object>> teams = new ArrayList<>();
        private final List<Map<String, Object>> vehicles = new ArrayList<>();
        private final List<Map<String, Object>> experts = new ArrayList<>();
        private int materialWarn;

        private WarehouseHub(ResourceWarehouse warehouse, String orgName) {
            this.warehouse = warehouse;
            this.orgName = orgName;
        }

        private Map<String, Object> toMap() {
            String iotStatus = iotStatus(warehouse.getIotStatus());
            Map<String, Object> counts = new LinkedHashMap<>();
            counts.put("material", materials.size());
            counts.put("materialWarn", materialWarn);
            counts.put("org", orgs.size());
            counts.put("team", teams.size());
            counts.put("vehicle", vehicles.size());
            counts.put("expert", experts.size());
            counts.put("total", materials.size() + orgs.size() + teams.size() + vehicles.size() + experts.size());
            Map<String, Object> items = new LinkedHashMap<>();
            items.put("materials", materials);
            items.put("orgs", orgs);
            items.put("teams", teams);
            items.put("vehicles", vehicles);
            items.put("experts", experts);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("warehouseId", warehouse.getWarehouseId());
            row.put("warehouseName", warehouse.getWarehouseName());
            row.put("warehouseType", warehouse.getWarehouseType());
            row.put("orgId", warehouse.getOrgId());
            row.put("orgName", orgName);
            row.put("address", warehouse.getAddress());
            row.put("manager", warehouse.getManager());
            row.put("phone", warehouse.getPhone());
            row.put("iotStatus", iotStatus);
            row.put("iotStatusLabel", iotStatusLabel(iotStatus));
            row.put("lastSync", warehouse.getLastSync());
            row.put("lng", warehouse.getLongitude());
            row.put("lat", warehouse.getLatitude());
            row.put("warn", "ALARM".equals(iotStatus) || materialWarn > 0);
            row.put("counts", counts);
            row.put("items", items);
            return row;
        }
    }
}
