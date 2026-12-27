package com.jtzn.emergency.resource.service;

import cn.hutool.core.io.IORuntimeException;
import cn.hutool.core.text.csv.CsvReadConfig;
import cn.hutool.core.text.csv.CsvRow;
import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.sequence.BizNoGenerator;
import com.jtzn.emergency.common.approval.ApprovalCommand;
import com.jtzn.emergency.common.approval.ApprovalEngineService;
import com.jtzn.emergency.common.approval.ApprovalPort;
import com.jtzn.emergency.common.approval.ApprovalStartCommand;
import com.jtzn.emergency.common.approval.ApprovalInstance;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.resource.entity.EmergencyExpert;
import com.jtzn.emergency.resource.entity.EmergencyOrg;
import com.jtzn.emergency.resource.entity.ResourceCategory;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceStockCheck;
import com.jtzn.emergency.resource.entity.ResourceStockCheckItem;
import com.jtzn.emergency.resource.entity.ResourceStockMove;
import com.jtzn.emergency.resource.entity.ResourceTransfer;
import com.jtzn.emergency.resource.entity.ResourceTransferLog;
import com.jtzn.emergency.resource.entity.ResourceWarehouse;
import com.jtzn.emergency.resource.entity.RescueTeam;
import com.jtzn.emergency.resource.entity.TransportVehicle;
import com.jtzn.emergency.resource.integration.WarehouseIotRecord;
import com.jtzn.emergency.resource.mapper.EmergencyExpertMapper;
import com.jtzn.emergency.resource.mapper.EmergencyOrgMapper;
import com.jtzn.emergency.resource.mapper.ResourceCategoryMapper;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.mapper.ResourceStockCheckItemMapper;
import com.jtzn.emergency.resource.mapper.ResourceStockCheckMapper;
import com.jtzn.emergency.resource.mapper.ResourceStockMoveMapper;
import com.jtzn.emergency.resource.mapper.ResourceTransferLogMapper;
import com.jtzn.emergency.resource.mapper.ResourceTransferMapper;
import com.jtzn.emergency.resource.mapper.ResourceWarehouseMapper;
import com.jtzn.emergency.resource.mapper.RescueTeamMapper;
import com.jtzn.emergency.resource.mapper.TransportVehicleMapper;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 应急物资：分类、仓库、台账、出入库、调拨、盘点。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceMaterialService {

    private static final DateTimeFormatter NO_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    /** 业务时区：资源模块单号日期与业务时间统一按东八区 */
    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Shanghai");
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int MAX_IMPORT_ROWS = 200;
    private static final List<String> MATERIAL_HEADER = List.of("物资名称", "分类", "规格型号", "单位", "库存",
            "预警阈值", "仓库", "货位", "负责人", "联系方式", "是否可归还");

    private final ResourceCategoryMapper categoryMapper;
    private final ResourceWarehouseMapper warehouseMapper;
    private final SysOrgMapper orgMapper;
    private final ResourceMaterialMapper materialMapper;
    private final ResourceStockMoveMapper moveMapper;
    private final ResourceTransferMapper transferMapper;
    private final ResourceTransferLogMapper transferLogMapper;
    private final ResourceStockCheckMapper checkMapper;
    private final ResourceStockCheckItemMapper checkItemMapper;
    private final PlanEventMapper planEventMapper;
    private final ResourceSupport support;
    private final NoticeService noticeService;
    private final TemplateService templateService;
    /** 台账变更后的自动共享触发器（单向依赖，无循环） */
    private final ResourceAutoShareService autoShareService;
    private final BizNoGenerator bizNoGenerator;
    private final ApprovalPort approvalPort;
    private final com.jtzn.emergency.integration.port.LogisticsFinancePort logisticsFinancePort;

    /** 统一审批引擎（可选注入，兼容历史单测构造函数） */
    @Autowired(required = false)
    private ApprovalEngineService approvalEngineService;

    /** 台账挂载引用校验（可选注入，兼容历史单测构造函数） */
    @Autowired(required = false)
    private EmergencyOrgMapper emergencyOrgMapper;

    @Autowired(required = false)
    private RescueTeamMapper rescueTeamMapper;

    @Autowired(required = false)
    private TransportVehicleMapper transportVehicleMapper;

    @Autowired(required = false)
    private EmergencyExpertMapper emergencyExpertMapper;

    public record CheckItem(Long materialId, BigDecimal realQty) {
    }

    public record CheckCreateRequest(Long warehouseId, LocalDate checkDate, String checkMethod, String assignee,
                                     String note, List<CheckItem> items) {
    }

    // ------------------------------------------------------------------ 分类

    public List<ResourceCategory> listCategories() {
        return listCategories(false);
    }

    /**
     * 物资分类列表。
     *
     * @param includeDisabled 是否包含停用分类（管理列表传 true，业务下拉只取启用分类）
     * @return 分类列表
     */
    public List<ResourceCategory> listCategories(boolean includeDisabled) {
        return categoryMapper.selectList(new LambdaQueryWrapper<ResourceCategory>()
                .and(wrapper -> wrapper.eq(ResourceCategory::getOrgId, 0L)
                        .or().eq(ResourceCategory::getOrgId, support.currentOrgId()))
                .eq(!includeDisabled, ResourceCategory::getStatus, 1)
                .orderByAsc(ResourceCategory::getSortOrder)
                .orderByAsc(ResourceCategory::getCategoryId));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveCategory(ResourceCategory request) {
        support.assertLocalWrite();
        if (Objects.equals(request.getOrgId(), 0L) || request.getCategoryId() == null) {
            // 新增或编辑全局分类都只允许本机构自建分类
            request.setOrgId(support.currentOrgId());
        }
        if (!StringUtils.hasText(request.getCategoryName())) {
            throw new ServiceException("分类名称不能为空");
        }
        if (request.getCategoryId() == null) {
            categoryMapper.insert(request);
            return request.getCategoryId();
        }
        ResourceCategory entity = categoryMapper.selectById(request.getCategoryId());
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("全局分类只读，不能修改");
        }
        // 强制沿用原归属，封死客户端篡改 orgId 把分类搬到其他机构的可能
        request.setOrgId(entity.getOrgId());
        categoryMapper.updateById(request);
        return entity.getCategoryId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteCategory(Long id) {
        support.assertLocalWrite();
        ResourceCategory entity = categoryMapper.selectById(id);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("全局分类只读，不能删除");
        }
        long used = materialMapper.selectCount(new LambdaQueryWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getCategoryId, id));
        if (used > 0) {
            throw new ServiceException("该分类下还有物资，不能删除");
        }
        categoryMapper.deleteById(id);
    }

    // ------------------------------------------------------------------ 仓库

    public List<ResourceWarehouse> listWarehouses() {
        return warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                .in(ResourceWarehouse::getOrgId, support.readableOrgIds())
                .orderByAsc(ResourceWarehouse::getWarehouseId));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveWarehouse(ResourceWarehouse request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getWarehouseName())) {
            throw new ServiceException("仓库名称不能为空");
        }
        if (request.getArea() != null && request.getArea().compareTo(ZERO) < 0) {
            throw new ServiceException("仓库总面积不能小于0");
        }
        if (request.getUsedArea() != null && request.getUsedArea().compareTo(ZERO) < 0) {
            throw new ServiceException("已用面积不能小于0");
        }
        if (request.getArea() != null && request.getUsedArea() != null
                && request.getUsedArea().compareTo(request.getArea()) > 0) {
            throw new ServiceException("已用面积不能大于仓库总面积");
        }
        validateWarehouseCoordinate(request.getLongitude(), request.getLatitude());
        if (request.getWarehouseId() == null) {
            request.setOrgId(support.currentOrgId());
            request.setIotStatus("UNKNOWN");
            request.setLastSync(null);
            warehouseMapper.insert(request);
            return request.getWarehouseId();
        }
        ResourceWarehouse entity = requireOwnedWarehouse(request.getWarehouseId());
        // 白名单更新：不信任客户端传入的 orgId / iotStatus / lastSync
        LambdaUpdateWrapper<ResourceWarehouse> wrapper = new LambdaUpdateWrapper<ResourceWarehouse>()
                .eq(ResourceWarehouse::getWarehouseId, entity.getWarehouseId())
                .set(ResourceWarehouse::getWarehouseName, request.getWarehouseName())
                .set(ResourceWarehouse::getWarehouseType, request.getWarehouseType())
                .set(ResourceWarehouse::getManager, request.getManager())
                .set(ResourceWarehouse::getPhone, request.getPhone())
                .set(ResourceWarehouse::getAddress, request.getAddress())
                .set(ResourceWarehouse::getLongitude, request.getLongitude())
                .set(ResourceWarehouse::getLatitude, request.getLatitude())
                .set(ResourceWarehouse::getArea, request.getArea())
                .set(ResourceWarehouse::getUsedArea, request.getUsedArea())
                .set(ResourceWarehouse::getStatus, request.getStatus() == null ? entity.getStatus() : request.getStatus());
        warehouseMapper.update(null, wrapper);
        return entity.getWarehouseId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteWarehouse(Long id) {
        support.assertLocalWrite();
        requireOwnedWarehouse(id);
        long used = materialMapper.selectCount(new LambdaQueryWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getWarehouseId, id));
        if (used > 0) {
            throw new ServiceException("仓库下还有物资，不能删除");
        }
        long checks = checkMapper.selectCount(new LambdaQueryWrapper<ResourceStockCheck>()
                .eq(ResourceStockCheck::getWarehouseId, id));
        if (checks > 0) {
            throw new ServiceException("仓库已有盘点记录，不能删除");
        }
        // 仓库已成为机构、队伍、车辆、专家的统一空间锚点，仍挂载引用时禁止删除，避免产生悬挂归属
        if (emergencyOrgMapper != null && emergencyOrgMapper.selectCount(new LambdaQueryWrapper<EmergencyOrg>()
                .eq(EmergencyOrg::getWarehouseId, id)) > 0) {
            throw new ServiceException("该仓库下仍挂载有应急机构，请先调整归属后再删除");
        }
        if (rescueTeamMapper != null && rescueTeamMapper.selectCount(new LambdaQueryWrapper<RescueTeam>()
                .eq(RescueTeam::getWarehouseId, id)) > 0) {
            throw new ServiceException("该仓库下仍挂载有救援队伍，请先调整归属后再删除");
        }
        if (transportVehicleMapper != null && transportVehicleMapper.selectCount(new LambdaQueryWrapper<TransportVehicle>()
                .eq(TransportVehicle::getWarehouseId, id)) > 0) {
            throw new ServiceException("该仓库下仍挂载有运输车辆，请先调整归属后再删除");
        }
        if (emergencyExpertMapper != null && emergencyExpertMapper.selectCount(new LambdaQueryWrapper<EmergencyExpert>()
                .eq(EmergencyExpert::getWarehouseId, id)) > 0) {
            throw new ServiceException("该仓库下仍挂载有应急专家，请先调整归属后再删除");
        }
        warehouseMapper.deleteById(id);
    }

    /**
     * 仓库坐标校验：经纬度要么同时为空，要么同时非空且在合法范围内。
     *
     * @param longitude 经度
     * @param latitude  纬度
     */
    private void validateWarehouseCoordinate(BigDecimal longitude, BigDecimal latitude) {
        if (longitude == null && latitude == null) {
            return;
        }
        if (longitude == null || latitude == null
                || longitude.compareTo(new BigDecimal("-180")) < 0
                || longitude.compareTo(new BigDecimal("180")) > 0
                || latitude.compareTo(new BigDecimal("-90")) < 0
                || latitude.compareTo(new BigDecimal("90")) > 0) {
            throw new ServiceException("经纬度须成对填写且在合法范围内");
        }
    }

    /**
     * 应用仓储物联推送的实时库存：更新仓库物联状态与最近同步时间，库存有变化时生成来源为物联的流水。
     * <p>
     * 只允许接入层调用，页面表单不再提供物联状态与库存直接改写入口。
     *
     * @param orgId  数据归属机构
     * @param record 物联库存记录
     */
    @Transactional(rollbackFor = Exception.class)
    public void applyIotStock(Long orgId, WarehouseIotRecord record) {
        applyIotStock(orgId, record, "PUSH");
    }

    /**
     * 应用仓储库存变更，区分外部实时推送与手工表格导入。
     * <p>
     * 手工导入（source=IMPORT）只落库存与流水，绝不把仓库标成物联在线、也不把物资数据来源改成 IOT，
     * 避免手工补录冒充已接入物联中台。
     *
     * @param orgId  数据归属机构
     * @param record 库存记录
     * @param source 来源 PUSH / IMPORT
     */
    @Transactional(rollbackFor = Exception.class)
    public void applyIotStock(Long orgId, WarehouseIotRecord record, String source) {
        if (orgId == null || record == null) {
            throw new ServiceException("物联库存记录不能为空");
        }
        boolean manual = "IMPORT".equalsIgnoreCase(source);
        ResourceWarehouse warehouse = resolveIotWarehouse(orgId, record);
        if (warehouse == null) {
            throw new ServiceException("仓库未匹配，请先在仓库台账中维护");
        }
        if (!manual) {
            warehouse.setIotStatus("ONLINE");
        }
        warehouse.setLastSync(LocalDateTime.now(BUSINESS_ZONE).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        warehouseMapper.updateById(warehouse);
        boolean hasMaterial = record.getMaterialId() != null || StringUtils.hasText(record.getMaterialName());
        if (!hasMaterial) {
            return;
        }
        if (record.getQuantity() == null || record.getQuantity().compareTo(ZERO) < 0) {
            throw new ServiceException("库存数量不能为空或小于0");
        }
        ResourceMaterial material = resolveIotMaterial(orgId, warehouse.getWarehouseId(), record);
        if (material == null) {
            throw new ServiceException("物资未匹配");
        }
        // 加行锁重读：定位到目标物资后立即锁行，后续差额与流水都以锁内最新库存为准，
        // 否则并发推送/审批会用陈旧 quantity 覆盖别人的入库结果（lost update）。
        ResourceMaterial locked = materialMapper.selectByIdForUpdate(material.getMaterialId());
        if (locked == null || !orgId.equals(locked.getOrgId())) {
            throw new ServiceException("物资未匹配");
        }
        BigDecimal before = locked.getQuantity() == null ? ZERO : locked.getQuantity();
        BigDecimal after = record.getQuantity();
        if (after.compareTo(before) == 0) {
            return;
        }
        // 只更新库存同步涉及的字段，禁止全量 updateById 把其它字段一并回写
        LambdaUpdateWrapper<ResourceMaterial> wrapper = new LambdaUpdateWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getMaterialId, locked.getMaterialId())
                .set(ResourceMaterial::getQuantity, after);
        if (StringUtils.hasText(record.getBatchNo())) {
            wrapper.set(ResourceMaterial::getBatchNo, record.getBatchNo());
        }
        if (!manual) {
            wrapper.set(ResourceMaterial::getDataSource, "IOT");
        }
        materialMapper.update(null, wrapper);
        ResourceStockMove move = new ResourceStockMove();
        move.setOrgId(orgId);
        move.setMoveNo(nextMoveNo(orgId, manual ? "IMP-" : "IOT-"));
        move.setMoveType(after.compareTo(before) > 0 ? "IN" : "OUT");
        move.setMaterialId(locked.getMaterialId());
        move.setQuantity(after.subtract(before).abs());
        move.setBatchNo(record.getBatchNo());
        move.setWarehouseId(warehouse.getWarehouseId());
        move.setOperator(manual ? currentOperator() : "物联中台");
        move.setMoveTime(record.getOccurredAt() == null ? LocalDateTime.now(BUSINESS_ZONE) : record.getOccurredAt());
        move.setStatus("ACCEPTED");
        move.setDataSource(manual ? "IMPORT" : "IOT");
        move.setNote((manual ? "手工导表库存更新：原库存 " : "物联库存同步：原库存 ")
                + before.stripTrailingZeros().toPlainString() + locked.getUnit());
        moveMapper.insert(move);
        // 库存已实际变更并留痕，触发自动共享规则（异常内部吞掉，不影响本次库存事务）
        autoShareService.triggerOnMaterialChanged(orgId, locked.getMaterialId());
    }

    /**
     * 手工导入操作人：优先当前登录人，定时/无会话场景记为「手工导入」。
     *
     * @return 操作人展示名
     */
    private String currentOperator() {
        return SecurityUtils.getCurrentUserId().map(String::valueOf).orElse("手工导入");
    }

    private ResourceWarehouse resolveIotWarehouse(Long orgId, WarehouseIotRecord record) {
        if (record.getWarehouseId() != null) {
            ResourceWarehouse warehouse = warehouseMapper.selectById(record.getWarehouseId());
            if (warehouse == null || !orgId.equals(warehouse.getOrgId())) {
                throw new ServiceException("仓库不属于该机构");
            }
            return warehouse;
        }
        if (!StringUtils.hasText(record.getWarehouseName())) {
            throw new ServiceException("仓库不能为空");
        }
        List<ResourceWarehouse> list = warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                .eq(ResourceWarehouse::getOrgId, orgId)
                .eq(ResourceWarehouse::getWarehouseName, record.getWarehouseName().strip())
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    private ResourceMaterial resolveIotMaterial(Long orgId, Long warehouseId, WarehouseIotRecord record) {
        if (record.getMaterialId() != null) {
            ResourceMaterial material = materialMapper.selectById(record.getMaterialId());
            if (material == null || !orgId.equals(material.getOrgId())) {
                throw new ServiceException("物资不属于该机构");
            }
            if (material.getWarehouseId() != null && !warehouseId.equals(material.getWarehouseId())) {
                throw new ServiceException("物资不在该仓库");
            }
            return material;
        }
        List<ResourceMaterial> list = materialMapper.selectList(new LambdaQueryWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getOrgId, orgId)
                .eq(ResourceMaterial::getWarehouseId, warehouseId)
                .eq(ResourceMaterial::getMaterialName, record.getMaterialName().strip())
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 效期状态：未填有效期返回 NONE；已过期 EXPIRED；进入提醒窗口 EXPIRING；其余 VALID。
     */
    private String expireStateOf(ResourceMaterial item, LocalDate today) {
        if (item.getExpireDate() == null) {
            return "NONE";
        }
        LocalDate base = today == null ? LocalDate.now(BUSINESS_ZONE) : today;
        long daysLeft = ChronoUnit.DAYS.between(base, item.getExpireDate());
        int warnDays = (item.getExpireWarnDays() != null && item.getExpireWarnDays() > 0)
                ? item.getExpireWarnDays() : 30;
        if (daysLeft < 0) {
            return "EXPIRED";
        }
        if (daysLeft <= warnDays) {
            return "EXPIRING";
        }
        return "VALID";
    }

    /**
     * 对外可调拨数量：库存刨除本级自留保底数量，最低为 0；未填写自留数量时全部库存可调拨。
     */
    private BigDecimal transferableQtyOf(ResourceMaterial item) {
        BigDecimal qty = item.getQuantity() == null ? ZERO : item.getQuantity();
        if (item.getSelfReserveQty() == null || item.getSelfReserveQty().compareTo(ZERO) <= 0) {
            return qty.max(ZERO);
        }
        return qty.subtract(item.getSelfReserveQty()).max(ZERO);
    }

    // ------------------------------------------------------------------ 物资

    public List<Map<String, Object>> listMaterials(String keyword, Long categoryId, Long warehouseId, Boolean warnOnly) {
        return listMaterials(keyword, categoryId, warehouseId, warnOnly, null);
    }

    public List<Map<String, Object>> listMaterials(String keyword, Long categoryId, Long warehouseId, Boolean warnOnly,
                                                   String expireState) {
        Set<Long> orgIds = support.readableOrgIds();
        List<ResourceMaterial> list = materialMapper.selectList(new LambdaQueryWrapper<ResourceMaterial>()
                .in(ResourceMaterial::getOrgId, orgIds)
                .eq(categoryId != null, ResourceMaterial::getCategoryId, categoryId)
                .eq(warehouseId != null, ResourceMaterial::getWarehouseId, warehouseId)
                .orderByDesc(ResourceMaterial::getUpdateTime));
        Map<Long, String> categories = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(ResourceCategory::getCategoryId, ResourceCategory::getCategoryName, (a, b) -> a));
        Map<Long, String> warehouses = warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                        .in(ResourceWarehouse::getOrgId, orgIds)).stream()
                .collect(Collectors.toMap(ResourceWarehouse::getWarehouseId, ResourceWarehouse::getWarehouseName, (a, b) -> a));
        String key = keyword == null ? "" : keyword.strip();
        String expireFilter = expireState == null ? "" : expireState.strip().toUpperCase();
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Map<Long, BigDecimal> monthUsage = monthUsage(orgIds);
        return list.stream().filter(item -> {
            if (Boolean.TRUE.equals(warnOnly) && !isWarn(item)) {
                return false;
            }
            if (!expireFilter.isEmpty() && !expireFilter.equals(expireStateOf(item, today))) {
                return false;
            }
            return key.isEmpty() || contains(item.getMaterialName(), key) || contains(item.getSpec(), key)
                    || contains(item.getOwnerName(), key);
        }).map(item -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("materialId", item.getMaterialId());
            row.put("orgId", item.getOrgId());
            row.put("orgName", support.orgName(item.getOrgId()));
            row.put("categoryId", item.getCategoryId());
            row.put("categoryName", categories.getOrDefault(item.getCategoryId(), "—"));
            row.put("materialName", item.getMaterialName());
            row.put("spec", item.getSpec());
            row.put("unit", item.getUnit());
            row.put("quantity", item.getQuantity());
            row.put("warnThreshold", item.getWarnThreshold());
            row.put("warehouseId", item.getWarehouseId());
            row.put("warehouseName", warehouses.getOrDefault(item.getWarehouseId(), "—"));
            row.put("location", item.getLocation());
            row.put("ownerName", item.getOwnerName());
            row.put("ownerPhone", item.getOwnerPhone());
            row.put("batchNo", item.getBatchNo());
            String state = expireStateOf(item, today);
            Long daysLeft = item.getExpireDate() == null ? null : ChronoUnit.DAYS.between(today, item.getExpireDate());
            row.put("productionDate", item.getProductionDate());
            row.put("expireDate", item.getExpireDate());
            row.put("expireWarnDays", item.getExpireWarnDays());
            row.put("expireState", state);
            row.put("expireDaysLeft", daysLeft);
            row.put("selfReserveQty", item.getSelfReserveQty());
            row.put("transferableQty", transferableQtyOf(item));
            row.put("refPrice", item.getRefPrice());
            row.put("dataSource", item.getDataSource());
            row.put("returnable", item.getReturnable());
            row.put("monthUse", monthUsage.getOrDefault(item.getMaterialId(), ZERO));
            row.put("status", item.getStatus());
            row.put("warn", isWarn(item));
            return row;
        }).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveMaterial(ResourceMaterial request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getMaterialName())) {
            throw new ServiceException("物资名称不能为空");
        }
        if (request.getCategoryId() == null) {
            throw new ServiceException("请选择物资分类");
        }
        boolean categoryValid = listCategories().stream()
                .anyMatch(item -> item.getCategoryId().equals(request.getCategoryId()));
        if (!categoryValid) {
            throw new ServiceException("物资分类不存在");
        }
        if (request.getMaterialId() == null
                && (request.getQuantity() == null || request.getQuantity().compareTo(ZERO) < 0)) {
            throw new ServiceException("库存数量不能小于0");
        }
        if (request.getWarnThreshold() == null || request.getWarnThreshold().compareTo(ZERO) < 0) {
            throw new ServiceException("预警阈值不能小于0");
        }
        if (request.getRefPrice() != null && request.getRefPrice().compareTo(ZERO) < 0) {
            throw new ServiceException("参考单价不能小于0");
        }
        if (request.getProductionDate() != null && request.getExpireDate() != null
                && request.getExpireDate().isBefore(request.getProductionDate())) {
            throw new ServiceException("有效期不能早于生产日期");
        }
        if (request.getExpireWarnDays() != null && request.getExpireWarnDays() < 0) {
            throw new ServiceException("临期提醒天数不能小于0");
        }
        if (request.getSelfReserveQty() != null && request.getSelfReserveQty().compareTo(ZERO) < 0) {
            throw new ServiceException("本级自留数量不能小于0");
        }
        if (!StringUtils.hasText(request.getUnit())) {
            throw new ServiceException("计量单位不能为空");
        }
        if (request.getMaterialId() == null) {
            if (request.getWarehouseId() != null) {
                requireWarehouse(request.getWarehouseId());
            }
            request.setOrgId(support.currentOrgId());
            request.setDataSource("MANUAL");
            request.setStatus(Integer.valueOf(0).equals(request.getStatus()) ? 0 : 1);
            // returnable 是 NOT NULL DEFAULT 0，新增时 null 必须归一化，否则插入即报非空约束
            request.setReturnable(Integer.valueOf(1).equals(request.getReturnable()) ? 1 : 0);
            materialMapper.insert(request);
            // 仅新增且启用（status=1）的物资对外自动共享，停用物资不入共享池
            if (Integer.valueOf(1).equals(request.getStatus())) {
                autoShareService.triggerOnMaterialChanged(request.getOrgId(), request.getMaterialId());
            }
            return request.getMaterialId();
        }
        ResourceMaterial entity = requireMaterial(request.getMaterialId());
        // 编辑保留已绑定仓库：仅校验归属当前机构，不因仓库已停用拦截；新增或变更绑定才要求启用仓库
        if (request.getWarehouseId() != null) {
            if (Objects.equals(request.getWarehouseId(), entity.getWarehouseId())) {
                requireOwnedWarehouse(request.getWarehouseId());
            } else {
                requireWarehouse(request.getWarehouseId());
            }
        }
        // 既有物资严禁直接修改库存数，库存变动一律走入出库/调拨/盘点留痕。
        // 这里只条件更新可维护的台账属性：quantity / orgId / dataSource 一律不进 UPDATE 语句，
        // 否则并发入出库审批刚写入的新库存会被表单里的旧 quantity 覆盖。
        Integer status = request.getStatus() == null
                ? (entity.getStatus() == null ? 1 : entity.getStatus())
                : (Integer.valueOf(0).equals(request.getStatus()) ? 0 : 1);
        // returnable 同 status：NOT NULL 列，传 null 时保留原值，绝不向该列写 NULL
        Integer returnable = request.getReturnable() == null
                ? (entity.getReturnable() == null ? 0 : entity.getReturnable())
                : (Integer.valueOf(1).equals(request.getReturnable()) ? 1 : 0);
        LambdaUpdateWrapper<ResourceMaterial> wrapper = new LambdaUpdateWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getMaterialId, entity.getMaterialId())
                .set(ResourceMaterial::getCategoryId, request.getCategoryId())
                .set(ResourceMaterial::getMaterialName, request.getMaterialName())
                .set(ResourceMaterial::getSpec, request.getSpec())
                .set(ResourceMaterial::getUnit, request.getUnit())
                .set(ResourceMaterial::getWarnThreshold, request.getWarnThreshold())
                .set(ResourceMaterial::getWarehouseId, request.getWarehouseId())
                .set(ResourceMaterial::getLocation, request.getLocation())
                .set(ResourceMaterial::getOwnerName, request.getOwnerName())
                .set(ResourceMaterial::getOwnerPhone, request.getOwnerPhone())
                .set(ResourceMaterial::getProductionDate, request.getProductionDate())
                .set(ResourceMaterial::getExpireDate, request.getExpireDate())
                .set(ResourceMaterial::getExpireWarnDays, request.getExpireWarnDays())
                .set(ResourceMaterial::getSelfReserveQty, request.getSelfReserveQty())
                .set(ResourceMaterial::getRefPrice, request.getRefPrice())
                .set(ResourceMaterial::getReturnable, returnable)
                .set(ResourceMaterial::getStatus, status);
        if (request.getBatchNo() != null) {
            wrapper.set(ResourceMaterial::getBatchNo,
                    StringUtils.hasText(request.getBatchNo()) ? request.getBatchNo().strip() : null);
        }
        materialMapper.update(null, wrapper);
        return entity.getMaterialId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteMaterial(Long id) {
        support.assertLocalWrite();
        requireMaterial(id);
        long records = moveMapper.selectCount(new LambdaQueryWrapper<ResourceStockMove>()
                .eq(ResourceStockMove::getMaterialId, id));
        records += checkItemMapper.selectCount(new LambdaQueryWrapper<ResourceStockCheckItem>()
                .eq(ResourceStockCheckItem::getMaterialId, id));
        records += transferMapper.selectCount(new LambdaQueryWrapper<ResourceTransfer>()
                .eq(ResourceTransfer::getMaterialId, id));
        if (records > 0) {
            throw new ServiceException("该物资已有出入库、盘点或调拨记录，不能删除；如需停用请在编辑物资中将其状态设为停用");
        }
        materialMapper.deleteById(id);
    }

    /**
     * 本月使用量：已通过的出库单 + 已出库调拨，按物资汇总。
     */
    private Map<Long, BigDecimal> monthUsage(Set<Long> orgIds) {
        LocalDateTime monthStart = LocalDate.now(BUSINESS_ZONE).withDayOfMonth(1).atStartOfDay();
        Map<Long, BigDecimal> usage = new HashMap<>();
        moveMapper.selectList(new LambdaQueryWrapper<ResourceStockMove>()
                        .in(ResourceStockMove::getOrgId, orgIds)
                        .eq(ResourceStockMove::getMoveType, "OUT")
                        .eq(ResourceStockMove::getStatus, "ACCEPTED")
                        .ge(ResourceStockMove::getMoveTime, monthStart))
                .forEach(item -> usage.merge(item.getMaterialId(), BigDecimal.ONE, BigDecimal::add));
        transferMapper.selectList(new LambdaQueryWrapper<ResourceTransfer>()
                        .in(ResourceTransfer::getOrgId, orgIds)
                        .in(ResourceTransfer::getStatus, List.of("OUTBOUND", "SIGNED", "RETURNED"))
                        .ge(ResourceTransfer::getOutTime, monthStart))
                .forEach(item -> usage.merge(item.getMaterialId(), BigDecimal.ONE, BigDecimal::add));
        return usage;
    }

    public String exportMaterialsCsv() {
        List<Map<String, Object>> rows = listMaterials(null, null, null, false);
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("所属单位", "物资名称", "分类", "规格型号", "单位", "库存", "预警阈值", "仓库", "货位",
                    "负责人", "联系方式", "参考单价", "数据来源", "状态");
            for (Map<String, Object> row : rows) {
                String statusText = Integer.valueOf(0).equals(row.get("status"))
                        ? "停用" : (Boolean.TRUE.equals(row.get("warn")) ? "预警" : "正常");
                csv.writeLine(safe(row.get("orgName")), safe(row.get("materialName")), safe(row.get("categoryName")),
                        safe(row.get("spec")), safe(row.get("unit")), String.valueOf(row.get("quantity")),
                        String.valueOf(row.get("warnThreshold")), safe(row.get("warehouseName")), safe(row.get("location")),
                        safe(row.get("ownerName")), safe(row.get("ownerPhone")), safe(row.get("refPrice")),
                        dataSourceText(String.valueOf(row.get("dataSource"))), statusText);
            }
        }
        return "\uFEFF" + output;
    }

    /**
     * 可关联的事件：本机构（及可选调入机构）未闭环事件与近 90 天已闭环事件（支持事后补录）。
     *
     * @return 事件选项
     */
    public List<Map<String, Object>> listOpenEvents() {
        return listOpenEvents(null);
    }

    /**
     * 可关联的事件：包含本机构及可选调入机构的未闭环事件与近 90 天已闭环事件。
     *
     * @param targetOrgId 调入机构ID，可空
     * @return 事件选项
     */
    public List<Map<String, Object>> listOpenEvents(Long targetOrgId) {
        Set<Long> orgIds = new LinkedHashSet<>();
        orgIds.add(support.currentOrgId());
        if (targetOrgId != null) {
            orgIds.add(targetOrgId);
        }
        LocalDateTime recentSince = LocalDateTime.now(BUSINESS_ZONE).minusDays(90);
        return planEventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                        .in(PlanEvent::getOrgId, orgIds)
                        .ne(PlanEvent::getStatus, "CANCELED")
                        .and(w -> w.ne(PlanEvent::getStatus, "CLOSED")
                                .or().ge(PlanEvent::getClosedAt, recentSince)
                                .or().ge(PlanEvent::getOccurredAt, recentSince))
                        .orderByDesc(PlanEvent::getOccurredAt)
                        .last("LIMIT 200")).stream()
                .sorted((a, b) -> {
                    boolean aClosed = "CLOSED".equals(a.getStatus());
                    boolean bClosed = "CLOSED".equals(b.getStatus());
                    if (aClosed != bClosed) {
                        return Boolean.compare(aClosed, bClosed);
                    }
                    LocalDateTime ta = a.getOccurredAt() == null ? LocalDateTime.MIN : a.getOccurredAt();
                    LocalDateTime tb = b.getOccurredAt() == null ? LocalDateTime.MIN : b.getOccurredAt();
                    return tb.compareTo(ta);
                })
                .map(event -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("eventId", event.getEventId());
                    row.put("eventNo", event.getEventNo());
                    row.put("title", event.getTitle());
                    row.put("status", event.getStatus());
                    row.put("orgId", event.getOrgId());
                    row.put("orgName", support.orgName(event.getOrgId()));
                    row.put("occurredAt", event.getOccurredAt());
                    return row;
                }).toList();
    }

    // ------------------------------------------------------------------ 出入库

    public List<Map<String, Object>> listMoves(String moveType, String status, String keyword) {
        Set<Long> orgIds = support.readableOrgIds();
        List<ResourceStockMove> list = moveMapper.selectList(new LambdaQueryWrapper<ResourceStockMove>()
                .in(ResourceStockMove::getOrgId, orgIds)
                .eq(StringUtils.hasText(moveType), ResourceStockMove::getMoveType, moveType)
                .eq(StringUtils.hasText(status), ResourceStockMove::getStatus, status)
                .orderByDesc(ResourceStockMove::getCreateTime));
        Set<Long> materialIds = list.stream().map(ResourceStockMove::getMaterialId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, ResourceMaterial> materials = materialIds.isEmpty() ? Collections.emptyMap()
                : materialMapper.selectBatchIds(materialIds).stream()
                .collect(Collectors.toMap(ResourceMaterial::getMaterialId, item -> item, (a, b) -> a));
        Map<Long, String> warehouses = warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                        .in(ResourceWarehouse::getOrgId, orgIds)).stream()
                .collect(Collectors.toMap(ResourceWarehouse::getWarehouseId, ResourceWarehouse::getWarehouseName, (a, b) -> a));
        Map<Long, PlanEvent> events = eventMap(list.stream().map(ResourceStockMove::getEventId).toList());
        String key = keyword == null ? "" : keyword.strip();
        return list.stream().filter(item -> {
            ResourceMaterial material = materials.get(item.getMaterialId());
            return key.isEmpty() || contains(item.getMoveNo(), key)
                    || (material != null && contains(material.getMaterialName(), key));
        }).map(item -> {
            ResourceMaterial material = materials.get(item.getMaterialId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("moveId", item.getMoveId());
            row.put("orgId", item.getOrgId());
            row.put("moveNo", item.getMoveNo());
            row.put("moveType", item.getMoveType());
            row.put("materialId", item.getMaterialId());
            row.put("materialName", material == null ? "—" : material.getMaterialName());
            row.put("unit", material == null ? "" : material.getUnit());
            row.put("quantity", item.getQuantity());
            row.put("batchNo", item.getBatchNo());
            row.put("warehouseName", warehouses.getOrDefault(item.getWarehouseId(), "—"));
            row.put("eventId", item.getEventId());
            row.put("eventNo", eventNo(events.get(item.getEventId())));
            row.put("eventTitle", eventTitle(events.get(item.getEventId())));
            row.put("supplier", item.getSupplier());
            row.put("operator", item.getOperator());
            row.put("applicantId", item.getApplicantId());
            row.put("moveTime", item.getMoveTime());
            row.put("status", item.getStatus());
            row.put("dataSource", item.getDataSource());
            row.put("note", item.getNote());
            row.put("attachmentName", item.getAttachmentName());
            return row;
        }).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createMove(ResourceStockMove request) {
        return doCreateMove(request, false);
    }

    /**
     * 供处置方案一键发起出库申请调用：允许持有物资出库权或事件处置调度权的人员发起。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createMoveFromEvent(ResourceStockMove request) {
        return doCreateMove(request, true);
    }

    private Long doCreateMove(ResourceStockMove request, boolean allowDispatchPerm) {
        support.assertLocalWrite();
        if (!Set.of("IN", "OUT").contains(request.getMoveType())) {
            throw new ServiceException("出入库类型不正确");
        }
        String requiredPerm = "IN".equals(request.getMoveType()) ? "resource:stock:in" : "resource:stock:out";
        boolean permitted = support.hasPermission(requiredPerm)
                || (allowDispatchPerm && "OUT".equals(request.getMoveType())
                && (support.hasPermission("plan:event:push") || support.hasPermission("plan:event:generate")));
        if (!permitted) {
            throw new AccessDeniedException("IN".equals(request.getMoveType())
                    ? "当前角色没有物资入库权限" : "当前角色没有物资出库权限");
        }
        ResourceMaterial material = requireMaterial(request.getMaterialId());
        // 停用物资禁止任何出入库（含入库），避免僵尸物资被继续补货
        if (!Integer.valueOf(1).equals(material.getStatus())) {
            throw new ServiceException("该物资已停用，不能办理出入库");
        }
        requireLinkableEvent(request.getEventId(), support.currentOrgId());
        if (request.getQuantity() == null || request.getQuantity().compareTo(ZERO) <= 0) {
            throw new ServiceException("数量必须大于0");
        }
        if ("OUT".equals(request.getMoveType()) && material.getQuantity().compareTo(request.getQuantity()) < 0) {
            throw new ServiceException("库存不足，当前库存 " + material.getQuantity() + material.getUnit());
        }
        request.setOrgId(material.getOrgId());
        // 出入库必须锁定物资当前存放仓库：请求未传则沿用，传了其他仓库直接拒绝，避免库存扣错仓
        if (request.getWarehouseId() != null && material.getWarehouseId() != null
                && !Objects.equals(request.getWarehouseId(), material.getWarehouseId())) {
            throw new ServiceException("出入库仓库必须与物资当前存放仓库一致；跨仓转移请使用本机构内调拨");
        }
        Long warehouseId = request.getWarehouseId() == null ? material.getWarehouseId() : request.getWarehouseId();
        if (warehouseId != null) {
            // 校验仓库归属本机构且存在，防止把单据挂到其他机构仓库上
            requireWarehouse(warehouseId);
        }
        request.setWarehouseId(warehouseId);
        request.setOperator(support.userName());
        request.setApplicantId(support.userId());
        request.setMoveTime(request.getMoveTime() == null ? LocalDateTime.now(BUSINESS_ZONE) : request.getMoveTime());
        request.setStatus("PENDING");
        request.setMoveNo(nextMoveNo(material.getOrgId(), "IN".equals(request.getMoveType()) ? "RK-" : "CK-"));
        moveMapper.insert(request);
        boolean autoApproved = false;
        if (approvalEngineService != null) {
            ApprovalInstance inst = approvalEngineService.startInstance(ApprovalStartCommand.builder()
                    .orgId(request.getOrgId())
                    .bizType("STOCK_MOVE")
                    .bizId(request.getMoveId())
                    .bizNo(request.getMoveNo())
                    .bizTitle(moveTitleOf(request.getMoveType()) + " · " + material.getMaterialName())
                    .fromStatus("DRAFT")
                    .applicantId(request.getApplicantId())
                    .applicantName(request.getOperator())
                    .routePath("/resource/materials?tab=move&moveId=" + request.getMoveId())
                    .remark(request.getNote())
                    .build());
            autoApproved = inst != null && ApprovalEngineService.STATUS_APPROVED.equals(inst.getStatus());
        }
        if (!autoApproved) {
            notifyStockApproval(request, material);
        }
        return request.getMoveId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void approveMove(Long moveId, boolean approved, String remark) {
        support.assertLocalWrite();
        ResourceStockMove move = moveMapper.selectById(moveId);
        if (move == null || !support.currentOrgId().equals(move.getOrgId())) {
            throw new ServiceException("出入库单不存在或无权操作");
        }
        if (!"PENDING".equals(move.getStatus())) {
            throw new ServiceException("该单据已处理");
        }
        if (!approved && !StringUtils.hasText(remark)) {
            throw new ServiceException("请填写驳回原因");
        }
        if (approvalEngineService != null && approvalEngineService.hasPendingInstance("STOCK_MOVE", moveId)) {
            if (approved) {
                approvalEngineService.approveByBiz("STOCK_MOVE", moveId, remark);
            } else {
                approvalEngineService.rejectByBiz("STOCK_MOVE", moveId, remark);
            }
            return;
        }
        applyMoveDecision(move, approved, remark, true);
    }

    /**
     * 统一审批引擎回调：出入库单审批终态回写。
     */
    @Transactional(rollbackFor = Exception.class)
    public void onStockMoveApprovalDecision(Long orgId, Long moveId, String decision, String operatorName, String remark) {
        ResourceStockMove move = moveMapper.selectById(moveId);
        if (move == null || (orgId != null && !orgId.equals(move.getOrgId()))) {
            return;
        }
        if (!"PENDING".equals(move.getStatus())) {
            return;
        }
        if ("APPROVE".equals(decision) || "REJECT".equals(decision)) {
            applyMoveDecision(move, "APPROVE".equals(decision), remark, false);
        } else if ("WITHDRAW".equals(decision)) {
            String trimmedReason = StringUtils.hasText(remark) ? remark.strip() : "发起人撤回";
            moveMapper.update(null, new LambdaUpdateWrapper<ResourceStockMove>()
                    .eq(ResourceStockMove::getMoveId, moveId)
                    .eq(ResourceStockMove::getStatus, "PENDING")
                    .set(ResourceStockMove::getStatus, "CANCELLED")
                    .set(ResourceStockMove::getNote, appendRemark(move.getNote(), "撤回：" + trimmedReason)));
        }
    }

    private void applyMoveDecision(ResourceStockMove move, boolean approved, String remark, boolean writeLegacyLog) {
        Long moveId = move.getMoveId();
        // 先用「原状态 + 单据ID」做条件更新抢占单据，影响行数不为 1 说明已被他人处理，直接中止，避免重复扣加库存
        String targetStatus = approved ? "ACCEPTED" : "REJECTED";
        int claimed = moveMapper.update(null, new LambdaUpdateWrapper<ResourceStockMove>()
                .eq(ResourceStockMove::getMoveId, moveId)
                .eq(ResourceStockMove::getStatus, "PENDING")
                .set(ResourceStockMove::getStatus, targetStatus)
                .set(ResourceStockMove::getNote, appendRemark(move.getNote(), remark)));
        if (claimed != 1) {
            throw new ServiceException("该单据状态已变更，请刷新重试");
        }
        if (approved) {
            ResourceMaterial material = materialMapper.selectById(move.getMaterialId());
            if (material == null || !Objects.equals(move.getOrgId(), material.getOrgId())) {
                throw new ServiceException("物资不存在或无权操作");
            }
            // 审批时复查物资状态与关联事件，防止申请后物资被停用或事件已作废仍继续动库存
            if (!Integer.valueOf(1).equals(material.getStatus())) {
                throw new ServiceException("该物资已停用，不能审批出入库");
            }
            if (move.getEventId() != null) {
                PlanEvent event = planEventMapper.selectById(move.getEventId());
                if (event != null && "CANCELED".equals(event.getStatus())) {
                    throw new ServiceException("关联应急事件已作废，不能审批该出入库单");
                }
            }
            if ("IN".equals(move.getMoveType())) {
                if (StringUtils.hasText(move.getBatchNo())) {
                    materialMapper.addQuantityAndBatch(material.getMaterialId(), move.getQuantity(), move.getBatchNo());
                } else {
                    materialMapper.addQuantity(material.getMaterialId(), move.getQuantity());
                }
            } else {
                int updated = materialMapper.deductIfEnough(material.getMaterialId(), move.getQuantity());
                if (updated == 0) {
                    throw new ServiceException("库存不足，无法出库");
                }
                if (StringUtils.hasText(move.getBatchNo())) {
                    materialMapper.update(null, new LambdaUpdateWrapper<ResourceMaterial>()
                            .eq(ResourceMaterial::getMaterialId, material.getMaterialId())
                            .set(ResourceMaterial::getBatchNo, move.getBatchNo()));
                }
            }
            // 库存已按审批结果更新完毕，触发自动共享规则
            autoShareService.triggerOnMaterialChanged(material.getOrgId(), material.getMaterialId());
        }
        move.setStatus(targetStatus);
        move.setNote(appendRemark(move.getNote(), remark));
        if (writeLegacyLog) {
            writeStockApproval("STOCK_MOVE", move.getMoveId(), move.getMoveNo(), moveTitleOf(move.getMoveType()),
                    "PENDING", targetStatus, remark);
        }
        notifyMoveResult(move, approved);
        if (approved && "OUT".equals(move.getMoveType())) {
            // 出库生效后立即检查是否跌破预警线，缺口必须当天让管理员知道
            notifyLowStock(materialMapper.selectById(move.getMaterialId()));
        }
        log.info("出入库审批：moveId={}，approved={}", moveId, approved);
    }

    private String moveTitleOf(String moveType) {
        if ("IN".equals(moveType)) {
            return "入库单";
        }
        if ("OUT".equals(moveType)) {
            return "出库单";
        }
        return moveType + " 出入库单";
    }

    /**
     * 撤回待审批的出入库单（PENDING -> CANCELLED），不动库存。
     *
     * @param moveId 出入库单ID
     * @param reason 撤回原因（可选）
     */
    @Transactional(rollbackFor = Exception.class)
    public void cancelMove(Long moveId, String reason) {
        support.assertLocalWrite();
        ResourceStockMove move = moveMapper.selectById(moveId);
        if (move == null || !support.currentOrgId().equals(move.getOrgId())) {
            throw new ServiceException("出入库单不存在或无权操作");
        }
        if (!"PENDING".equals(move.getStatus())) {
            throw new ServiceException("只有待审批的出入库单可以撤回");
        }
        boolean isApplicant = move.getApplicantId() != null && Objects.equals(support.userId(), move.getApplicantId());
        if (!isApplicant && !support.hasPermission("resource:stock:approve")) {
            throw new AccessDeniedException("仅发起人或具备审批权限的人员可撤回该单据");
        }
        String trimmedReason = StringUtils.hasText(reason) ? reason.strip() : "发起人撤回";
        String nextNote = appendRemark(move.getNote(), "撤回：" + trimmedReason);
        int claimed = moveMapper.update(null, new LambdaUpdateWrapper<ResourceStockMove>()
                .eq(ResourceStockMove::getMoveId, moveId)
                .eq(ResourceStockMove::getStatus, "PENDING")
                .set(ResourceStockMove::getStatus, "CANCELLED")
                .set(ResourceStockMove::getNote, nextNote));
        if (claimed != 1) {
            throw new ServiceException("该单据状态已变更，请刷新重试");
        }
        if (approvalEngineService != null && approvalEngineService.hasPendingInstance("STOCK_MOVE", moveId)) {
            approvalEngineService.cancelByBiz("STOCK_MOVE", moveId, trimmedReason);
        } else {
            writeStockApproval("STOCK_MOVE", move.getMoveId(), move.getMoveNo(), moveTitleOf(move.getMoveType()),
                    "PENDING", "CANCELLED", trimmedReason);
        }
        log.info("出入库单撤回：moveId={}，operator={}", moveId, support.userName());
    }

    /**
     * 逻辑删除已驳回或已撤回的出入库废单；已通过和待审批单据严禁删除。
     *
     * @param moveId 出入库单ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteMove(Long moveId) {
        support.assertLocalWrite();
        ResourceStockMove move = moveMapper.selectById(moveId);
        if (move == null || !support.currentOrgId().equals(move.getOrgId())) {
            throw new ServiceException("出入库单不存在或无权操作");
        }
        if (!Set.of("REJECTED", "CANCELLED").contains(move.getStatus())) {
            throw new ServiceException("仅已驳回或已撤回的出入库单可删除");
        }
        boolean isApplicant = move.getApplicantId() != null && Objects.equals(support.userId(), move.getApplicantId());
        if (!isApplicant && !support.hasPermission("resource:stock:approve")) {
            throw new AccessDeniedException("仅发起人或具备审批权限的人员可删除该废单");
        }
        moveMapper.deleteById(moveId);
        log.info("出入库废单删除：moveId={}，status={}，operator={}", moveId, move.getStatus(), support.userName());
    }

    // ------------------------------------------------------------------ 调拨

    public List<Map<String, Object>> listTransfers(String status, String keyword) {
        return listTransfers(status, keyword, null);
    }

    /**
     * 调拨单查询：支持按调拨场景（本机构内 / 跨机构调出 / 跨机构调入 / 跨机构）与关键词过滤。
     *
     * @param status  单据状态，可空
     * @param keyword 关键词，可空
     * @param scope   调拨场景，可空
     * @return 调拨单行
     */
    public List<Map<String, Object>> listTransfers(String status, String keyword, String scope) {
        Set<Long> orgIds = support.readableOrgIds();
        List<ResourceTransfer> list = transferMapper.selectList(new LambdaQueryWrapper<ResourceTransfer>()
                .and(wrapper -> wrapper.in(ResourceTransfer::getOrgId, orgIds)
                        .or().in(ResourceTransfer::getToOrgId, orgIds))
                .eq(StringUtils.hasText(status), ResourceTransfer::getStatus, status)
                .orderByDesc(ResourceTransfer::getCreateTime));
        Set<Long> materialIds = list.stream().map(ResourceTransfer::getMaterialId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        // 按调拨结果集批量查物资，跨机构调入方也能看到调出方物资名称、单位和可归还标记
        Map<Long, ResourceMaterial> materials = materialIds.isEmpty() ? Collections.emptyMap()
                : materialMapper.selectBatchIds(materialIds).stream()
                .collect(Collectors.toMap(ResourceMaterial::getMaterialId, item -> item, (a, b) -> a));
        Map<Long, PlanEvent> events = eventMap(list.stream().map(ResourceTransfer::getEventId).toList());
        // 调出仓库与接收仓库合并为一次批量查询，避免逐行查库
        Set<Long> warehouseIds = new LinkedHashSet<>();
        for (ResourceTransfer item : list) {
            if (item.getFromWarehouseId() != null) {
                warehouseIds.add(item.getFromWarehouseId());
            }
            if (item.getReceiveWarehouseId() != null) {
                warehouseIds.add(item.getReceiveWarehouseId());
            }
        }
        Map<Long, String> warehouses = warehouseIds.isEmpty() ? Collections.emptyMap()
                : warehouseMapper.selectBatchIds(warehouseIds).stream()
                .collect(Collectors.toMap(ResourceWarehouse::getWarehouseId,
                        ResourceWarehouse::getWarehouseName, (a, b) -> a));
        Long currentOrg = support.currentOrgId();
        String key = keyword == null ? "" : keyword.strip();
        String scopeFilter = scope == null ? "" : scope.strip().toUpperCase(java.util.Locale.ROOT);
        return list.stream().filter(item -> {
            ResourceMaterial material = materials.get(item.getMaterialId());
            String fromWarehouseName = item.getFromWarehouseId() == null
                    ? null : warehouses.get(item.getFromWarehouseId());
            String receiveWarehouseName = item.getReceiveWarehouseId() == null
                    ? null : warehouses.get(item.getReceiveWarehouseId());
            boolean keyMatched = key.isEmpty() || contains(item.getTransferNo(), key)
                    || contains(item.getToLocation(), key) || contains(item.getFromLocation(), key)
                    || contains(fromWarehouseName, key) || contains(receiveWarehouseName, key)
                    || (material != null && contains(material.getMaterialName(), key));
            if (!keyMatched) {
                return false;
            }
            if (scopeFilter.isEmpty()) {
                return true;
            }
            String itemScope = transferScopeOf(item, currentOrg);
            return switch (scopeFilter) {
                case "INTERNAL" -> "INTERNAL".equals(itemScope);
                case "CROSS_OUT" -> "CROSS_OUT".equals(itemScope);
                case "CROSS_IN" -> "CROSS_IN".equals(itemScope);
                case "CROSS" -> !"INTERNAL".equals(itemScope);
                default -> true;
            };
        }).map(item -> {
            ResourceMaterial material = materials.get(item.getMaterialId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("transferId", item.getTransferId());
            row.put("orgId", item.getOrgId());
            row.put("fromOrgId", item.getFromOrgId() == null ? item.getOrgId() : item.getFromOrgId());
            row.put("toOrgId", item.getToOrgId() == null ? item.getOrgId() : item.getToOrgId());
            row.put("fromOrgName", support.orgName(item.getFromOrgId() == null ? item.getOrgId() : item.getFromOrgId()));
            row.put("toOrgName", support.orgName(item.getToOrgId() == null ? item.getOrgId() : item.getToOrgId()));
            row.put("transferScope", transferScopeOf(item, currentOrg));
            row.put("toMaterialId", item.getToMaterialId());
            row.put("eventId", item.getEventId());
            row.put("eventNo", eventNo(events.get(item.getEventId())));
            row.put("eventTitle", eventTitle(events.get(item.getEventId())));
            row.put("transferNo", item.getTransferNo());
            row.put("materialId", item.getMaterialId());
            row.put("materialName", material == null ? "—" : material.getMaterialName());
            row.put("unit", material == null ? "" : material.getUnit());
            row.put("returnable", material == null ? 0 : material.getReturnable());
            row.put("quantity", item.getQuantity());
            row.put("fromLocation", item.getFromLocation());
            row.put("fromWarehouseId", item.getFromWarehouseId());
            row.put("fromWarehouseName", item.getFromWarehouseId() == null
                    ? null : warehouses.get(item.getFromWarehouseId()));
            row.put("targetType", item.getTargetType());
            row.put("toLocation", item.getToLocation());
            row.put("receiveWarehouseId", item.getReceiveWarehouseId());
            row.put("receiveWarehouseName", item.getReceiveWarehouseId() == null
                    ? null : warehouses.get(item.getReceiveWarehouseId()));
            row.put("receiveLocation", item.getReceiveLocation());
            row.put("reason", item.getReason());
            row.put("priority", item.getPriority());
            row.put("applicant", item.getApplicant());
            row.put("applicantId", item.getApplicantId());
            row.put("approver", item.getApprover());
            row.put("status", item.getStatus());
            row.put("planTime", item.getPlanTime());
            row.put("logistics", item.getLogistics());
            row.put("cost", item.getCost());
            row.put("outTime", item.getOutTime());
            row.put("signTime", item.getSignTime());
            row.put("returnTime", item.getReturnTime());
            row.put("rejectReason", item.getRejectReason());
            row.put("exceptionNote", item.getExceptionNote());
            return row;
        }).toList();
    }

    /**
     * 调拨场景判定：本机构内 / 跨机构调出 / 跨机构调入 / 跨机构（上级只读视图查看下级间调拨）。
     *
     * @param item       调拨单
     * @param currentOrg 当前机构
     * @return 场景标识
     */
    private String transferScopeOf(ResourceTransfer item, Long currentOrg) {
        Long fromOrg = item.getFromOrgId() == null ? item.getOrgId() : item.getFromOrgId();
        Long toOrg = item.getToOrgId() == null ? item.getOrgId() : item.getToOrgId();
        if (Objects.equals(fromOrg, toOrg)) {
            return "INTERNAL";
        }
        if (currentOrg.equals(fromOrg)) {
            return "CROSS_OUT";
        }
        if (currentOrg.equals(toOrg)) {
            return "CROSS_IN";
        }
        return "CROSS";
    }

    /**
     * 可选的调入机构：所有启用的机构（支持跨集团、跨路段调拨）。
     */
    public List<Map<String, Object>> listTransferTargets() {
        return orgMapper.selectList(new LambdaQueryWrapper<SysOrg>()
                        .eq(SysOrg::getStatus, 1)
                        .orderByAsc(SysOrg::getOrgLevel)
                        .orderByAsc(SysOrg::getSortOrder)
                        .orderByAsc(SysOrg::getOrgId)).stream()
                .map(org -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("orgId", org.getOrgId());
                    row.put("orgName", org.getOrgName());
                    row.put("parentId", org.getParentId());
                    row.put("orgLevel", org.getOrgLevel());
                    return row;
                }).toList();
    }

    /**
     * 调入去向可选仓库：仅返回目标机构启用仓库的脱敏基础字段，不暴露负责人电话、面积、物联状态等内部信息。
     *
     * @param orgId 目标机构ID，可空表示当前机构
     * @return 仓库选项
     */
    public List<Map<String, Object>> listTransferTargetWarehouses(Long orgId) {
        support.assertLocalWrite();
        Long targetOrgId = orgId == null ? support.currentOrgId() : orgId;
        SysOrg org = orgMapper.selectById(targetOrgId);
        if (org == null || !Integer.valueOf(1).equals(org.getStatus())) {
            throw new ServiceException("目标机构不存在或已停用");
        }
        return warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                        .eq(ResourceWarehouse::getOrgId, targetOrgId)
                        .eq(ResourceWarehouse::getStatus, 1)
                        .orderByAsc(ResourceWarehouse::getWarehouseId)).stream()
                .map(warehouse -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("warehouseId", warehouse.getWarehouseId());
                    row.put("orgId", warehouse.getOrgId());
                    row.put("warehouseName", warehouse.getWarehouseName());
                    row.put("warehouseType", warehouse.getWarehouseType());
                    return row;
                }).toList();
    }

    /**
     * 可申请调入的外部物资列表：仅查询其他启用机构中启用、所属仓库启用且对外可调拨数量大于 0 的物资。
     *
     * @param keyword  物资名称关键词，可空
     * @param fromOrgId 指定调出机构ID，可空
     * @return 脱敏物资列表
     */
    public List<Map<String, Object>> listSupplyOptions(String keyword, Long fromOrgId) {
        support.assertLocalWrite();
        Long currentOrgId = support.currentOrgId();
        LambdaQueryWrapper<ResourceMaterial> wrapper = new LambdaQueryWrapper<ResourceMaterial>()
                .ne(ResourceMaterial::getOrgId, currentOrgId)
                .eq(ResourceMaterial::getStatus, 1);
        if (fromOrgId != null) {
            wrapper.eq(ResourceMaterial::getOrgId, fromOrgId);
        }
        List<ResourceMaterial> materials = materialMapper.selectList(wrapper);
        if (materials.isEmpty()) {
            return List.of();
        }
        String key = keyword == null ? "" : keyword.strip();
        Map<Long, SysOrg> orgs = orgMapper.selectList(new LambdaQueryWrapper<SysOrg>()
                        .eq(SysOrg::getStatus, 1)).stream()
                .collect(Collectors.toMap(SysOrg::getOrgId, Function.identity(), (a, b) -> a));
        Map<Long, ResourceWarehouse> warehouses = warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                        .eq(ResourceWarehouse::getStatus, 1)).stream()
                .collect(Collectors.toMap(ResourceWarehouse::getWarehouseId, Function.identity(), (a, b) -> a));
        Map<Long, String> categories = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(ResourceCategory::getCategoryId, ResourceCategory::getCategoryName,
                        (a, b) -> a));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ResourceMaterial material : materials) {
            SysOrg org = orgs.get(material.getOrgId());
            if (org == null || currentOrgId.equals(material.getOrgId())) {
                continue;
            }
            if (material.getWarehouseId() != null && !warehouses.containsKey(material.getWarehouseId())) {
                continue;
            }
            BigDecimal available = transferableQtyOf(material);
            if (available.compareTo(ZERO) <= 0) {
                continue;
            }
            if (!key.isEmpty() && !contains(material.getMaterialName(), key)
                    && !contains(material.getSpec(), key) && !contains(org.getOrgName(), key)) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("materialId", material.getMaterialId());
            row.put("orgId", material.getOrgId());
            row.put("orgName", org.getOrgName());
            row.put("materialName", material.getMaterialName());
            row.put("categoryName", categories.getOrDefault(material.getCategoryId(), "—"));
            row.put("unit", material.getUnit());
            row.put("location", material.getLocation());
            row.put("warehouseId", material.getWarehouseId());
            row.put("warehouseName", material.getWarehouseId() == null
                    ? null : warehouses.containsKey(material.getWarehouseId())
                    ? warehouses.get(material.getWarehouseId()).getWarehouseName() : null);
            row.put("availableQty", available);
            rows.add(row);
        }
        return rows;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createTransfer(ResourceTransfer request) {
        support.assertLocalWrite();
        Long currentOrgId = support.currentOrgId();
        Long requestedFromOrgId = request.getFromOrgId();
        boolean inboundRequest = requestedFromOrgId != null && !requestedFromOrgId.equals(currentOrgId);
        Long fromOrg = inboundRequest ? requestedFromOrgId : currentOrgId;
        Long toOrg = inboundRequest ? currentOrgId : (request.getToOrgId() == null ? currentOrgId : request.getToOrgId());
        ResourceMaterial material = materialMapper.selectById(request.getMaterialId());
        if (material == null || !fromOrg.equals(material.getOrgId())) {
            if (inboundRequest) {
                throw new ServiceException("物资不存在或不属于调出机构");
            }
            throw new ServiceException("物资不存在或无权操作");
        }
        if (!Integer.valueOf(1).equals(material.getStatus())) {
            throw new ServiceException("该物资已停用，不能发起调拨");
        }
        ResourceWarehouse sourceWarehouse = null;
        if (material.getWarehouseId() != null) {
            sourceWarehouse = warehouseMapper.selectById(material.getWarehouseId());
            if (sourceWarehouse == null || !Integer.valueOf(1).equals(sourceWarehouse.getStatus())) {
                throw new ServiceException("该物资所属仓库已停用，不能发起调拨");
            }
        }
        if (request.getQuantity() == null || request.getQuantity().compareTo(ZERO) <= 0) {
            throw new ServiceException("调拨数量必须大于0");
        }
        if (request.getCost() != null && request.getCost().compareTo(ZERO) < 0) {
            throw new ServiceException("调拨成本不能小于0");
        }
        // 去向类型归一：显式传入须合法，未传入时按是否指定接收仓库兼容历史调用
        String targetType = normalizeTargetType(request);
        request.setTargetType(targetType);
        if ("WAREHOUSE".equals(targetType)) {
            if (request.getReceiveWarehouseId() == null) {
                throw new ServiceException("请选择调入仓库");
            }
            ResourceWarehouse targetWarehouse = warehouseMapper.selectById(request.getReceiveWarehouseId());
            if (targetWarehouse == null || !Integer.valueOf(1).equals(targetWarehouse.getStatus())
                    || !toOrg.equals(targetWarehouse.getOrgId())) {
                throw new ServiceException("调入仓库不存在、已停用或不属于调入机构");
            }
            if (Objects.equals(fromOrg, toOrg) && material.getWarehouseId() != null
                    && Objects.equals(material.getWarehouseId(), targetWarehouse.getWarehouseId())) {
                throw new ServiceException("本机构内调拨的目标仓库不能与来源仓库相同");
            }
            String receiveLocation = StringUtils.hasText(request.getReceiveLocation())
                    ? request.getReceiveLocation().strip() : null;
            request.setReceiveLocation(receiveLocation);
            // 展示用去向：仓库名，带目标货位时追加货位
            request.setToLocation(StringUtils.hasText(receiveLocation)
                    ? targetWarehouse.getWarehouseName() + " · " + receiveLocation
                    : targetWarehouse.getWarehouseName());
        } else {
            request.setReceiveWarehouseId(null);
            request.setReceiveLocation(null);
            if (!StringUtils.hasText(request.getToLocation())) {
                throw new ServiceException("请填写具体调入地点");
            }
            request.setToLocation(request.getToLocation().strip());
        }
        if (inboundRequest) {
            SysOrg fromOrgEntity = orgMapper.selectById(fromOrg);
            if (fromOrgEntity == null || !Integer.valueOf(1).equals(fromOrgEntity.getStatus())) {
                throw new ServiceException("调出机构不存在或已停用");
            }
            BigDecimal transferable = transferableQtyOf(material);
            if (request.getQuantity().compareTo(transferable) > 0) {
                throw new ServiceException("超出对外可调拨数量（当前可调拨 " + decimal(transferable)
                        + material.getUnit() + "）");
            }
            request.setToOrgId(currentOrgId);
            requireLinkableEvent(request.getEventId(), fromOrg);
        } else {
            BigDecimal stock = material.getQuantity() == null ? ZERO : material.getQuantity();
            if (stock.compareTo(request.getQuantity()) < 0) {
                throw new ServiceException("库存不足，当前库存 " + material.getQuantity() + material.getUnit());
            }
            // 跨机构调拨时刨除本级自留保底数量；未填写自留数量或本机构内部调拨保持原逻辑
            if (!fromOrg.equals(toOrg) && material.getSelfReserveQty() != null
                    && material.getSelfReserveQty().compareTo(ZERO) > 0) {
                BigDecimal transferable = transferableQtyOf(material);
                if (request.getQuantity().compareTo(transferable) > 0) {
                    throw new ServiceException("超出对外可调拨数量（当前库存 " + material.getQuantity()
                            + "，本级自留 " + material.getSelfReserveQty()
                            + "，可调拨 " + transferable + material.getUnit() + "）");
                }
            }
            SysOrg targetOrg = orgMapper.selectById(toOrg);
            if (targetOrg == null || !Integer.valueOf(1).equals(targetOrg.getStatus())) {
                throw new ServiceException("调入机构不存在或已停用");
            }
            requireLinkableEvent(request.getEventId(), toOrg);
        }
        request.setOrgId(fromOrg);
        request.setFromOrgId(fromOrg);
        request.setToOrgId(toOrg);
        request.setFromWarehouseId(material.getWarehouseId());
        request.setFromLocation(sourceWarehouse == null ? material.getLocation()
                : sourceWarehouse.getWarehouseName()
                + (StringUtils.hasText(material.getLocation()) ? " · " + material.getLocation().strip() : ""));
        request.setApplicant(support.userName());
        request.setApplicantId(support.userId());
        request.setStatus("PENDING");
        request.setTransferNo(nextTransferNo(fromOrg));
        request.setPriority(StringUtils.hasText(request.getPriority()) ? request.getPriority() : "NORMAL");
        transferMapper.insert(request);
        appendTransferLog(request, "CREATE", inboundRequest ? "提交外部调入申请" : "提交调拨申请");
        boolean autoApproved = false;
        if (approvalEngineService != null) {
            ApprovalInstance inst = approvalEngineService.startInstance(ApprovalStartCommand.builder()
                    .orgId(fromOrg)
                    .bizType("STOCK_TRANSFER")
                    .bizId(request.getTransferId())
                    .bizNo(request.getTransferNo())
                    .bizTitle((Objects.equals(fromOrg, toOrg) ? "本机构内调拨 · " : "跨机构调拨 · ")
                            + material.getMaterialName())
                    .fromStatus("DRAFT")
                    .applicantId(request.getApplicantId())
                    .applicantName(request.getApplicant())
                    .routePath("/resource/materials?tab=transfer&transferId=" + request.getTransferId())
                    .remark(request.getReason())
                    .build());
            autoApproved = inst != null && ApprovalEngineService.STATUS_APPROVED.equals(inst.getStatus());
        }
        if (!autoApproved) {
            notifyTransferApproval(request, material);
        }
        return request.getTransferId();
    }

    /**
     * 归一调拨去向类型：显式传入仅允许 WAREHOUSE / LOCATION，未传入按是否指定接收仓库兼容历史调用。
     *
     * @param request 调拨请求
     * @return 去向类型
     */
    private String normalizeTargetType(ResourceTransfer request) {
        if (StringUtils.hasText(request.getTargetType())) {
            String normalized = request.getTargetType().strip().toUpperCase(java.util.Locale.ROOT);
            if (!Set.of("WAREHOUSE", "LOCATION").contains(normalized)) {
                throw new ServiceException("请选择正确的调入去向类型");
            }
            return normalized;
        }
        return request.getReceiveWarehouseId() != null ? "WAREHOUSE" : "LOCATION";
    }

    @Transactional(rollbackFor = Exception.class)
    public void approveTransfer(Long id, boolean approved, String reason) {
        support.assertLocalWrite();
        ResourceTransfer transfer = requireOutboundTransfer(id);
        if (!"PENDING".equals(transfer.getStatus())) {
            throw new ServiceException("该调拨单已处理");
        }
        if (!approved && !StringUtils.hasText(reason)) {
            throw new ServiceException("请填写驳回原因");
        }
        if (approvalEngineService != null && approvalEngineService.hasPendingInstance("STOCK_TRANSFER", id)) {
            if (approved) {
                approvalEngineService.approveByBiz("STOCK_TRANSFER", id, reason);
            } else {
                approvalEngineService.rejectByBiz("STOCK_TRANSFER", id, reason);
            }
            return;
        }
        applyTransferDecision(transfer, approved, support.userName(), reason, true);
    }

    /**
     * 统一审批引擎回调：调拨单审批终态回写。
     */
    @Transactional(rollbackFor = Exception.class)
    public void onStockTransferApprovalDecision(Long orgId, Long transferId, String decision, String operatorName, String remark) {
        ResourceTransfer transfer = transferMapper.selectById(transferId);
        if (transfer == null || !"PENDING".equals(transfer.getStatus())) {
            return;
        }
        Long fromOrg = transfer.getFromOrgId() == null ? transfer.getOrgId() : transfer.getFromOrgId();
        if (orgId != null && !orgId.equals(fromOrg)) {
            return;
        }
        if ("APPROVE".equals(decision) || "REJECT".equals(decision)) {
            String approver = StringUtils.hasText(operatorName) ? operatorName : support.userName();
            applyTransferDecision(transfer, "APPROVE".equals(decision), approver, remark, false);
        } else if ("WITHDRAW".equals(decision)) {
            String note = StringUtils.hasText(remark) ? remark.strip() : "申请人撤回";
            int claimed = transferMapper.update(null, new LambdaUpdateWrapper<ResourceTransfer>()
                    .eq(ResourceTransfer::getTransferId, transferId)
                    .eq(ResourceTransfer::getStatus, "PENDING")
                    .set(ResourceTransfer::getStatus, "CANCELLED")
                    .set(ResourceTransfer::getRejectReason, note));
            if (claimed == 1) {
                transfer.setStatus("CANCELLED");
                transfer.setRejectReason(note);
                appendTransferLog(transfer, "CANCEL", "取消调拨：" + note);
            }
        }
    }

    private void applyTransferDecision(ResourceTransfer transfer, boolean approved, String approverName,
                                       String reason, boolean writeLegacyLog) {
        Long id = transfer.getTransferId();
        String targetStatus = approved ? "APPROVED" : "REJECTED";
        LambdaUpdateWrapper<ResourceTransfer> claim = new LambdaUpdateWrapper<ResourceTransfer>()
                .eq(ResourceTransfer::getTransferId, id)
                .eq(ResourceTransfer::getStatus, "PENDING")
                .set(ResourceTransfer::getStatus, targetStatus);
        if (approved) {
            claim.set(ResourceTransfer::getApprover, approverName);
        } else {
            claim.set(ResourceTransfer::getRejectReason, reason);
        }
        int claimed = transferMapper.update(null, claim);
        if (claimed != 1) {
            throw new ServiceException("该调拨单状态已变更，请刷新后重试");
        }
        transfer.setStatus(targetStatus);
        if (approved) {
            transfer.setApprover(approverName);
        } else {
            transfer.setRejectReason(reason);
        }
        appendTransferLog(transfer, approved ? "APPROVE" : "REJECT",
                approved ? "审批通过" : "驳回：" + reason);
        if (writeLegacyLog) {
            writeTransferApproval(transfer, approved ? "APPROVE" : "REJECT", "PENDING", transfer.getStatus(), reason);
        }
        notifyTransferResult(transfer, approved);
    }

    @Transactional(rollbackFor = Exception.class)
    public void outboundTransfer(Long id) {
        support.assertLocalWrite();
        ResourceTransfer transfer = requireOutboundTransfer(id);
        if (!"APPROVED".equals(transfer.getStatus())) {
            throw new ServiceException("调拨单尚未审批通过");
        }
        ResourceMaterial material = requireMaterial(transfer.getMaterialId());
        if (!Integer.valueOf(1).equals(material.getStatus())) {
            throw new ServiceException("该物资已停用，不能调拨出库");
        }
        assertEventActive(transfer.getEventId());
        // 先按原状态抢占单据，避免双击/并发导致同一张调拨单被扣两次库存
        claimTransferStatus(transfer, "APPROVED", "OUTBOUND");
        Long fromOrg = transfer.getFromOrgId() == null ? transfer.getOrgId() : transfer.getFromOrgId();
        Long toOrg = transfer.getToOrgId() == null ? transfer.getOrgId() : transfer.getToOrgId();
        if (!Objects.equals(fromOrg, toOrg)) {
            // 跨机构调拨出库复查本级自留保底线，防止申请后自留数量上调或库存被并发扣减击穿保底
            int updated = materialMapper.deductRespectingReserve(material.getMaterialId(), transfer.getQuantity());
            if (updated == 0) {
                ResourceMaterial latest = materialMapper.selectById(material.getMaterialId());
                BigDecimal stock = latest == null || latest.getQuantity() == null ? ZERO : latest.getQuantity();
                if (latest == null || stock.compareTo(transfer.getQuantity()) < 0) {
                    throw new ServiceException("库存不足，无法出库");
                }
                BigDecimal reserve = latest.getSelfReserveQty() == null ? ZERO : latest.getSelfReserveQty();
                throw new ServiceException("扣减后将低于本级自留数量 " + decimal(reserve)
                        + (StringUtils.hasText(latest.getUnit()) ? latest.getUnit() : "") + "，无法出库");
            }
        } else {
            int updated = materialMapper.deductIfEnough(material.getMaterialId(), transfer.getQuantity());
            if (updated == 0) {
                throw new ServiceException("库存不足，无法出库");
            }
        }
        transfer.setOutTime(LocalDateTime.now(BUSINESS_ZONE));
        transferMapper.updateById(transfer);
        appendTransferLog(transfer, "OUTBOUND", "调拨出库");
        notifyTransferSign(transfer, material);
        // 调出方库存已扣减，触发调出机构自动共享规则
        autoShareService.triggerOnMaterialChanged(material.getOrgId(), material.getMaterialId());
        notifyLowStock(materialMapper.selectById(material.getMaterialId()));
        // 物流/财务标准端口：模拟同步调拨出库结果，不阻断主流程
        syncTransferToLogistics(transfer, material);
    }

    /**
     * 取消未出库的调拨单（PENDING / APPROVED -> CANCELLED）。
     *
     * @param id     调拨单ID
     * @param reason 取消原因
     */
    @Transactional(rollbackFor = Exception.class)
    public void cancelTransfer(Long id, String reason) {
        support.assertLocalWrite();
        ResourceTransfer transfer = requireTransfer(id);
        String oldStatus = transfer.getStatus();
        if (!Set.of("PENDING", "APPROVED").contains(oldStatus)) {
            throw new ServiceException("只有待审批或已审批未出库的调拨单可以取消");
        }
        Long currentOrg = support.currentOrgId();
        Long fromOrg = transfer.getFromOrgId() == null ? transfer.getOrgId() : transfer.getFromOrgId();
        Long toOrg = transfer.getToOrgId() == null ? transfer.getOrgId() : transfer.getToOrgId();
        boolean fromOperator = currentOrg.equals(fromOrg);
        boolean inboundApplicant = "PENDING".equals(oldStatus) && currentOrg.equals(toOrg)
                && Objects.equals(support.userId(), transfer.getApplicantId());
        if (!fromOperator && !inboundApplicant) {
            throw new ServiceException("仅调出机构或调入机构原申请人可以取消该调拨单");
        }
        String note = StringUtils.hasText(reason) ? reason.strip() : "申请人取消";
        // 按真实原状态原子抢占，防止与出库并发时把已出库单据覆盖成已取消
        int claimed = transferMapper.update(null, new LambdaUpdateWrapper<ResourceTransfer>()
                .eq(ResourceTransfer::getTransferId, transfer.getTransferId())
                .eq(ResourceTransfer::getStatus, oldStatus)
                .set(ResourceTransfer::getStatus, "CANCELLED")
                .set(ResourceTransfer::getRejectReason, note));
        if (claimed != 1) {
            throw new ServiceException("调拨单状态已变化，请刷新后重试");
        }
        transfer.setStatus("CANCELLED");
        transfer.setRejectReason(note);
        appendTransferLog(transfer, "CANCEL", "取消调拨：" + note);
        if (approvalEngineService != null && "PENDING".equals(oldStatus)
                && approvalEngineService.hasPendingInstance("STOCK_TRANSFER", transfer.getTransferId())) {
            approvalEngineService.cancelByBiz("STOCK_TRANSFER", transfer.getTransferId(), note);
        } else {
            writeTransferApproval(transfer, "CANCEL", oldStatus, "CANCELLED", note);
        }
    }

    /**
     * 已出库调拨单拒收或退回出库：回滚调出方库存并标记为 REJECTED。
     *
     * @param id     调拨单ID
     * @param reason 拒收/退回原因
     */
    @Transactional(rollbackFor = Exception.class)
    public void rejectTransferOutbound(Long id, String reason) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(reason)) {
            throw new ServiceException("请填写拒收或退回原因");
        }
        ResourceTransfer transfer = requireTransfer(id);
        if (!"OUTBOUND".equals(transfer.getStatus())) {
            throw new ServiceException("只有已出库待签收的调拨单可以拒收或退回");
        }
        Long current = support.currentOrgId();
        Long fromOrg = transfer.getFromOrgId() == null ? transfer.getOrgId() : transfer.getFromOrgId();
        Long toOrg = transfer.getToOrgId() == null ? transfer.getOrgId() : transfer.getToOrgId();
        boolean canToReject = current.equals(toOrg) && support.hasPermission("resource:transfer:sign");
        boolean canFromRecall = current.equals(fromOrg) && support.hasPermission("resource:transfer:outbound");
        if (!canToReject && !canFromRecall) {
            throw new AccessDeniedException("当前机构或角色无权拒收/退回该出库单");
        }
        // 先抢占单据状态再回滚库存，防止重复点击把库存加回两次
        claimTransferStatus(transfer, "OUTBOUND", "REJECTED");
        materialMapper.addQuantity(transfer.getMaterialId(), transfer.getQuantity());
        autoShareService.triggerOnMaterialChanged(fromOrg, transfer.getMaterialId());
        String note = reason.strip();
        transfer.setRejectReason(note);
        transferMapper.updateById(transfer);
        appendTransferLog(transfer, "REJECT_OUTBOUND", "拒收/退回出库并回滚库存：" + note);
        notifyTransferResult(transfer, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public void signTransfer(Long id) {
        signTransfer(id, null, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void signTransfer(Long id, Long receiveWarehouseId, String receiveLocation) {
        support.assertLocalWrite();
        ResourceTransfer transfer = requireInboundTransfer(id);
        if (!"OUTBOUND".equals(transfer.getStatus())) {
            throw new ServiceException("请先完成调拨出库");
        }
        Long fromOrg = transfer.getFromOrgId() == null ? transfer.getOrgId() : transfer.getFromOrgId();
        Long toOrg = transfer.getToOrgId() == null ? transfer.getOrgId() : transfer.getToOrgId();
        // 去向判定：新单严格按 targetType 分流，未带 targetType 的极老历史跨机构单兼容走入库
        boolean toWarehouse = "WAREHOUSE".equals(transfer.getTargetType())
                || (transfer.getTargetType() == null && !Objects.equals(fromOrg, toOrg));
        // 先抢占状态，避免重复签收导致调入方库存被加两次
        claimTransferStatus(transfer, "OUTBOUND", "SIGNED");
        String signRemark;
        if (toWarehouse) {
            Long effectiveWarehouseId = receiveWarehouseId != null
                    ? receiveWarehouseId : transfer.getReceiveWarehouseId();
            if (effectiveWarehouseId == null) {
                throw new ServiceException("请选择接收仓库");
            }
            ResourceWarehouse warehouse = requireWarehouse(effectiveWarehouseId);
            if (Objects.equals(fromOrg, toOrg)) {
                ResourceMaterial source = materialMapper.selectById(transfer.getMaterialId());
                if (source != null && source.getWarehouseId() != null
                        && Objects.equals(source.getWarehouseId(), effectiveWarehouseId)) {
                    throw new ServiceException("目标接收仓库不能与来源仓库相同");
                }
            }
            transfer.setReceiveWarehouseId(effectiveWarehouseId);
            // 货位入参为 null 时保留原货位，传空白串时显式清空，保证单据与入库台账口径一致
            if (receiveLocation != null) {
                transfer.setReceiveLocation(StringUtils.hasText(receiveLocation) ? receiveLocation.strip() : null);
            }
            String finalReceiveLocation = transfer.getReceiveLocation();
            transfer.setToLocation(StringUtils.hasText(finalReceiveLocation)
                    ? warehouse.getWarehouseName() + " · " + finalReceiveLocation
                    : warehouse.getWarehouseName());
            receiveIntoOrg(transfer, toOrg);
            // 调出端已在出库时触发；这里只对调入机构新增/累加的物资再触发一次
            autoShareService.triggerOnMaterialChanged(toOrg, transfer.getToMaterialId());
            signRemark = "调入方签收至仓库「" + warehouse.getWarehouseName() + "」";
        } else {
            // 现场直供：不入仓库台账，去向保持具体地点
            transfer.setReceiveWarehouseId(null);
            transfer.setToMaterialId(null);
            signRemark = "调入方现场签收（直达地点：" + transfer.getToLocation() + "）";
        }
        transfer.setSignTime(LocalDateTime.now(BUSINESS_ZONE));
        transferMapper.updateById(transfer);
        appendTransferLog(transfer, "SIGN", signRemark);
    }

    @Transactional(rollbackFor = Exception.class)
    public void returnTransfer(Long id) {
        support.assertLocalWrite();
        ResourceTransfer transfer = requireInboundTransfer(id);
        if (!"SIGNED".equals(transfer.getStatus())) {
            throw new ServiceException("只有已签收的调拨单可以归还");
        }
        Long toOrg = transfer.getToOrgId() == null ? transfer.getOrgId() : transfer.getToOrgId();
        ResourceMaterial source = materialMapper.selectById(transfer.getMaterialId());
        if (source == null) {
            throw new ServiceException("调出物资不存在");
        }
        if (!Integer.valueOf(1).equals(source.getReturnable())) {
            throw new ServiceException("该物资为消耗品，不需要归还");
        }
        if ("WAREHOUSE".equals(transfer.getTargetType()) && transfer.getToMaterialId() == null) {
            throw new ServiceException("调入物资台账不存在，无法归还");
        }
        // 已入目标仓库台账（本机构内移库或跨机构入库）走双向调账；现场直供未入账则直接恢复调出方库存
        ResourceMaterial inbound = null;
        if (transfer.getToMaterialId() != null) {
            inbound = materialMapper.selectById(transfer.getToMaterialId());
            if (inbound == null || !toOrg.equals(inbound.getOrgId())) {
                throw new ServiceException("目标仓库物资不存在，无法归还");
            }
        }
        // 先抢占状态再动库存，避免重复归还把库存加回两次
        claimTransferStatus(transfer, "SIGNED", "RETURNED");
        if (inbound == null) {
            materialMapper.addQuantity(source.getMaterialId(), transfer.getQuantity());
        } else {
            int deducted = materialMapper.deductIfEnough(inbound.getMaterialId(), transfer.getQuantity());
            if (deducted == 0) {
                throw new ServiceException("目标仓库库存不足，无法归还");
            }
            materialMapper.addQuantity(source.getMaterialId(), transfer.getQuantity());
            ResourceMaterial latestInbound = materialMapper.selectById(inbound.getMaterialId());
            notifyLowStock(latestInbound != null ? latestInbound : inbound);
            autoShareService.triggerOnMaterialChanged(toOrg, inbound.getMaterialId());
        }
        transfer.setReturnTime(LocalDateTime.now(BUSINESS_ZONE));
        transferMapper.updateById(transfer);
        appendTransferLog(transfer, "RETURN", "物资归还");
        // 调出方库存已恢复，触发调出机构自动共享规则
        autoShareService.triggerOnMaterialChanged(source.getOrgId(), source.getMaterialId());
    }

    /**
     * 跨机构签收：在调入机构创建或累加物资。
     *
     * @param transfer 调拨单
     * @param toOrgId  调入机构
     */
    private void receiveIntoOrg(ResourceTransfer transfer, Long toOrgId) {
        ResourceMaterial source = materialMapper.selectById(transfer.getMaterialId());
        if (source == null) {
            throw new ServiceException("调出物资不存在");
        }
        LambdaQueryWrapper<ResourceMaterial> query = new LambdaQueryWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getOrgId, toOrgId)
                .eq(ResourceMaterial::getMaterialName, source.getMaterialName())
                .eq(ResourceMaterial::getStatus, 1);
        if (StringUtils.hasText(source.getSpec())) {
            query.eq(ResourceMaterial::getSpec, source.getSpec());
        } else {
            query.and(w -> w.isNull(ResourceMaterial::getSpec).or().eq(ResourceMaterial::getSpec, ""));
        }
        if (transfer.getReceiveWarehouseId() != null) {
            query.eq(ResourceMaterial::getWarehouseId, transfer.getReceiveWarehouseId());
        }
        ResourceMaterial existing = materialMapper.selectOne(query.last("LIMIT 1"));
        if (existing != null) {
            materialMapper.addQuantity(existing.getMaterialId(), transfer.getQuantity());
            transfer.setToMaterialId(existing.getMaterialId());
            return;
        }
        Long targetWarehouseId = transfer.getReceiveWarehouseId();
        if (targetWarehouseId == null) {
            ResourceWarehouse warehouse = warehouseMapper.selectOne(new LambdaQueryWrapper<ResourceWarehouse>()
                    .eq(ResourceWarehouse::getOrgId, toOrgId)
                    .eq(ResourceWarehouse::getStatus, 1)
                    .orderByAsc(ResourceWarehouse::getWarehouseId)
                    .last("LIMIT 1"));
            targetWarehouseId = warehouse == null ? null : warehouse.getWarehouseId();
            transfer.setReceiveWarehouseId(targetWarehouseId);
        }
        ResourceMaterial target = new ResourceMaterial();
        target.setOrgId(toOrgId);
        target.setCategoryId(resolveCategoryId(source.getCategoryId(), toOrgId));
        target.setMaterialName(source.getMaterialName());
        target.setSpec(source.getSpec());
        target.setUnit(source.getUnit());
        target.setQuantity(transfer.getQuantity());
        target.setWarnThreshold(ZERO);
        target.setWarehouseId(targetWarehouseId);
        // 入库货位与单据货位保持一致，未填货位时保持为空，避免写入占位文案造成口径不一致
        target.setLocation(transfer.getReceiveLocation());
        target.setOwnerName(support.userName());
        target.setBatchNo(transfer.getTransferNo());
        target.setDataSource("TRANSFER");
        target.setReturnable(source.getReturnable());
        target.setRefPrice(source.getRefPrice());
        target.setStatus(1);
        materialMapper.insert(target);
        transfer.setToMaterialId(target.getMaterialId());
    }

    private Long resolveCategoryId(Long categoryId, Long toOrgId) {
        ResourceCategory category = categoryMapper.selectById(categoryId);
        if (category == null || Objects.equals(category.getOrgId(), 0L)
                || toOrgId.equals(category.getOrgId())) {
            return categoryId;
        }
        ResourceCategory global = categoryMapper.selectOne(new LambdaQueryWrapper<ResourceCategory>()
                .eq(ResourceCategory::getOrgId, 0L)
                .eq(ResourceCategory::getCategoryName, category.getCategoryName())
                .last("LIMIT 1"));
        if (global != null) {
            return global.getCategoryId();
        }
        ResourceCategory first = categoryMapper.selectOne(new LambdaQueryWrapper<ResourceCategory>()
                .eq(ResourceCategory::getOrgId, 0L)
                .orderByAsc(ResourceCategory::getCategoryId)
                .last("LIMIT 1"));
        return first == null ? categoryId : first.getCategoryId();
    }

    // ------------------------------------------------------------------ 盘点

    public List<Map<String, Object>> listChecks(String status) {
        Set<Long> orgIds = support.readableOrgIds();
        List<ResourceStockCheck> list = checkMapper.selectList(new LambdaQueryWrapper<ResourceStockCheck>()
                .in(ResourceStockCheck::getOrgId, orgIds)
                .eq(StringUtils.hasText(status), ResourceStockCheck::getStatus, status)
                .orderByDesc(ResourceStockCheck::getCreateTime));
        Map<Long, String> warehouses = warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                        .in(ResourceWarehouse::getOrgId, orgIds)).stream()
                .collect(Collectors.toMap(ResourceWarehouse::getWarehouseId, ResourceWarehouse::getWarehouseName, (a, b) -> a));
        Map<Long, List<ResourceStockCheckItem>> itemsByCheck = list.isEmpty()
                ? Map.of()
                : checkItemMapper.selectList(new LambdaQueryWrapper<ResourceStockCheckItem>()
                        .in(ResourceStockCheckItem::getCheckId,
                                list.stream().map(ResourceStockCheck::getCheckId).toList())).stream()
                        .collect(Collectors.groupingBy(ResourceStockCheckItem::getCheckId));
        return list.stream().map(item -> {
            List<ResourceStockCheckItem> items = itemsByCheck.getOrDefault(item.getCheckId(), List.of());
            long diffCount = items.stream().filter(row -> row.getDiffQty().compareTo(ZERO) != 0).count();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("checkId", item.getCheckId());
            row.put("orgId", item.getOrgId());
            row.put("checkNo", item.getCheckNo());
            row.put("warehouseId", item.getWarehouseId());
            row.put("warehouseName", warehouses.getOrDefault(item.getWarehouseId(), "—"));
            row.put("checkDate", item.getCheckDate());
            row.put("checkMethod", item.getCheckMethod());
            row.put("checker", item.getChecker());
            row.put("assignee", item.getAssignee());
            row.put("status", item.getStatus());
            row.put("approver", item.getApprover());
            row.put("approvedAt", item.getApprovedAt());
            row.put("note", item.getNote());
            row.put("itemCount", items.size());
            row.put("diffCount", diffCount);
            return row;
        }).toList();
    }

    public Map<String, Object> checkDetail(Long checkId) {
        ResourceStockCheck check = checkMapper.selectById(checkId);
        if (check == null || !support.readableOrgIds().contains(check.getOrgId())) {
            throw new ServiceException("盘点单不存在");
        }
        check.setWarehouseName(warehouseName(check.getWarehouseId()));
        List<ResourceStockCheckItem> items = checkItemMapper.selectList(
                new LambdaQueryWrapper<ResourceStockCheckItem>()
                        .eq(ResourceStockCheckItem::getCheckId, checkId)
                        .orderByAsc(ResourceStockCheckItem::getItemId));
        // 草稿/盘点中：账面库存按当前实时库存刷新，避免周期盘点单生成后发生的正常出入库被误算成假盘盈/假盘亏
        if (Set.of("DRAFT", "CHECKING").contains(check.getStatus()) && !items.isEmpty()) {
            Map<Long, ResourceMaterial> latest = materialMapper.selectBatchIds(items.stream()
                            .map(ResourceStockCheckItem::getMaterialId).filter(Objects::nonNull)
                            .collect(Collectors.toSet()))
                    .stream().collect(Collectors.toMap(ResourceMaterial::getMaterialId, Function.identity(),
                            (a, b) -> a));
            for (ResourceStockCheckItem item : items) {
                ResourceMaterial material = latest.get(item.getMaterialId());
                if (material == null || material.getQuantity() == null) {
                    continue;
                }
                BigDecimal oldBook = item.getBookQty() == null ? ZERO : item.getBookQty();
                BigDecimal newBook = material.getQuantity();
                boolean untouched = (item.getDiffQty() == null || item.getDiffQty().compareTo(ZERO) == 0)
                        && (item.getRealQty() == null || item.getRealQty().compareTo(oldBook) == 0);
                item.setBookQty(newBook);
                // 尚未人工填报的行，实盘数同步刷新为最新账面，用户打开即看到「无差异」的默认值
                if (untouched) {
                    item.setRealQty(newBook);
                }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("check", check);
        result.put("items", items);
        return result;
    }

    /**
     * 填报并提交草稿盘点单（如周期自动生成的盘点任务）。
     *
     * @param checkId 盘点单ID
     * @param request 实盘明细与备注
     */
    @Transactional(rollbackFor = Exception.class)
    public void submitDraftCheck(Long checkId, CheckCreateRequest request) {
        support.assertLocalWrite();
        ResourceStockCheck check = checkMapper.selectById(checkId);
        if (check == null || !support.currentOrgId().equals(check.getOrgId())) {
            throw new ServiceException("盘点单不存在或无权操作");
        }
        if (!Set.of("DRAFT", "CHECKING").contains(check.getStatus())) {
            throw new ServiceException("只有草稿或盘点中的盘点单可以填报提交");
        }
        List<ResourceStockCheckItem> items = checkItemMapper.selectList(new LambdaQueryWrapper<ResourceStockCheckItem>()
                .eq(ResourceStockCheckItem::getCheckId, checkId)
                .orderByAsc(ResourceStockCheckItem::getItemId));
        if (items.isEmpty()) {
            throw new ServiceException("盘点明细为空，无法提交");
        }
        Map<Long, BigDecimal> realMap = request.items() == null ? Collections.emptyMap()
                : request.items().stream().filter(item -> item.materialId() != null && item.realQty() != null)
                .collect(Collectors.toMap(CheckItem::materialId, CheckItem::realQty, (a, b) -> a));
        Map<Long, ResourceMaterial> currentMaterials = materialMapper.selectBatchIds(
                        items.stream().map(ResourceStockCheckItem::getMaterialId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(ResourceMaterial::getMaterialId, Function.identity(), (a, b) -> a));
        boolean diff = false;
        long diffCount = 0;
        for (ResourceStockCheckItem item : items) {
            ResourceMaterial latest = currentMaterials.get(item.getMaterialId());
            BigDecimal book = latest == null ? item.getBookQty() : latest.getQuantity();
            BigDecimal real = realMap.getOrDefault(item.getMaterialId(), book);
            if (real.compareTo(ZERO) < 0) {
                throw new ServiceException("实盘数量不能小于 0");
            }
            BigDecimal diffQty = real.subtract(book);
            if (diffQty.compareTo(ZERO) != 0) {
                diff = true;
                diffCount++;
            }
            item.setBookQty(book);
            item.setRealQty(real);
            item.setDiffQty(diffQty);
            checkItemMapper.updateById(item);
        }
        String oldStatus = check.getStatus();
        String targetStatus = diff ? "DIFF_PENDING" : "ADJUSTED";
        LambdaUpdateWrapper<ResourceStockCheck> checkUpdate = new LambdaUpdateWrapper<ResourceStockCheck>()
                .eq(ResourceStockCheck::getCheckId, checkId)
                .eq(ResourceStockCheck::getStatus, oldStatus)
                .set(ResourceStockCheck::getStatus, targetStatus)
                .set(ResourceStockCheck::getChecker, support.userName());
        if (request.checkDate() != null) {
            checkUpdate.set(ResourceStockCheck::getCheckDate, request.checkDate());
        }
        String assignee = request.assignee() == null
                ? check.getAssignee()
                : (StringUtils.hasText(request.assignee()) ? request.assignee().strip() : null);
        if (request.assignee() != null) {
            checkUpdate.set(ResourceStockCheck::getAssignee, assignee);
        }
        String note = request.note() == null
                ? check.getNote()
                : (StringUtils.hasText(request.note()) ? request.note().strip() : null);
        if (request.note() != null) {
            checkUpdate.set(ResourceStockCheck::getNote, note);
        }
        int claimed = checkMapper.update(null, checkUpdate);
        if (claimed != 1) {
            throw new ServiceException("盘点单状态已变更，请刷新后重试");
        }
        check.setStatus(targetStatus);
        if (request.checkDate() != null) {
            check.setCheckDate(request.checkDate());
        }
        check.setChecker(support.userName());
        check.setAssignee(assignee);
        check.setNote(note);
        if (diff) {
            startStockCheckApproval(check, diffCount);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createCheck(CheckCreateRequest request) {
        support.assertLocalWrite();
        if (request.warehouseId() == null) {
            throw new ServiceException("请选择盘点仓库");
        }
        ResourceWarehouse warehouse = requireWarehouse(request.warehouseId());
        List<ResourceMaterial> materials = materialMapper.selectList(new LambdaQueryWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getWarehouseId, warehouse.getWarehouseId())
                .eq(ResourceMaterial::getStatus, 1));
        if (materials.isEmpty()) {
            throw new ServiceException("该仓库暂无物资，无法盘点");
        }
        Map<Long, BigDecimal> realMap = request.items() == null ? Collections.emptyMap()
                : request.items().stream().filter(item -> item.materialId() != null && item.realQty() != null)
                .collect(Collectors.toMap(CheckItem::materialId, CheckItem::realQty, (a, b) -> a));
        String method = StringUtils.hasText(request.checkMethod()) ? request.checkMethod() : "FULL";
        List<ResourceMaterial> targets = "SAMPLE".equalsIgnoreCase(method)
                ? materials.stream().filter(item -> realMap.containsKey(item.getMaterialId())).toList()
                : materials;
        if (targets.isEmpty()) {
            throw new ServiceException("抽盘请至少勾选 1 项物资");
        }
        ResourceStockCheck check = new ResourceStockCheck();
        check.setOrgId(warehouse.getOrgId());
        check.setWarehouseId(warehouse.getWarehouseId());
        check.setCheckDate(request.checkDate() == null ? LocalDate.now(BUSINESS_ZONE) : request.checkDate());
        check.setCheckMethod(method);
        check.setChecker(support.userName());
        check.setAssignee(request.assignee());
        check.setNote(request.note());
        check.setCheckNo(nextCheckNo(warehouse.getOrgId()));
        boolean diff = false;
        long diffCount = 0;
        checkMapper.insert(check);
        for (ResourceMaterial material : targets) {
            BigDecimal real = realMap.getOrDefault(material.getMaterialId(), material.getQuantity());
            if (real.compareTo(ZERO) < 0) {
                throw new ServiceException("实盘数量不能小于 0");
            }
            BigDecimal diffQty = real.subtract(material.getQuantity());
            if (diffQty.compareTo(ZERO) != 0) {
                diff = true;
                diffCount++;
            }
            ResourceStockCheckItem item = new ResourceStockCheckItem();
            item.setCheckId(check.getCheckId());
            item.setOrgId(check.getOrgId());
            item.setMaterialId(material.getMaterialId());
            item.setMaterialName(material.getMaterialName());
            item.setBookQty(material.getQuantity());
            item.setRealQty(real);
            item.setDiffQty(diffQty);
            item.setUnit(material.getUnit());
            checkItemMapper.insert(item);
        }
        check.setStatus(diff ? "DIFF_PENDING" : "ADJUSTED");
        checkMapper.updateById(check);
        if (diff) {
            startStockCheckApproval(check, diffCount);
        }
        return check.getCheckId();
    }

    private void startStockCheckApproval(ResourceStockCheck check, long diffCount) {
        boolean autoApproved = false;
        if (approvalEngineService != null) {
            ApprovalInstance inst = approvalEngineService.startInstance(ApprovalStartCommand.builder()
                    .orgId(check.getOrgId())
                    .bizType("STOCK_CHECK")
                    .bizId(check.getCheckId())
                    .bizNo(check.getCheckNo())
                    .bizTitle("库存盘点单 " + check.getCheckNo())
                    .fromStatus("DRAFT")
                    .applicantId(support.userId())
                    .applicantName(support.userName())
                    .routePath("/resource/materials?tab=check&checkId=" + check.getCheckId())
                    .remark(check.getNote())
                    .build());
            autoApproved = inst != null && ApprovalEngineService.STATUS_APPROVED.equals(inst.getStatus());
        }
        if (!autoApproved) {
            notifyCheckDiff(check, diffCount);
        }
    }

    /**
     * 按周期为仓库生成盘点单，账面与实盘一致，供人工清点后调整。
     *
     * @param orgId       机构ID
     * @param warehouseId 仓库ID
     * @param cycle       周期
     * @return 盘点单号，无物资时返回 null
     */
    @Transactional(rollbackFor = Exception.class)
    public String generateCycleCheck(Long orgId, Long warehouseId, String cycle) {
        ResourceWarehouse warehouse = warehouseMapper.selectById(warehouseId);
        if (warehouse == null || !orgId.equals(warehouse.getOrgId())) {
            return null;
        }
        // 同一周期窗口内已生成过周期盘点（未被驳回）则幂等跳过，避免重复生成多张草稿单
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LocalDateTime periodStart = "MONTHLY".equals(cycle)
                ? today.withDayOfMonth(1).atStartOfDay()
                : today.withMonth(((today.getMonthValue() - 1) / 3) * 3 + 1).withDayOfMonth(1).atStartOfDay();
        long existing = checkMapper.selectCount(new LambdaQueryWrapper<ResourceStockCheck>()
                .eq(ResourceStockCheck::getOrgId, orgId)
                .eq(ResourceStockCheck::getWarehouseId, warehouseId)
                .like(ResourceStockCheck::getNote, "周期盘点")
                .ne(ResourceStockCheck::getStatus, "REJECTED")
                .apply("create_time >= {0}", periodStart));
        if (existing > 0) {
            log.info("周期盘点已存在，跳过生成：orgId={}，warehouseId={}，cycle={}", orgId, warehouseId, cycle);
            return null;
        }
        List<ResourceMaterial> materials = materialMapper.selectList(new LambdaQueryWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getWarehouseId, warehouseId)
                .eq(ResourceMaterial::getStatus, 1));
        if (materials.isEmpty()) {
            return null;
        }
        ResourceStockCheck check = new ResourceStockCheck();
        check.setOrgId(orgId);
        check.setWarehouseId(warehouseId);
        check.setCheckDate(today);
        check.setCheckMethod("FULL");
        check.setChecker("系统周期盘点");
        check.setNote("MONTHLY".equals(cycle) ? "月度周期盘点" : "季度周期盘点");
        check.setCheckNo(nextCheckNo(orgId));
        check.setStatus("DRAFT");
        checkMapper.insert(check);
        for (ResourceMaterial material : materials) {
            ResourceStockCheckItem item = new ResourceStockCheckItem();
            item.setCheckId(check.getCheckId());
            item.setOrgId(orgId);
            item.setMaterialId(material.getMaterialId());
            item.setMaterialName(material.getMaterialName());
            item.setBookQty(material.getQuantity());
            item.setRealQty(material.getQuantity());
            item.setDiffQty(ZERO);
            item.setUnit(material.getUnit());
            checkItemMapper.insert(item);
        }
        return check.getCheckNo();
    }

    @Transactional(rollbackFor = Exception.class)
    public void approveCheck(Long checkId, boolean approved, String remark) {
        support.assertLocalWrite();
        ResourceStockCheck check = checkMapper.selectById(checkId);
        if (check == null || !support.currentOrgId().equals(check.getOrgId())) {
            throw new ServiceException("盘点单不存在或无权操作");
        }
        if (!"DIFF_PENDING".equals(check.getStatus())) {
            throw new ServiceException("该盘点单不需要审批");
        }
        if (!approved && !StringUtils.hasText(remark)) {
            throw new ServiceException("请填写驳回原因");
        }
        if (approvalEngineService != null && approvalEngineService.hasPendingInstance("STOCK_CHECK", checkId)) {
            if (approved) {
                approvalEngineService.approveByBiz("STOCK_CHECK", checkId, remark);
            } else {
                approvalEngineService.rejectByBiz("STOCK_CHECK", checkId, remark);
            }
            return;
        }
        applyCheckDecision(check, approved, support.userId(), support.userName(), remark, true);
    }

    /**
     * 统一审批引擎回调：库存盘点单审批终态回写。
     */
    @Transactional(rollbackFor = Exception.class)
    public void onStockCheckApprovalDecision(Long orgId, Long checkId, String decision, Long operatorId,
                                             String operatorName, String remark) {
        ResourceStockCheck check = checkMapper.selectById(checkId);
        if (check == null || (orgId != null && !orgId.equals(check.getOrgId()))) {
            return;
        }
        if (!"DIFF_PENDING".equals(check.getStatus())) {
            return;
        }
        if ("APPROVE".equals(decision) || "REJECT".equals(decision)) {
            Long opId = operatorId != null ? operatorId : support.userId();
            String opName = StringUtils.hasText(operatorName) ? operatorName : support.userName();
            applyCheckDecision(check, "APPROVE".equals(decision), opId, opName, remark, false);
        } else if ("WITHDRAW".equals(decision)) {
            checkMapper.update(null, new LambdaUpdateWrapper<ResourceStockCheck>()
                    .eq(ResourceStockCheck::getCheckId, checkId)
                    .eq(ResourceStockCheck::getStatus, "DIFF_PENDING")
                    .set(ResourceStockCheck::getStatus, "DRAFT")
                    .set(ResourceStockCheck::getNote, appendRemark(check.getNote(),
                            StringUtils.hasText(remark) ? "撤回：" + remark.strip() : "发起人撤回")));
        }
    }

    private void applyCheckDecision(ResourceStockCheck check, boolean approved, Long operatorId,
                                    String operatorName, String remark, boolean writeLegacyLog) {
        Long checkId = check.getCheckId();
        // 先按原状态抢占盘点单，避免并发/双击重复调账
        String targetStatus = approved ? "ADJUSTED" : "REJECTED";
        int claimed = checkMapper.update(null, new LambdaUpdateWrapper<ResourceStockCheck>()
                .eq(ResourceStockCheck::getCheckId, checkId)
                .eq(ResourceStockCheck::getStatus, "DIFF_PENDING")
                .set(ResourceStockCheck::getStatus, targetStatus));
        if (claimed != 1) {
            throw new ServiceException("该单据状态已变更，请刷新重试");
        }
        if (approved) {
            List<ResourceStockCheckItem> items = checkItemMapper.selectList(new LambdaQueryWrapper<ResourceStockCheckItem>()
                    .eq(ResourceStockCheckItem::getCheckId, checkId));
            LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
            for (ResourceStockCheckItem item : items) {
                BigDecimal diffQty = item.getDiffQty();
                if (diffQty == null || diffQty.compareTo(ZERO) == 0) {
                    continue;
                }
                ResourceMaterial material = materialMapper.selectById(item.getMaterialId());
                if (material == null || !Objects.equals(check.getOrgId(), material.getOrgId())) {
                    throw new ServiceException("物资不存在或无权操作");
                }
                // 按盘点差值原子调账，不覆盖期间发生的出入库变动
                if (diffQty.compareTo(ZERO) > 0) {
                    materialMapper.addQuantity(material.getMaterialId(), diffQty);
                } else {
                    int updated = materialMapper.deductIfEnough(material.getMaterialId(), diffQty.abs());
                    if (updated == 0) {
                        throw new ServiceException("物资「" + item.getMaterialName()
                                + "」当前库存不足以扣减盘亏差值，请核对最新库存后重新盘点");
                    }
                }
                ResourceStockMove adjustMove = new ResourceStockMove();
                adjustMove.setOrgId(check.getOrgId());
                adjustMove.setMoveNo(nextMoveNo(check.getOrgId(), "TZ-"));
                adjustMove.setMoveType("CHECK");
                adjustMove.setMaterialId(material.getMaterialId());
                adjustMove.setQuantity(diffQty.abs());
                adjustMove.setWarehouseId(check.getWarehouseId());
                adjustMove.setOperator(operatorName);
                adjustMove.setApplicantId(operatorId);
                adjustMove.setMoveTime(now);
                adjustMove.setStatus("ACCEPTED");
                adjustMove.setDataSource("CHECK");
                String dir = diffQty.compareTo(ZERO) > 0 ? "盘盈 +" : "盘亏 -";
                adjustMove.setNote(appendRemark("盘点调账（" + check.getCheckNo() + "）：" + dir
                        + decimal(diffQty.abs()) + safe(item.getUnit()), remark));
                moveMapper.insert(adjustMove);
                // 盘点审批通过且实际调整了差异库存，触发该物资所在机构的自动共享规则
                autoShareService.triggerOnMaterialChanged(check.getOrgId(), material.getMaterialId());
                if (diffQty.compareTo(ZERO) < 0) {
                    notifyLowStock(materialMapper.selectById(material.getMaterialId()));
                }
            }
        }
        check.setStatus(targetStatus);
        check.setApprover(operatorName);
        check.setApprovedAt(LocalDateTime.now(BUSINESS_ZONE));
        check.setNote(appendRemark(check.getNote(), remark));
        checkMapper.updateById(check);
        if (writeLegacyLog) {
            writeStockApproval("STOCK_CHECK", check.getCheckId(), check.getCheckNo(), "库存盘点单",
                    "DIFF_PENDING", targetStatus, remark);
        }
    }

    /**
     * 逻辑删除草稿或已驳回的盘点单；待审批与已调账的正式盘点单禁止删除。
     *
     * @param checkId 盘点单ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteCheck(Long checkId) {
        support.assertLocalWrite();
        ResourceStockCheck check = checkMapper.selectById(checkId);
        if (check == null || !support.currentOrgId().equals(check.getOrgId())) {
            throw new ServiceException("盘点单不存在或无权操作");
        }
        if (!Set.of("DRAFT", "REJECTED").contains(check.getStatus())) {
            throw new ServiceException("仅草稿或已驳回的盘点单可删除");
        }
        checkItemMapper.delete(new LambdaQueryWrapper<ResourceStockCheckItem>()
                .eq(ResourceStockCheckItem::getCheckId, checkId));
        checkMapper.deleteById(checkId);
        log.info("盘点废单删除：checkId={}，status={}，operator={}", checkId, check.getStatus(), support.userName());
    }

    /**
     * 物资低库存预警：出库、调拨出库、盘点调账生效后，库存跌破预警线立即推送站内信。
     * <p>
     * 接收人取「物资入库」或「物资编辑」权限的并集；去重键按物资+当天，
     * 同一天多次出库只提醒一次，避免刷屏。
     *
     * @param material 变更后的物资（调用方传入最新库存快照）
     */
    private void notifyLowStock(ResourceMaterial material) {
        try {
            if (material == null || !Integer.valueOf(1).equals(material.getStatus())
                    || material.getWarnThreshold() == null || material.getWarnThreshold().compareTo(ZERO) <= 0
                    || material.getQuantity() == null
                    || material.getQuantity().compareTo(material.getWarnThreshold()) > 0) {
                return;
            }
            Set<Long> receivers = new LinkedHashSet<>();
            receivers.addAll(noticeService.receiversByPermission(material.getOrgId(), "resource:stock:in"));
            receivers.addAll(noticeService.receiversByPermission(material.getOrgId(), "resource:material:edit"));
            receivers.remove(null);
            if (receivers.isEmpty()) {
                return;
            }
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("orgName", support.orgName(material.getOrgId()));
            vars.put("materialName", material.getMaterialName());
            vars.put("quantity", decimal(material.getQuantity()));
            vars.put("warnThreshold", decimal(material.getWarnThreshold()));
            vars.put("unit", material.getUnit() == null ? "" : material.getUnit());
            String title = templateService.title(material.getOrgId(), "RESOURCE_STOCK_LOW", vars);
            if (!StringUtils.hasText(title)) {
                return;
            }
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("RESOURCE_STOCK_LOW")
                    .orgId(material.getOrgId())
                    .bizType("RESOURCE_MATERIAL")
                    .bizId(material.getMaterialId())
                    .bizPath("/resource/materials")
                    .title(title)
                    .content(templateService.content(material.getOrgId(), "RESOURCE_STOCK_LOW", vars))
                    .dedupKey("STOCK_LOW:" + material.getMaterialId() + ":"
                            + LocalDate.now(BUSINESS_ZONE))
                    .receiverIds(new ArrayList<>(receivers))
                    .build());
        } catch (RuntimeException ex) {
            log.warn("物资低库存预警推送失败：materialId={}", material.getMaterialId(), ex);
        }
    }

    /**
     * 写跨机构调拨审批留痕（统一 emg_approval_record，bizType = STOCK_TRANSFER）。
     *
     * @param transfer   调拨单
     * @param action     动作 APPROVE / REJECT / CANCEL
     * @param fromStatus 动作前状态
     * @param toStatus   动作后状态
     * @param remark     审批意见
     */
    private void writeTransferApproval(ResourceTransfer transfer, String action, String fromStatus,
                                       String toStatus, String remark) {
        ApprovalCommand cmd = ApprovalCommand.builder()
                .orgId(transfer.getOrgId())
                .bizType("STOCK_TRANSFER")
                .bizId(transfer.getTransferId())
                .bizNo(transfer.getTransferNo())
                .bizTitle((Objects.equals(transfer.getFromOrgId(), transfer.getToOrgId())
                        ? "本机构内调拨 " : "跨机构调拨 ") + transfer.getQuantity() + " 件")
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .operatorId(support.userId())
                .operatorName(support.userName())
                .remark(remark)
                .build();
        switch (action) {
            case "APPROVE" -> approvalPort.approve(cmd);
            case "REJECT" -> approvalPort.reject(cmd);
            default -> approvalPort.cancel(cmd);
        }
    }

    /**
     * 写物资出入库/盘点审批留痕。
     *
     * @param bizType    业务类型 STOCK_MOVE / STOCK_CHECK
     * @param bizId      业务ID
     * @param bizNo      业务单号
     * @param bizTitle   业务标题
     * @param fromStatus 动作前状态
     * @param toStatus   动作后状态
     * @param remark     审批意见
     */
    private void writeStockApproval(String bizType, Long bizId, String bizNo, String bizTitle,
                                    String fromStatus, String toStatus, String remark) {
        ApprovalCommand cmd = ApprovalCommand.builder()
                .orgId(support.currentOrgId())
                .bizType(bizType)
                .bizId(bizId)
                .bizNo(bizNo)
                .bizTitle(bizTitle)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .operatorId(support.userId())
                .operatorName(support.userName())
                .remark(remark)
                .build();
        if ("ACCEPTED".equals(toStatus) || "ADJUSTED".equals(toStatus)) {
            approvalPort.approve(cmd);
        } else if ("CANCELLED".equals(toStatus)) {
            approvalPort.cancel(cmd);
        } else {
            approvalPort.reject(cmd);
        }
    }

    /**
     * 调拨出库后同步物流/财务端口；任何异常只记日志，绝不影响已完成的库存扣减。
     *
     * @param transfer 调拨单
     * @param material 物资
     */
    private void syncTransferToLogistics(ResourceTransfer transfer, ResourceMaterial material) {
        try {
            logisticsFinancePort.syncTransfer(new com.jtzn.emergency.integration.port.LogisticsFinancePort
                    .TransferSyncCommand(transfer.getOrgId(), transfer.getTransferId(), transfer.getTransferNo(),
                    material.getMaterialName(), transfer.getQuantity(), material.getUnit(),
                    support.orgName(transfer.getFromOrgId() == null ? transfer.getOrgId() : transfer.getFromOrgId()),
                    support.orgName(transfer.getToOrgId() == null ? transfer.getOrgId() : transfer.getToOrgId()),
                    transfer.getLogistics(), transfer.getCost()));
        } catch (RuntimeException ex) {
            log.warn("物流财务模拟同步失败：transferId={}", transfer.getTransferId(), ex);
        }
    }

    private void notifyMoveResult(ResourceStockMove move, boolean approved) {
        if (move.getApplicantId() == null) {
            return;
        }
        ResourceMaterial material = materialMapper.selectById(move.getMaterialId());
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("orgName", support.orgName(move.getOrgId()));
        vars.put("moveNo", move.getMoveNo());
        vars.put("materialName", material == null ? "物资" : material.getMaterialName());
        vars.put("quantity", decimal(move.getQuantity()));
        vars.put("unit", material == null ? "" : material.getUnit());
        vars.put("result", approved ? "审批通过" : "被驳回");
        pushToUser(move.getOrgId(), move.getApplicantId(), "RESOURCE_STOCK_RESULT", "RESOURCE_STOCK",
                move.getMoveId(), "/resource/materials?tab=move",
                "RESOURCE_STOCK_RESULT:" + move.getMoveId(), vars);
    }

    private void notifyTransferResult(ResourceTransfer transfer, boolean approved) {
        if (transfer.getApplicantId() == null) {
            return;
        }
        ResourceMaterial material = materialMapper.selectById(transfer.getMaterialId());
        // F-16：拒收退回只发生在「已出库」之后，用 outTime 判定；
        // 原先判 exceptionNote 恒为空（拒收只写 rejectReason），导致永远发「被驳回」文案。
        boolean rejectedAfterOutbound = !approved && transfer.getOutTime() != null;
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("orgName", support.orgName(transfer.getOrgId()));
        vars.put("transferNo", transfer.getTransferNo());
        vars.put("materialName", material == null ? "物资" : material.getMaterialName());
        vars.put("quantity", decimal(transfer.getQuantity()));
        vars.put("unit", material == null ? "" : material.getUnit());
        vars.put("result", rejectedAfterOutbound ? "已被拒收退回，库存已回滚"
                : (approved ? "审批通过" : "被驳回"));
        // dedupKey 带上状态，避免「驳回」与后续「拒收退回」被当成同一条通知吞掉
        pushToUser(transfer.getOrgId(), transfer.getApplicantId(), "RESOURCE_TRANSFER_RESULT",
                "RESOURCE_TRANSFER", transfer.getTransferId(), "/resource/materials?tab=transfer",
                "RESOURCE_TRANSFER_RESULT:" + transfer.getTransferId() + ":" + transfer.getStatus(), vars);
    }

    private void pushToUser(Long orgId, Long userId, String scene, String bizType, Long bizId,
                            String path, String dedupKey, Map<String, String> vars) {
        String title = templateService.title(orgId, scene, vars);
        if (!StringUtils.hasText(title)) {
            return;
        }
        String content = templateService.content(orgId, scene, vars);
        noticeService.push(NoticeMessage.builder()
                .sceneCode(scene)
                .orgId(orgId)
                .bizType(bizType)
                .bizId(bizId)
                .bizPath(path)
                .title(title)
                .content(content)
                .dedupKey(dedupKey)
                .receiverIds(List.of(userId))
                .build());
    }

    private void notifyStockApproval(ResourceStockMove move, ResourceMaterial material) {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("orgName", support.orgName(move.getOrgId()));
        vars.put("count", "1");
        vars.put("operator", support.userName());
        vars.put("materialName", material.getMaterialName());
        vars.put("quantity", decimal(move.getQuantity()));
        vars.put("unit", material.getUnit());
        pushNotice(move.getOrgId(), "resource:stock:approve", "RESOURCE_STOCK_APPROVAL", "RESOURCE_STOCK",
                move.getMoveId(), "/resource/materials?tab=move&status=PENDING",
                "RESOURCE_STOCK_APPROVAL:" + move.getMoveId(), vars);
    }

    private void notifyTransferApproval(ResourceTransfer transfer, ResourceMaterial material) {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("orgName", support.orgName(transfer.getOrgId()));
        vars.put("count", "1");
        vars.put("applicant", support.userName());
        vars.put("materialName", material.getMaterialName());
        vars.put("quantity", decimal(transfer.getQuantity()));
        vars.put("unit", material.getUnit());
        vars.put("toLocation", transfer.getToLocation());
        pushNotice(transfer.getOrgId(), "resource:transfer:approve", "RESOURCE_TRANSFER_APPROVAL", "RESOURCE_TRANSFER",
                transfer.getTransferId(), "/resource/materials?tab=transfer&status=PENDING",
                "RESOURCE_TRANSFER_APPROVAL:" + transfer.getTransferId(), vars);
    }

    private void notifyTransferSign(ResourceTransfer transfer, ResourceMaterial material) {
        Long fromOrg = transfer.getFromOrgId() == null ? transfer.getOrgId() : transfer.getFromOrgId();
        Long toOrg = transfer.getToOrgId() == null ? transfer.getOrgId() : transfer.getToOrgId();
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("fromOrgName", support.orgName(fromOrg));
        vars.put("orgName", support.orgName(toOrg));
        vars.put("transferNo", transfer.getTransferNo());
        vars.put("materialName", material.getMaterialName());
        vars.put("quantity", decimal(transfer.getQuantity()));
        vars.put("unit", material.getUnit());
        pushNotice(toOrg, "resource:transfer:sign", "RESOURCE_TRANSFER_SIGN", "RESOURCE_TRANSFER",
                transfer.getTransferId(), "/resource/materials?tab=transfer&status=OUTBOUND",
                "RESOURCE_TRANSFER_SIGN:" + transfer.getTransferId(), vars);
    }

    private void notifyCheckDiff(ResourceStockCheck check, long diffCount) {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("orgName", support.orgName(check.getOrgId()));
        vars.put("warehouseName", warehouseName(check.getWarehouseId()));
        vars.put("diffCount", String.valueOf(diffCount));
        pushNotice(check.getOrgId(), "resource:check:approve", "RESOURCE_CHECK_DIFF", "RESOURCE_CHECK",
                check.getCheckId(), "/resource/materials?tab=check",
                "RESOURCE_CHECK_DIFF:" + check.getCheckId(), vars);
    }

    private void pushNotice(Long orgId, String permission, String scene, String bizType, Long bizId,
                            String path, String dedupKey, Map<String, String> vars) {
        Set<Long> receivers = new LinkedHashSet<>(noticeService.receiversByPermission(orgId, permission));
        receivers.remove(support.userId());
        receivers.remove(null);
        if (receivers.isEmpty()) {
            return;
        }
        String title = templateService.title(orgId, scene, vars);
        String content = templateService.content(orgId, scene, vars);
        if (!StringUtils.hasText(title)) {
            return;
        }
        noticeService.push(NoticeMessage.builder()
                .sceneCode(scene)
                .orgId(orgId)
                .bizType(bizType)
                .bizId(bizId)
                .bizPath(path)
                .title(title)
                .content(content)
                .dedupKey(dedupKey)
                .receiverIds(new ArrayList<>(receivers))
                // F-16：显式声明排除操作人，避免「自己审自己」时收到自己刚触发的通知
                .excludeUserId(support.userId())
                .build());
    }

    private String warehouseName(Long warehouseId) {
        ResourceWarehouse warehouse = warehouseId == null ? null : warehouseMapper.selectById(warehouseId);
        return warehouse == null ? "仓库" : warehouse.getWarehouseName();
    }

    private String decimal(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }

    @Transactional(rollbackFor = Exception.class)
    public void markTransferException(Long id, String note) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(note)) {
            throw new ServiceException("请填写异常说明");
        }
        ResourceTransfer transfer = requireTransfer(id);
        if (!Set.of("APPROVED", "OUTBOUND").contains(transfer.getStatus())) {
            throw new ServiceException("仅已审批或出库在途的调拨单可登记异常");
        }
        transfer.setExceptionNote(note.strip());
        transferMapper.updateById(transfer);
        appendTransferLog(transfer, "EXCEPTION", note.strip());
    }

    public List<ResourceTransferLog> listTransferLogs(Long id) {
        // 含下级视图下上级机构查看进度也要放行：只要调出方或调入方在可读范围内即可
        requireReadableTransfer(id);
        return transferLogMapper.selectList(new LambdaQueryWrapper<ResourceTransferLog>()
                .eq(ResourceTransferLog::getTransferId, id)
                .orderByAsc(ResourceTransferLog::getLogId));
    }

    public String exportTransferPlanCsv() {
        List<Map<String, Object>> rows = listTransfers(null, null);
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("调拨单", "调拨类型", "物资", "数量", "单位", "调出机构", "调入机构",
                    "调出位置/仓库", "去向类型", "调入位置", "关联事件", "优先级",
                    "申请人", "状态", "计划送达", "出库时间", "签收时间", "归还时间", "异常说明");
            for (Map<String, Object> row : rows) {
                csv.writeLine(safe(row.get("transferNo")),
                        transferScopeText(String.valueOf(row.get("transferScope"))),
                        safe(row.get("materialName")),
                        String.valueOf(row.get("quantity")), safe(row.get("unit")),
                        safe(row.get("fromOrgName")), safe(row.get("toOrgName")),
                        safe(row.get("fromLocation")), targetTypeText(String.valueOf(row.get("targetType"))),
                        safe(row.get("toLocation")), safe(row.get("eventNo")),
                        priorityText(String.valueOf(row.get("priority"))), safe(row.get("applicant")),
                        transferStatusText(String.valueOf(row.get("status"))), safe(row.get("planTime")),
                        safe(row.get("outTime")), safe(row.get("signTime")), safe(row.get("returnTime")),
                        safe(row.get("exceptionNote")));
            }
        }
        return "\uFEFF" + output;
    }

    /**
     * 调拨场景文案。
     *
     * @param scope 场景标识
     * @return 中文文案
     */
    private String transferScopeText(String scope) {
        return switch (scope == null ? "" : scope) {
            case "INTERNAL" -> "本机构内";
            case "CROSS_OUT" -> "跨机构调出";
            case "CROSS_IN" -> "跨机构调入";
            default -> "跨机构";
        };
    }

    /**
     * 去向类型文案。
     *
     * @param targetType 去向类型
     * @return 中文文案
     */
    private String targetTypeText(String targetType) {
        return "WAREHOUSE".equals(targetType) ? "调入仓库" : "具体地点";
    }

    public Map<String, Object> checkReport(Long checkId) {
        Map<String, Object> detail = checkDetail(checkId);
        @SuppressWarnings("unchecked")
        List<ResourceStockCheckItem> items = (List<ResourceStockCheckItem>) detail.get("items");
        BigDecimal bookTotal = ZERO;
        BigDecimal realTotal = ZERO;
        BigDecimal diffTotal = ZERO;
        long diffCount = 0;
        for (ResourceStockCheckItem item : items) {
            bookTotal = bookTotal.add(item.getBookQty());
            realTotal = realTotal.add(item.getRealQty());
            diffTotal = diffTotal.add(item.getDiffQty());
            if (item.getDiffQty().compareTo(ZERO) != 0) {
                diffCount++;
            }
        }
        Map<String, Object> report = new LinkedHashMap<>(detail);
        report.put("diffCount", diffCount);
        report.put("bookTotal", bookTotal);
        report.put("realTotal", realTotal);
        report.put("diffTotal", diffTotal);
        return report;
    }

    public String exportCheckCsv(Long checkId) {
        ResourceStockCheck check = checkMapper.selectById(checkId);
        if (check == null || !support.readableOrgIds().contains(check.getOrgId())) {
            throw new ServiceException("盘点单不存在");
        }
        List<ResourceStockCheckItem> items = checkItemMapper.selectList(new LambdaQueryWrapper<ResourceStockCheckItem>()
                .eq(ResourceStockCheckItem::getCheckId, checkId)
                .orderByAsc(ResourceStockCheckItem::getItemId));
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("盘点单", "仓库", "盘点日期", "物资", "账面数量", "实盘数量", "差异", "单位", "状态");
            for (ResourceStockCheckItem item : items) {
                csv.writeLine(safe(check.getCheckNo()), warehouseName(check.getWarehouseId()),
                        String.valueOf(check.getCheckDate()), safe(item.getMaterialName()),
                        decimal(item.getBookQty()), decimal(item.getRealQty()), decimal(item.getDiffQty()),
                        safe(item.getUnit()), checkStatusText(check.getStatus()));
            }
        }
        return "\uFEFF" + output;
    }

    private void appendTransferLog(ResourceTransfer transfer, String action, String remark) {
        ResourceTransferLog log = new ResourceTransferLog();
        log.setOrgId(transfer.getFromOrgId() == null ? transfer.getOrgId() : transfer.getFromOrgId());
        log.setTransferId(transfer.getTransferId());
        log.setAction(action);
        log.setOperator(support.userName());
        log.setRemark(remark);
        transferLogMapper.insert(log);
    }

    private String priorityText(String priority) {
        return switch (priority) {
            case "LOW" -> "低";
            case "HIGH" -> "高";
            case "URGENT" -> "紧急";
            default -> "普通";
        };
    }

    private String transferStatusText(String status) {
        return switch (status) {
            case "APPROVED" -> "已审批";
            case "OUTBOUND" -> "已出库";
            case "SIGNED" -> "已签收";
            case "RETURNED" -> "已归还";
            case "REJECTED" -> "已驳回";
            case "CANCELLED" -> "已取消";
            default -> "待审批";
        };
    }

    private String checkStatusText(String status) {
        return switch (status) {
            case "DIFF_PENDING" -> "差异待审批";
            case "ADJUSTED" -> "已调整";
            case "REJECTED" -> "已驳回";
            case "DRAFT" -> "草稿";
            default -> "盘点中";
        };
    }

    private String dataSourceText(String dataSource) {
        if (dataSource == null) {
            return "";
        }
        return switch (dataSource) {
            case "MANUAL" -> "手工录入";
            case "IMPORT" -> "表格导入";
            case "IOT" -> "物联同步";
            case "TRANSFER" -> "调拨转入";
            default -> dataSource;
        };
    }

    // ------------------------------------------------------------------ 概览

    public Map<String, Object> overview() {
        Set<Long> orgIds = support.readableOrgIds();
        // 停用物资与停用仓库不计入有效储备、预警与点位统计
        List<Map<String, Object>> materials = listMaterials(null, null, null, false).stream()
                .filter(row -> Integer.valueOf(1).equals(row.get("status"))).toList();
        long warnCount = materials.stream().filter(row -> Boolean.TRUE.equals(row.get("warn"))).count();
        List<ResourceWarehouse> warehouses = warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                .in(ResourceWarehouse::getOrgId, orgIds)
                .and(wrapper -> wrapper.isNull(ResourceWarehouse::getStatus)
                        .or().eq(ResourceWarehouse::getStatus, 1)));
        long iotConnected = warehouses.stream().filter(item -> !"UNKNOWN".equals(iotStatus(item.getIotStatus()))).count();
        Set<Long> techCategoryIds = categoryMapper.selectList(new LambdaQueryWrapper<ResourceCategory>()
                        .eq(ResourceCategory::getTechSupport, 1)).stream()
                .map(ResourceCategory::getCategoryId).collect(Collectors.toSet());
        long techSupportCount = materials.stream()
                .filter(row -> techCategoryIds.contains((Long) row.get("categoryId"))).count();
        long transferPending = transferMapper.selectCount(new LambdaQueryWrapper<ResourceTransfer>()
                .in(ResourceTransfer::getOrgId, orgIds).eq(ResourceTransfer::getStatus, "PENDING"));
        long movePending = moveMapper.selectCount(new LambdaQueryWrapper<ResourceStockMove>()
                .in(ResourceStockMove::getOrgId, orgIds).eq(ResourceStockMove::getStatus, "PENDING"));
        long checkPending = checkMapper.selectCount(new LambdaQueryWrapper<ResourceStockCheck>()
                .in(ResourceStockCheck::getOrgId, orgIds).eq(ResourceStockCheck::getStatus, "DIFF_PENDING"));
        // 调入方待签收的调拨单（toOrgId 在可读范围内且已出库）与周期盘点草稿待填报
        long transferSignPending = transferMapper.selectCount(new LambdaQueryWrapper<ResourceTransfer>()
                .in(ResourceTransfer::getToOrgId, orgIds).eq(ResourceTransfer::getStatus, "OUTBOUND"));
        long checkDraftPending = checkMapper.selectCount(new LambdaQueryWrapper<ResourceStockCheck>()
                .in(ResourceStockCheck::getOrgId, orgIds).in(ResourceStockCheck::getStatus, List.of("DRAFT", "CHECKING")));
        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("materialCount", materials.size());
        kpi.put("warnCount", warnCount);
        kpi.put("warehouseTotal", warehouses.size());
        kpi.put("warehouseIotConnected", iotConnected);
        kpi.put("warehouseIotTotal", warehouses.size());
        kpi.put("techSupportCount", techSupportCount);
        Map<String, Object> todo = new LinkedHashMap<>();
        todo.put("transferPending", transferPending);
        todo.put("movePending", movePending);
        todo.put("checkPending", checkPending);
        todo.put("transferSignPending", transferSignPending);
        todo.put("checkDraftPending", checkDraftPending);
        List<Map<String, Object>> categories = new ArrayList<>();
        Map<Long, List<Map<String, Object>>> byCategory = materials.stream()
                .collect(Collectors.groupingBy(row -> (Long) row.get("categoryId"), LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<Long, List<Map<String, Object>>> entry : byCategory.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("categoryId", entry.getKey());
            row.put("categoryName", entry.getValue().get(0).get("categoryName"));
            row.put("materialCount", entry.getValue().size());
            row.put("totalQuantity", entry.getValue().stream()
                    .map(item -> (BigDecimal) item.get("quantity")).reduce(ZERO, BigDecimal::add));
            categories.add(row);
        }
        List<Map<String, Object>> warehouseRows = warehouses.stream().map(item -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("warehouseId", item.getWarehouseId());
            row.put("warehouseName", item.getWarehouseName());
            row.put("orgName", support.orgName(item.getOrgId()));
            row.put("address", item.getAddress());
            row.put("iotStatus", iotStatus(item.getIotStatus()));
            row.put("iotStatusLabel", iotStatusLabel(item.getIotStatus()));
            row.put("lastSync", item.getLastSync());
            row.put("longitude", item.getLongitude());
            row.put("latitude", item.getLatitude());
            return row;
        }).toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kpi", kpi);
        result.put("todo", todo);
        result.put("categories", categories);
        result.put("warehouses", warehouseRows);
        return result;
    }

    // ------------------------------------------------------------------ 内部
    /**
     * 资源单据可关联本机构或调入机构的未作废事件（含已闭环事件，便于事后补录与成本归集）。
     *
     * @param eventId     事件ID，可空
     * @param targetOrgId 允许关联的附加机构ID（如跨机构调入方）
     */
    private void requireLinkableEvent(Long eventId, Long targetOrgId) {
        if (eventId == null) {
            return;
        }
        PlanEvent event = planEventMapper.selectById(eventId);
        if (event == null) {
            throw new ServiceException("关联事件不存在");
        }
        boolean orgAllowed = support.currentOrgId().equals(event.getOrgId())
                || (targetOrgId != null && targetOrgId.equals(event.getOrgId()));
        if (!orgAllowed) {
            throw new ServiceException("关联事件不属于本机构或调入机构");
        }
        if ("CANCELED".equals(event.getStatus())) {
            throw new ServiceException("已作废的事件不能关联资源单据");
        }
    }

    private Map<Long, PlanEvent> eventMap(List<Long> eventIds) {
        Set<Long> ids = eventIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return planEventMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(PlanEvent::getEventId, Function.identity(), (a, b) -> a));
    }

    private String eventNo(PlanEvent event) {
        return event == null ? null : event.getEventNo();
    }

    private String eventTitle(PlanEvent event) {
        return event == null ? null : event.getTitle();
    }

    /**
     * 仓库物联状态归一：未接入统一为 UNKNOWN。
     *
     * @param status 原始状态
     * @return 归一状态
     */
    private String iotStatus(String status) {
        if (status == null || status.isBlank()) {
            return "UNKNOWN";
        }
        return switch (status) {
            case "ONLINE", "ALARM", "OFFLINE" -> status;
            default -> "UNKNOWN";
        };
    }

    /**
     * 仓库物联状态中文名称。
     *
     * @param status 原始状态
     * @return 中文名称
     */
    private String iotStatusLabel(String status) {
        return switch (iotStatus(status)) {
            case "ONLINE" -> "已接入";
            case "ALARM" -> "告警";
            case "OFFLINE" -> "离线";
            default -> "未接入";
        };
    }

    private ResourceWarehouse requireOwnedWarehouse(Long id) {
        ResourceWarehouse entity = warehouseMapper.selectById(id);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("仓库不存在或无权操作");
        }
        return entity;
    }

    private ResourceWarehouse requireWarehouse(Long id) {
        ResourceWarehouse entity = requireOwnedWarehouse(id);
        if (!Integer.valueOf(1).equals(entity.getStatus())) {
            throw new ServiceException("该仓库已停用，不能用于业务单据");
        }
        return entity;
    }

    private ResourceMaterial requireMaterial(Long id) {
        ResourceMaterial entity = materialMapper.selectById(id);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("物资不存在或无权操作");
        }
        return entity;
    }

    private ResourceTransfer requireTransfer(Long id) {
        ResourceTransfer entity = transferMapper.selectById(id);
        if (entity == null) {
            throw new ServiceException("调拨单不存在");
        }
        Long current = support.currentOrgId();
        Long from = entity.getFromOrgId() == null ? entity.getOrgId() : entity.getFromOrgId();
        Long to = entity.getToOrgId() == null ? entity.getOrgId() : entity.getToOrgId();
        if (!current.equals(from) && !current.equals(to)) {
            throw new ServiceException("无权操作该调拨单");
        }
        return entity;
    }

    private ResourceTransfer requireOutboundTransfer(Long id) {
        ResourceTransfer entity = requireTransfer(id);
        Long from = entity.getFromOrgId() == null ? entity.getOrgId() : entity.getFromOrgId();
        if (!support.currentOrgId().equals(from)) {
            throw new ServiceException("仅调出机构可以审批或出库");
        }
        return entity;
    }

    private ResourceTransfer requireInboundTransfer(Long id) {
        ResourceTransfer entity = requireTransfer(id);
        Long to = entity.getToOrgId() == null ? entity.getOrgId() : entity.getToOrgId();
        if (!support.currentOrgId().equals(to)) {
            throw new ServiceException("仅调入机构可以签收或归还");
        }
        return entity;
    }

    /**
     * 可读校验：调出方或调入方落在当前可读机构范围内即可（含下级视图下上级查看进度）。
     *
     * @param id 调拨单ID
     * @return 调拨单
     */
    private ResourceTransfer requireReadableTransfer(Long id) {
        ResourceTransfer entity = transferMapper.selectById(id);
        if (entity == null) {
            throw new ServiceException("调拨单不存在");
        }
        Set<Long> orgIds = support.readableOrgIds();
        Long from = entity.getFromOrgId() == null ? entity.getOrgId() : entity.getFromOrgId();
        Long to = entity.getToOrgId() == null ? entity.getOrgId() : entity.getToOrgId();
        if (!orgIds.contains(from) && !orgIds.contains(to)) {
            throw new ServiceException("无权查看该调拨单");
        }
        return entity;
    }

    /**
     * 按「原状态」条件更新调拨单状态，返回 0 行即视为并发冲突，直接中止后续库存变更。
     *
     * @param transfer 调拨单（状态会被同步为 target）
     * @param expected 期望的原状态
     * @param target   目标状态
     */
    private void claimTransferStatus(ResourceTransfer transfer, String expected, String target) {
        int claimed = transferMapper.update(null, new LambdaUpdateWrapper<ResourceTransfer>()
                .eq(ResourceTransfer::getTransferId, transfer.getTransferId())
                .eq(ResourceTransfer::getStatus, expected)
                .set(ResourceTransfer::getStatus, target));
        if (claimed != 1) {
            throw new ServiceException("该单据状态已变更，请刷新重试");
        }
        transfer.setStatus(target);
    }

    /**
     * 关联事件已作废时禁止继续动库存。
     *
     * @param eventId 事件ID，可为空
     */
    private void assertEventActive(Long eventId) {
        if (eventId == null) {
            return;
        }
        PlanEvent event = planEventMapper.selectById(eventId);
        if (event != null && "CANCELED".equals(event.getStatus())) {
            throw new ServiceException("关联应急事件已作废，不能继续办理该单据");
        }
    }

    /**
     * 物资导入模板。
     */
    public String materialTemplateCsv() {
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine(MATERIAL_HEADER.toArray(String[]::new));
        }
        return "\uFEFF" + output;
    }

    /**
     * 导入物资台账 CSV，分类与仓库按名称匹配本机构数据。
     *
     * @param file CSV 文件
     * @return 导入条数
     */
    @Transactional(rollbackFor = Exception.class)
    public int importMaterials(MultipartFile file) {
        support.assertLocalWrite();
        List<CsvRow> rows = readMaterialCsv(file);
        Map<String, Long> categories = listCategories().stream()
                .collect(Collectors.toMap(ResourceCategory::getCategoryName, ResourceCategory::getCategoryId,
                        (a, b) -> b));
        Map<String, Long> warehouses = warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                        .eq(ResourceWarehouse::getOrgId, support.currentOrgId())
                        .eq(ResourceWarehouse::getStatus, 1)).stream()
                .collect(Collectors.toMap(ResourceWarehouse::getWarehouseName, ResourceWarehouse::getWarehouseId,
                        (a, b) -> a));
        int count = 0;
        for (CsvRow row : rows) {
            long line = row.getOriginalLineNumber() + 1;
            List<String> cells = row.getRawList().stream().map(String::strip).toList();
            String name = cells.get(0);
            if (name.isEmpty()) {
                throw new ServiceException("第 " + line + " 行：物资名称不能为空");
            }
            Long categoryId = categories.get(cells.get(1));
            if (categoryId == null) {
                throw new ServiceException("第 " + line + " 行：分类不存在，请先在分类中维护");
            }
            if (cells.get(3).isEmpty()) {
                throw new ServiceException("第 " + line + " 行：计量单位不能为空");
            }
            Long warehouseId = null;
            if (!cells.get(6).isEmpty()) {
                warehouseId = warehouses.get(cells.get(6));
                if (warehouseId == null) {
                    throw new ServiceException("第 " + line + " 行：仓库不存在或已停用，请先在仓库中维护");
                }
            }
            ResourceMaterial material = new ResourceMaterial();
            material.setOrgId(support.currentOrgId());
            material.setMaterialName(name);
            material.setCategoryId(categoryId);
            material.setSpec(cells.get(2).isEmpty() ? null : cells.get(2));
            material.setUnit(cells.get(3));
            material.setQuantity(decimal(cells.get(4), line, "库存"));
            material.setWarnThreshold(decimal(cells.get(5), line, "预警阈值"));
            material.setWarehouseId(warehouseId);
            material.setLocation(cells.get(7).isEmpty() ? null : cells.get(7));
            material.setOwnerName(cells.get(8).isEmpty() ? null : cells.get(8));
            material.setOwnerPhone(cells.get(9).isEmpty() ? null : cells.get(9));
            material.setReturnable(isYes(cells.get(10)) ? 1 : 0);
            material.setDataSource("IMPORT");
            material.setStatus(1);
            materialMapper.insert(material);
            count++;
        }
        return count;
    }

    private List<CsvRow> readMaterialCsv(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > 512 * 1024) {
            throw new ServiceException("请选择不超过 512KB 的 CSV 文件");
        }
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.getBytes())).toString();
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }
            var reader = CsvUtil.getReader(CsvReadConfig.defaultConfig().setSkipEmptyRows(true));
            var data = reader.read(new StringReader(text));
            if (data.getRowCount() == 0
                    || !MATERIAL_HEADER.equals(data.getRow(0).getRawList().stream().map(String::strip).toList())) {
                throw new ServiceException("物资导入表头不正确，请先下载模板");
            }
            if (data.getRowCount() < 2 || data.getRowCount() > MAX_IMPORT_ROWS + 1) {
                throw new ServiceException("每次导入须含 1 至 200 条物资");
            }
            List<CsvRow> rows = new ArrayList<>();
            for (int i = 1; i < data.getRowCount(); i++) {
                CsvRow row = data.getRow(i);
                if (row.size() != MATERIAL_HEADER.size()) {
                    throw new ServiceException("第 " + (i + 1) + " 行：列数不正确");
                }
                rows.add(row);
            }
            return rows;
        } catch (IOException | IORuntimeException ex) {
            throw new ServiceException("无法读取文件，请使用 UTF-8 编码的 CSV 模板");
        }
    }

    private BigDecimal decimal(String text, long line, String label) {
        if (!StringUtils.hasText(text)) {
            return ZERO;
        }
        try {
            BigDecimal value = new BigDecimal(text.strip());
            if (value.compareTo(ZERO) < 0) {
                throw new ServiceException("第 " + line + " 行：" + label + "不能为负数");
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new ServiceException("第 " + line + " 行：" + label + "格式不正确");
        }
    }

    private boolean isYes(String text) {
        return "1".equals(text) || "是".equals(text) || "Y".equalsIgnoreCase(text) || "YES".equalsIgnoreCase(text);
    }

    private boolean isWarn(ResourceMaterial item) {
        return Integer.valueOf(1).equals(item.getStatus())
                && item.getQuantity() != null && item.getWarnThreshold() != null
                && item.getWarnThreshold().compareTo(ZERO) > 0
                && item.getQuantity().compareTo(item.getWarnThreshold()) <= 0;
    }

    private String nextMoveNo(Long orgId, String prefix) {
        // 统一号段发号：单号前缀保留机构标识（RK-O{orgId}），避免多机构同号，号段按机构隔离
        return bizNoGenerator.nextDailyNo(prefix + "O" + orgId, orgId, 3);
    }

    private String nextTransferNo(Long orgId) {
        return bizNoGenerator.nextDailyNo("DB-O" + orgId, orgId, 3);
    }

    private String nextCheckNo(Long orgId) {
        return bizNoGenerator.nextDailyNo("PD-O" + orgId, orgId, 3);
    }

    private String appendRemark(String note, String remark) {
        if (!StringUtils.hasText(remark)) {
            return note;
        }
        return StringUtils.hasText(note) ? note + "；" + remark.strip() : remark.strip();
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }

    /** 统一走 CsvExportUtils，防公式注入口径全平台一致。 */
    private String safe(Object value) {
        return com.jtzn.emergency.common.export.CsvExportUtils.safe(value);
    }
}
