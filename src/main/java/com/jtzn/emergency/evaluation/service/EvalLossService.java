package com.jtzn.emergency.evaluation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.evaluation.entity.EvalCostItem;
import com.jtzn.emergency.evaluation.entity.EvalLossItem;
import com.jtzn.emergency.evaluation.entity.EvalLossLog;
import com.jtzn.emergency.evaluation.entity.EvalLossStandard;
import com.jtzn.emergency.evaluation.entity.EvalReward;
import com.jtzn.emergency.evaluation.entity.EvalRewardLog;
import com.jtzn.emergency.evaluation.entity.EvalSetting;
import com.jtzn.emergency.evaluation.entity.EvalIndicator;
import com.jtzn.emergency.evaluation.entity.EvalIndicatorSystem;
import com.jtzn.emergency.evaluation.entity.EvalScore;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalCostItemMapper;
import com.jtzn.emergency.evaluation.mapper.EvalLossItemMapper;
import com.jtzn.emergency.evaluation.mapper.EvalLossLogMapper;
import com.jtzn.emergency.evaluation.mapper.EvalLossStandardMapper;
import com.jtzn.emergency.evaluation.mapper.EvalRewardLogMapper;
import com.jtzn.emergency.evaluation.mapper.EvalRewardMapper;
import com.jtzn.emergency.evaluation.mapper.EvalSettingMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanDisposal;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.mapper.PlanDisposalMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.resource.entity.ResourceCategory;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceStockMove;
import com.jtzn.emergency.resource.entity.ResourceTransfer;
import com.jtzn.emergency.resource.mapper.ResourceCategoryMapper;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.mapper.ResourceStockMoveMapper;
import com.jtzn.emergency.resource.mapper.ResourceTransferMapper;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 灾害损失评估：处置成本、灾害损失、核定状态与奖励责任。
 */
@Service
@RequiredArgsConstructor
public class EvalLossService {

    /** 业务时区：统一按北京时间记录核定与日志时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private static final Set<String> COST_CATEGORIES = Set.of("MATERIAL", "EQUIPMENT", "LABOR", "VEHICLE", "OTHER");
    private static final Set<String> LOSS_CATEGORIES = Set.of("CASUALTY", "ROAD_PROPERTY", "VEHICLE", "TOLL",
            "ENVIRONMENT", "SOCIAL");
    private static final Set<String> DEGREES = Set.of("LIGHT", "GENERAL", "LARGER", "MAJOR");
    private static final Set<String> REWARD_KINDS = Set.of("REWARD", "DUTY");
    private static final Set<String> TARGET_TYPES = Set.of("UNIT", "PERSON");

    private final EvalTaskMapper taskMapper;
    private final EvalLossLogMapper lossLogMapper;
    private final EvalCostItemMapper costMapper;
    private final EvalLossItemMapper lossMapper;
    private final EvalLossStandardMapper standardMapper;
    private final EvalRewardMapper rewardMapper;
    private final EvalRewardLogMapper rewardLogMapper;
    private final EvalSettingMapper settingMapper;
    private final PlanEventMapper eventMapper;
    private final PlanDisposalMapper disposalMapper;
    private final EventOutcomeMapper outcomeMapper;
    private final ResourceStockMoveMapper stockMoveMapper;
    private final ResourceTransferMapper transferMapper;
    private final ResourceMaterialMapper materialMapper;
    private final ResourceCategoryMapper categoryMapper;
    private final SysUserMapper userMapper;
    private final BizScope bizScope;
    private final ObjectMapper objectMapper;
    private final com.jtzn.emergency.evaluation.mapper.EvalIndicatorMapper indicatorMapper;
    private final com.jtzn.emergency.evaluation.mapper.EvalScoreMapper scoreMapper;
    private final EvalScoreEngine scoreEngine;
    private final com.jtzn.emergency.evaluation.mapper.EvalIndicatorSystemMapper indicatorSystemMapper;

    public record CostInput(Long costItemId, String category, String itemName, String spec, BigDecimal quantity,
                            String unit, BigDecimal unitPrice, String sourceType, String sourceRef,
                            Integer editedFlag, String note) {
    }

    public record CostRequest(List<CostInput> items, String reason) {
    }

    public record LossInput(Long lossItemId, String category, String itemName, String degree, BigDecimal quantity,
                            String unit, BigDecimal amount, Long standardId, String basis, String note) {
    }

    public record LossRequest(List<LossInput> items, String reason) {
    }

    public record ActionRequest(String note) {
    }

    public record RewardRequest(String kind, String targetType, Long targetId, String targetName, String deed,
                                String basis, String measure) {
    }

    public record RewardAdjustRequest(String measure, String basis, String note) {
    }

    // ------------------------------------------------------------------ 查询
    /**
     * 灾害损失评估工作区：任务、事件、处置结果、成本、损失、奖励与合计。
     *
     * @param taskId 任务ID
     * @return 工作区数据
     */
    public Map<String, Object> detail(Long taskId) {
        EvalTask task = requireLossTask(taskId);
        List<EvalCostItem> costItems = costItems(taskId);
        List<EvalLossItem> lossItems = lossItems(taskId);
        List<EvalReward> rewards = rewardList(taskId);
        BigDecimal costAmount = costItems.stream().map(EvalCostItem::getAmount)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal lossAmount = lossItems.stream().map(EvalLossItem::getAmount)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("task", task);
        result.put("event", eventMapper.selectById(task.getEventId()));
        result.put("outcome", outcomeMapper.selectOne(new LambdaQueryWrapper<EventOutcome>()
                .eq(EventOutcome::getEventId, task.getEventId()).last("LIMIT 1")));
        result.put("costItems", costItems);
        result.put("lossItems", lossItems);
        result.put("rewards", rewards);
        result.put("costStatus", task.getCostStatus());
        result.put("lossStatus", task.getLossStatus());
        result.put("costAmount", costAmount.setScale(2, RoundingMode.HALF_UP));
        result.put("lossAmount", lossAmount.setScale(2, RoundingMode.HALF_UP));
        result.put("totalAmountWan", costAmount.divide(BigDecimal.valueOf(10000), 2, RoundingMode.HALF_UP)
                .add(lossAmount));
        result.put("costByCategory", sumByCategory(costItems));
        result.put("lossByCategory", lossItems.stream().collect(Collectors.groupingBy(EvalLossItem::getCategory,
                LinkedHashMap::new,
                Collectors.reducing(BigDecimal.ZERO, item -> nvl(item.getAmount()), BigDecimal::add))));
        result.put("editable", editable(task));
        // 直接损失口径与 EventOutcome.directLoss 一一对应：路产 + 车辆 + 伤亡，不含通行费/环境/社会
        BigDecimal directLoss = lossItems.stream()
                .filter(item -> Set.of("ROAD_PROPERTY", "VEHICLE", "CASUALTY").contains(item.getCategory()))
                .map(EvalLossItem::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal tollLoss = lossItems.stream()
                .filter(item -> "TOLL".equals(item.getCategory()))
                .map(EvalLossItem::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        result.put("directLossAmount", directLoss.setScale(2, RoundingMode.HALF_UP));
        result.put("tollLossAmount", tollLoss.setScale(2, RoundingMode.HALF_UP));
        // 与 requireRewardWritable 口径 100% 一致，解决 CONFIRMED 任务前端无法维护奖励的矛盾
        result.put("rewardEditable", !bizScope.includeChildren()
                && Objects.equals(bizScope.currentOrgId(), task.getOrgId())
                && Set.of("DRAFT", "CONFIRMED").contains(task.getStatus()));
        return result;
    }

    /**
     * 成本/损失操作日志查询：按机构范围校验后倒序返回。
     *
     * @param taskId  任务ID
     * @param bizType 可选，COST/LOSS
     * @return 日志列表
     */
    public List<EvalLossLog> lossLogs(Long taskId, String bizType) {
        requireLossTask(taskId);
        return lossLogMapper.selectList(new LambdaQueryWrapper<EvalLossLog>()
                .eq(EvalLossLog::getTaskId, taskId)
                .eq(StringUtils.hasText(bizType), EvalLossLog::getBizType, bizType)
                .orderByDesc(EvalLossLog::getLogTime)
                .orderByDesc(EvalLossLog::getLogId));
    }

    /**
     * 写入成本/损失操作日志，说明截断至 500 字。
     *
     * @param task   任务
     * @param bizType COST/LOSS
     * @param action  SAVE/CONFIRM/REVOKE
     * @param from    原状态
     * @param to      新状态
     * @param note    操作说明
     */
    private void writeLossLog(EvalTask task, String bizType, String action, String from, String to, String note) {
        EvalLossLog log = new EvalLossLog();
        log.setTaskId(task.getTaskId());
        log.setOrgId(task.getOrgId());
        log.setBizType(bizType);
        log.setAction(action);
        log.setStatusFrom(from);
        log.setStatusTo(to);
        log.setNote(trimTo(note, 500));
        log.setOperatorId(bizScope.userId());
        SysUser operator = bizScope.userId() == null ? null : userMapper.selectById(bizScope.userId());
        log.setOperator(operator == null || !StringUtils.hasText(operator.getNickName())
                ? String.valueOf(bizScope.userId()) : operator.getNickName());
        log.setLogTime(LocalDateTime.now(BUSINESS_ZONE));
        lossLogMapper.insert(log);
    }

    /**
     * 截断到指定长度，防 varchar 溢出。
     *
     * @param text 原文
     * @param max  最大长度
     * @return 截断后的文本
     */
    private String safeName(String name) {
        return name == null ? "" : name;
    }

    private String trimTo(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    public List<EvalLossStandard> standards(String category, String keyword) {
        return standardMapper.selectList(new LambdaQueryWrapper<EvalLossStandard>()
                .eq(EvalLossStandard::getStatus, 1)
                .eq(StringUtils.hasText(category), EvalLossStandard::getCategory, category)
                .like(StringUtils.hasText(keyword), EvalLossStandard::getItemName, keyword)
                .orderByAsc(EvalLossStandard::getCategory)
                .orderByAsc(EvalLossStandard::getStandardId));
    }

    // ------------------------------------------------------------------ 处置成本
    /**
     * 自动带入成本明细：物资取出库单、装备与人员取方案快照、车辆取调拨单；人工行保留。
     *
     * @param taskId 任务ID
     * @return 全部成本明细
     */
    @Transactional(rollbackFor = Exception.class)
    public List<EvalCostItem> prefillCost(Long taskId) {
        EvalTask task = requireWritableTask(taskId);
        if ("CONFIRMED".equals(task.getCostStatus())) {
            throw new ServiceException("处置成本已核定，请先撤销核定再重新带入");
        }
        EvalSetting setting = settingOf(task.getOrgId());
        Map<Long, ResourceMaterial> materials = materialMapper.selectList(new LambdaQueryWrapper<ResourceMaterial>()
                        .eq(ResourceMaterial::getOrgId, task.getOrgId())).stream()
                .collect(Collectors.toMap(ResourceMaterial::getMaterialId, item -> item, (a, b) -> a, HashMap::new));
        Map<Long, String> categoryNames = categoryMapper.selectList(new LambdaQueryWrapper<ResourceCategory>()).stream()
                .collect(Collectors.toMap(ResourceCategory::getCategoryId, ResourceCategory::getCategoryName,
                        (a, b) -> a, HashMap::new));
        costMapper.delete(new LambdaQueryWrapper<EvalCostItem>()
                .eq(EvalCostItem::getTaskId, taskId)
                .eq(EvalCostItem::getSourceType, "AUTO"));

        List<EvalCostItem> rows = new ArrayList<>();
        // 已按出库流水计入 MATERIAL 成本的物资，避免同一台大型设备在 EQUIPMENT 段被二次计费
        java.util.Set<Long> countedMaterialIds = new java.util.HashSet<>();
        java.util.Set<String> countedMaterialNames = new java.util.HashSet<>();
        stockMoveMapper.selectList(new LambdaQueryWrapper<ResourceStockMove>()
                        .eq(ResourceStockMove::getEventId, task.getEventId())
                        .eq(ResourceStockMove::getMoveType, "OUT")
                        .eq(ResourceStockMove::getStatus, "ACCEPTED")).forEach(move -> {
                    ResourceMaterial material = materials.get(move.getMaterialId());
                    String materialName = material == null ? "应急物资" : material.getMaterialName();
                    EvalCostItem row = costRow(task, "MATERIAL", materialName,
                            move.getBatchNo(),
                            nvl(move.getQuantity()), material == null ? null : material.getUnit(),
                            material == null ? BigDecimal.ZERO : nvl(material.getRefPrice()), move.getMoveNo());
                    rows.add(row);
                    if (move.getMaterialId() != null) {
                        countedMaterialIds.add(move.getMaterialId());
                    }
                    if (StringUtils.hasText(materialName)) {
                        countedMaterialNames.add(materialName.strip());
                    }
                });

        PlanDisposal disposal = disposalMapper.selectOne(new LambdaQueryWrapper<PlanDisposal>()
                .eq(PlanDisposal::getEventId, task.getEventId())
                .orderByDesc(PlanDisposal::getDisposalId).last("LIMIT 1"));
        if (disposal != null) {
            for (Map<String, Object> resource : parseMaps(disposal.getResourcesJson())) {
                Long materialId = longValue(resource.get("materialId"));
                ResourceMaterial material = materialId == null ? null : materials.get(materialId);
                String categoryName = material == null ? "" : categoryNames.getOrDefault(material.getCategoryId(), "");
                if (!categoryName.contains("大型")) {
                    continue;
                }
                // 该大型设备已在出库流水中按 MATERIAL 计费，跳过避免重复计费
                String equipmentName = stringValue(resource.get("name"), "大型救援设备");
                if ((materialId != null && countedMaterialIds.contains(materialId))
                        || (StringUtils.hasText(equipmentName)
                        && countedMaterialNames.contains(equipmentName.strip()))) {
                    continue;
                }
                EvalCostItem row = costRow(task, "EQUIPMENT", equipmentName,
                        "处置方案快照", decimalValue(resource.get("qty")),
                        stringValue(resource.get("unit"), null), nvl(setting.getEquipmentPrice()), disposal.getDisposalNo());
                rows.add(row);
            }
            int staffCount = parseMaps(disposal.getStaffJson()).size();
            if (staffCount > 0) {
                EvalCostItem row = costRow(task, "LABOR", "现场处置人员", "处置方案快照",
                        BigDecimal.valueOf(staffCount), "人", nvl(setting.getLaborPrice()), disposal.getDisposalNo());
                rows.add(row);
            }
        }

        transferMapper.selectList(new LambdaQueryWrapper<ResourceTransfer>()
                        .eq(ResourceTransfer::getEventId, task.getEventId())
                        .in(ResourceTransfer::getStatus, List.of("OUTBOUND", "SIGNED", "RETURNED"))).forEach(transfer -> {
                    BigDecimal price = (transfer.getCost() == null || transfer.getCost().compareTo(BigDecimal.ZERO) <= 0)
                            ? nvl(setting.getVehiclePrice()) : transfer.getCost();
                    EvalCostItem row = costRow(task, "VEHICLE", "应急车辆台班：" + safe(transfer.getTransferNo()),
                            transfer.getReason(), BigDecimal.ONE, "台班", price, transfer.getTransferNo());
                    rows.add(row);
                });

        for (EvalCostItem row : rows) {
            costMapper.insert(row);
        }
        if (!rows.isEmpty()) {
            task.setCostStatus("PENDING");
            taskMapper.updateById(task);
        } else {
            long remaining = costMapper.selectCount(new LambdaQueryWrapper<EvalCostItem>()
                    .eq(EvalCostItem::getTaskId, taskId));
            if (remaining == 0 && !"NONE".equals(task.getCostStatus())) {
                task.setCostStatus("NONE");
                taskMapper.updateById(task);
            }
        }
        return costItems(taskId);
    }

    /**
     * 保存成本明细：金额按数量乘单价重算，自动行被修改时标记。
     *
     * @param taskId  任务ID
     * @param request 明细与修改说明
     * @return 保存后的明细
     */
    @Transactional(rollbackFor = Exception.class)
    public List<EvalCostItem> saveCost(Long taskId, CostRequest request) {
        EvalTask task = requireWritableTask(taskId);
        if ("CONFIRMED".equals(task.getCostStatus())) {
            // 已核定彻底锁定，严禁凭 eval:cost:edit + reason 越权覆盖
            throw new ServiceException("处置成本已核定，请先由核定人员撤销核定后再修改");
        }
        String statusFrom = task.getCostStatus();
        Map<Long, EvalCostItem> existing = costItems(taskId).stream()
                .collect(Collectors.toMap(EvalCostItem::getCostItemId, item -> item, (a, b) -> a, HashMap::new));
        List<CostInput> inputs = request.items() == null ? List.of() : request.items();
        Set<Long> keep = inputs.stream().map(CostInput::costItemId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        for (EvalCostItem old : existing.values()) {
            if (!keep.contains(old.getCostItemId())) {
                costMapper.deleteById(old.getCostItemId());
            }
        }
        for (CostInput input : inputs) {
            if (input.quantity() != null && input.quantity().signum() < 0
                    || input.unitPrice() != null && input.unitPrice().signum() < 0) {
                throw new ServiceException("数量与单价不能小于0");
            }
            if (input.quantity() != null && input.quantity().signum() > 0
                    && input.unitPrice() != null && input.unitPrice().signum() == 0
                    && !StringUtils.hasText(input.note())) {
                throw new ServiceException("单价为 0 元的成本明细请在备注中说明原因（如无偿支援/内部调用）");
            }
            if (!COST_CATEGORIES.contains(input.category())) {
                throw new ServiceException("成本类别不支持");
            }
            if (!StringUtils.hasText(input.itemName())) {
                throw new ServiceException("成本明细的名称不能为空");
            }
            BigDecimal quantity = nvl(input.quantity());
            BigDecimal unitPrice = nvl(input.unitPrice());
            EvalCostItem row = input.costItemId() == null ? null : existing.get(input.costItemId());
            if (row == null) {
                row = new EvalCostItem();
                row.setTaskId(taskId);
                row.setEventId(task.getEventId());
                row.setOrgId(task.getOrgId());
                row.setSourceType("MANUAL");
                row.setEditedFlag(0);
            } else if ("AUTO".equals(row.getSourceType()) && autoRowChanged(row, input, quantity, unitPrice)) {
                row.setEditedFlag(1);
            }
            row.setCategory(input.category());
            row.setItemName(input.itemName().strip());
            row.setSpec(trim(input.spec(), 100, true));
            row.setQuantity(quantity);
            row.setUnit(trim(input.unit(), 20, true));
            row.setUnitPrice(unitPrice);
            row.setAmount(quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP));
            row.setNote(trim(input.note(), 500, true));
            if (row.getCostItemId() == null) {
                costMapper.insert(row);
            } else {
                costMapper.updateById(row);
            }
        }
        long count = costMapper.selectCount(new LambdaQueryWrapper<EvalCostItem>().eq(EvalCostItem::getTaskId, taskId));
        String statusTo = count == 0 ? "NONE" : "PENDING";
        task.setCostStatus(statusTo);
        taskMapper.updateById(task);
        // 保存留痕：修改说明不再静默丢弃
        writeLossLog(task, "COST", "SAVE", statusFrom, statusTo, request.reason());
        return costItems(taskId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmCost(Long taskId) {
        EvalTask task = requireWritableTask(taskId);
        long count = costMapper.selectCount(new LambdaQueryWrapper<EvalCostItem>().eq(EvalCostItem::getTaskId, taskId));
        if (count == 0) {
            throw new ServiceException("请先录入处置成本明细");
        }
        if (!"PENDING".equals(task.getCostStatus())) {
            throw new ServiceException("当前成本不需要重复核定");
        }
        // 核定前逐行复检 0 元单价，漏填备注不允许核定
        for (EvalCostItem item : costMapper.selectList(new LambdaQueryWrapper<EvalCostItem>()
                .eq(EvalCostItem::getTaskId, taskId))) {
            if (item.getQuantity() != null && item.getQuantity().signum() > 0
                    && item.getUnitPrice() != null && item.getUnitPrice().signum() == 0
                    && !StringUtils.hasText(item.getNote())) {
                throw new ServiceException("成本明细「" + safeName(item.getItemName())
                        + "」单价为 0 元且未备注原因，请补充说明后再核定");
            }
        }
        task.setCostStatus("CONFIRMED");
        taskMapper.updateById(task);
        writeLossLog(task, "COST", "CONFIRM", "PENDING", "CONFIRMED", null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void revokeCost(Long taskId, String reason) {
        EvalTask task = requireWritableTask(taskId);
        if (!"CONFIRMED".equals(task.getCostStatus())) {
            throw new ServiceException("只有已核定的成本可以撤销");
        }
        if (!StringUtils.hasText(reason)) {
            throw new ServiceException("请填写撤销原因");
        }
        task.setCostStatus("PENDING");
        taskMapper.updateById(task);
        writeLossLog(task, "COST", "REVOKE", "CONFIRMED", "PENDING", reason);
    }

    // ------------------------------------------------------------------ 灾害损失
    @Transactional(rollbackFor = Exception.class)
    public List<EvalLossItem> saveLoss(Long taskId, LossRequest request) {
        EvalTask task = requireWritableTask(taskId);
        if ("CONFIRMED".equals(task.getLossStatus())) {
            // 已核定彻底锁定，严禁凭 eval:loss:edit + reason 越权覆盖
            throw new ServiceException("灾害损失已核定，请先由核定人员撤销核定后再修改");
        }
        String statusFrom = task.getLossStatus();
        Map<Long, EvalLossItem> existing = lossItems(taskId).stream()
                .collect(Collectors.toMap(EvalLossItem::getLossItemId, item -> item, (a, b) -> a, HashMap::new));
        List<LossInput> inputs = request.items() == null ? List.of() : request.items();
        Set<Long> keep = inputs.stream().map(LossInput::lossItemId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        for (EvalLossItem old : existing.values()) {
            if (!keep.contains(old.getLossItemId())) {
                lossMapper.deleteById(old.getLossItemId());
            }
        }
        for (LossInput input : inputs) {
            if (input.quantity() != null && input.quantity().signum() < 0
                    || input.amount() != null && input.amount().signum() < 0) {
                throw new ServiceException("数量与金额不能小于0");
            }
            if (input.standardId() != null && standardMapper.selectById(input.standardId()) == null) {
                throw new ServiceException("所选参考标准不存在");
            }
            if (!LOSS_CATEGORIES.contains(input.category())) {
                throw new ServiceException("损失类别不支持");
            }
            if (!StringUtils.hasText(input.itemName())) {
                throw new ServiceException("损失项目不能为空");
            }
            if (StringUtils.hasText(input.degree()) && !DEGREES.contains(input.degree())) {
                throw new ServiceException("损失程度不支持");
            }
            EvalLossItem row = input.lossItemId() == null ? null : existing.get(input.lossItemId());
            if (row == null) {
                row = new EvalLossItem();
                row.setTaskId(taskId);
                row.setEventId(task.getEventId());
                row.setOrgId(task.getOrgId());
            }
            row.setCategory(input.category());
            row.setItemName(input.itemName().strip());
            row.setDegree(trim(input.degree(), 20, true));
            row.setQuantity(nvl(input.quantity()));
            row.setUnit(trim(input.unit(), 20, true));
            row.setAmount(nvl(input.amount()).setScale(2, RoundingMode.HALF_UP));
            row.setStandardId(input.standardId());
            row.setBasis(trim(input.basis(), 500, true));
            row.setNote(trim(input.note(), 500, true));
            if (row.getLossItemId() == null) {
                lossMapper.insert(row);
            } else {
                lossMapper.updateById(row);
            }
        }
        long count = lossMapper.selectCount(new LambdaQueryWrapper<EvalLossItem>().eq(EvalLossItem::getTaskId, taskId));
        String statusTo = count == 0 ? "NONE" : "PENDING";
        task.setLossStatus(statusTo);
        taskMapper.updateById(task);
        writeLossLog(task, "LOSS", "SAVE", statusFrom, statusTo, request.reason());
        return lossItems(taskId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmLoss(Long taskId) {
        EvalTask task = requireWritableTask(taskId);
        long count = lossMapper.selectCount(new LambdaQueryWrapper<EvalLossItem>().eq(EvalLossItem::getTaskId, taskId));
        if (count == 0) {
            throw new ServiceException("请先录入灾害损失明细");
        }
        if (!"PENDING".equals(task.getLossStatus())) {
            throw new ServiceException("当前损失不需要重复核定");
        }
        task.setLossStatus("CONFIRMED");
        taskMapper.updateById(task);
        writeLossLog(task, "LOSS", "CONFIRM", "PENDING", "CONFIRMED", null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void revokeLoss(Long taskId, String reason) {
        EvalTask task = requireWritableTask(taskId);
        if (!"CONFIRMED".equals(task.getLossStatus())) {
            throw new ServiceException("只有已核定的损失可以撤销");
        }
        if (!StringUtils.hasText(reason)) {
            throw new ServiceException("请填写撤销原因");
        }
        task.setLossStatus("PENDING");
        taskMapper.updateById(task);
        writeLossLog(task, "LOSS", "REVOKE", "CONFIRMED", "PENDING", reason);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveStandard(EvalLossStandard request) {
        bizScope.assertLocalWrite();
        if (!LOSS_CATEGORIES.contains(request.getCategory())) {
            throw new ServiceException("损失类别不支持");
        }
        if (!StringUtils.hasText(request.getItemName())) {
            throw new ServiceException("请填写标准项目");
        }
        if (request.getUnitAmount() != null && request.getUnitAmount().signum() < 0) {
            throw new ServiceException("参考金额不能为负数");
        }
        if (request.getStandardId() == null) {
            request.setStatus(request.getStatus() == null ? 1 : request.getStatus());
            standardMapper.insert(request);
        } else {
            // 修改前校验记录存在，避免凭空改出脏数据
            if (standardMapper.selectById(request.getStandardId()) == null) {
                throw new ServiceException("参考标准不存在或已被删除");
            }
            standardMapper.updateById(request);
        }
        return request.getStandardId();
    }

    // ------------------------------------------------------------------ 奖励与责任
    /**
     * 同事件处置效果摘要：读取 EFFECT 评估任务的总分、等级与各维度得分，标出低于 70% 的薄弱维度。
     * <p>
     * 供灾害损失「奖励与责任」页顶部展示，让奖惩建议有据可依，而不是拍脑袋填写。
     *
     * @param taskId 灾害损失评估任务ID
     * @return 摘要，同事件没有处置效果评估时 available=false
     */
    public Map<String, Object> effectSummary(Long taskId) {
        EvalTask lossTask = requireLossTask(taskId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("available", false);
        result.put("eventId", lossTask.getEventId());
        List<EvalTask> effects = taskMapper.selectList(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getEventId, lossTask.getEventId())
                .eq(EvalTask::getEvalType, "EFFECT")
                .ne(EvalTask::getStatus, "CANCELLED")
                .orderByDesc(EvalTask::getTaskId));
        if (effects.isEmpty()) {
            return result;
        }
        EvalTask effect = effects.get(0);
        List<EvalIndicator> dimensions = indicatorTree(effect.getIndicatorSystemId());
        Map<Long, EvalScore> scores = scoreMapper.selectList(new LambdaQueryWrapper<EvalScore>()
                        .eq(EvalScore::getTaskId, effect.getTaskId())).stream()
                .collect(java.util.stream.Collectors.toMap(EvalScore::getIndicatorId, item -> item, (a, b) -> a));
        EvalIndicatorSystem system = effect.getIndicatorSystemId() == null ? null
                : indicatorSystemMapper.selectById(effect.getIndicatorSystemId());
        EvalScoreEngine.Summary summary = scoreEngine.calculate(dimensions, scores,
                system == null ? null : system.getGradeConfig());
        List<Map<String, Object>> dimensionRows = new ArrayList<>();
        List<String> weakNames = new ArrayList<>();
        for (EvalIndicator dimension : dimensions) {
            BigDecimal score = summary.dimensionScores().get(dimension.getIndicatorId());
            if (score == null) {
                continue;
            }
            boolean weak = score.compareTo(BigDecimal.valueOf(70)) < 0;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("indicatorId", dimension.getIndicatorId());
            row.put("name", dimension.getIndicatorName());
            row.put("weight", dimension.getWeight());
            row.put("score", score);
            row.put("weak", weak);
            dimensionRows.add(row);
            if (weak) {
                weakNames.add(dimension.getIndicatorName() + "（" + score + " 分）");
            }
        }
        result.put("available", true);
        result.put("taskId", effect.getTaskId());
        result.put("taskNo", effect.getTaskNo());
        result.put("title", effect.getTitle());
        result.put("status", effect.getStatus());
        result.put("totalScore", summary.totalScore());
        result.put("grade", summary.grade());
        result.put("dimensions", dimensionRows);
        result.put("weakDimensions", weakNames);
        result.put("weakCount", weakNames.size());
        return result;
    }

    /**
     * 依据同事件处置效果评估自动生成奖惩建议草案（不落库，供人工确认调整后入库）。
     * <p>
     * 规则：总分 ≥ 85 或存在满分维度 → 生成奖励建议；存在低于 60 分的维度 → 生成责任整改建议。
     *
     * @param taskId 灾害损失评估任务ID
     * @return 建议草案列表
     */
    public List<Map<String, Object>> suggestRewards(Long taskId) {
        Map<String, Object> summary = effectSummary(taskId);
        List<Map<String, Object>> drafts = new ArrayList<>();
        if (!Boolean.TRUE.equals(summary.get("available"))) {
            return drafts;
        }
        EvalTask lossTask = requireLossTask(taskId);
        PlanEvent event = eventMapper.selectById(lossTask.getEventId());
        String targetName = event == null || !StringUtils.hasText(event.getOrgName())
                ? bizScope.orgName(lossTask.getOrgId()) : event.getOrgName();
        BigDecimal total = (BigDecimal) summary.get("totalScore");
        String grade = (String) summary.get("grade");
        String eventTitle = event == null ? "该事件" : event.getTitle();

        boolean fullMark = false;
        String fullMarkName = null;
        List<Map<String, Object>> weakDims = new ArrayList<>();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> dimensions = (List<Map<String, Object>>) summary.get("dimensions");
        for (Map<String, Object> row : dimensions) {
            BigDecimal score = (BigDecimal) row.get("score");
            if (score != null && score.compareTo(BigDecimal.valueOf(100)) >= 0) {
                fullMark = true;
                fullMarkName = String.valueOf(row.get("name"));
            }
            if (score != null && score.compareTo(BigDecimal.valueOf(60)) < 0) {
                weakDims.add(row);
            }
        }
        if (total != null && total.compareTo(BigDecimal.valueOf(85)) >= 0) {
            drafts.add(rewardDraft("REWARD", "UNIT", targetName,
                    eventTitle + "处置效果评估总分 " + total + " 分（" + grade + "），指挥调度与协同处置成效突出",
                    "处置效果评估总分 ≥ 85 分",
                    "建议通报表扬并给予专项奖励"));
        } else if (fullMark) {
            drafts.add(rewardDraft("REWARD", "UNIT", targetName,
                    eventTitle + "处置效果评估中「" + fullMarkName + "」维度满分",
                    "处置效果评估「" + fullMarkName + "」维度得分 100 分",
                    "建议对相关岗位予以通报表扬"));
        }
        for (Map<String, Object> row : weakDims) {
            drafts.add(rewardDraft("DUTY", "UNIT", targetName,
                    eventTitle + "处置效果评估中「" + row.get("name") + "」维度仅 "
                            + row.get("score") + " 分，低于 60 分",
                    "处置效果评估「" + row.get("name") + "」维度得分 < 60 分",
                    "建议核实原因，形成整改责任清单并限期闭环"));
        }
        return drafts;
    }

    /**
     * 组装一条奖惩建议草案。
     *
     * @param kind       类型 REWARD 奖励 / DUTY 责任
     * @param targetType 对象类型 UNIT / PERSON
     * @param targetName 对象名称
     * @param deed       主要事迹或问题
     * @param basis      依据
     * @param measure    建议措施
     * @return 草案
     */
    private Map<String, Object> rewardDraft(String kind, String targetType, String targetName,
                                            String deed, String basis, String measure) {
        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("kind", kind);
        draft.put("targetType", targetType);
        draft.put("targetName", targetName);
        draft.put("deed", deed);
        draft.put("basis", basis);
        draft.put("measure", measure);
        return draft;
    }

    /**
     * 按体系一次查出全部指标，组装一级维度与二级指标树。
     *
     * @param systemId 指标体系ID
     * @return 维度列表（children 已挂载）
     */
    private List<EvalIndicator> indicatorTree(Long systemId) {
        if (systemId == null) {
            return List.of();
        }
        List<EvalIndicator> all = indicatorMapper.selectList(new LambdaQueryWrapper<EvalIndicator>()
                .eq(EvalIndicator::getSystemId, systemId)
                .orderByAsc(EvalIndicator::getLevel)
                .orderByAsc(EvalIndicator::getSortOrder)
                .orderByAsc(EvalIndicator::getIndicatorId));
        if (all == null || all.isEmpty()) {
            return List.of();
        }
        List<EvalIndicator> dimensions = new ArrayList<>();
        Map<Long, EvalIndicator> byId = new LinkedHashMap<>();
        for (EvalIndicator row : all) {
            boolean levelOne = Integer.valueOf(1).equals(row.getLevel());
            boolean rootByParent = Long.valueOf(0L).equals(row.getParentId())
                    && !Integer.valueOf(2).equals(row.getLevel());
            if (levelOne || rootByParent) {
                row.setChildren(new ArrayList<>());
                dimensions.add(row);
                byId.put(row.getIndicatorId(), row);
            }
        }
        for (EvalIndicator row : all) {
            if (byId.containsKey(row.getIndicatorId())) {
                continue;
            }
            boolean levelTwo = Integer.valueOf(2).equals(row.getLevel());
            boolean childByParent = row.getLevel() == null && row.getParentId() != null
                    && !Long.valueOf(0L).equals(row.getParentId());
            if (!levelTwo && !childByParent) {
                continue;
            }
            EvalIndicator parent = byId.get(row.getParentId());
            if (parent != null) {
                parent.getChildren().add(row);
            }
        }
        return dimensions;
    }

    public List<EvalReward> rewardList(Long taskId) {
        // 先校验任务存在、为损失评估且在当前可读范围，防止跨机构按 taskId 探测奖励（IDOR）
        requireLossTask(taskId);
        return rewardMapper.selectList(new LambdaQueryWrapper<EvalReward>()
                .eq(EvalReward::getTaskId, taskId)
                .orderByAsc(EvalReward::getKind)
                .orderByDesc(EvalReward::getCreateTime));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createReward(Long taskId, RewardRequest request) {
        EvalTask task = requireRewardWritable(taskId);
        validateReward(request.kind(), request.targetType(), request.targetName(), request.deed());
        EvalReward reward = new EvalReward();
        reward.setTaskId(taskId);
        reward.setEventId(task.getEventId());
        reward.setOrgId(task.getOrgId());
        reward.setKind(request.kind());
        reward.setTargetType(request.targetType());
        reward.setTargetId(request.targetId());
        reward.setTargetName(request.targetName().strip());
        reward.setDeed(request.deed().strip());
        reward.setBasis(trim(request.basis(), 500, true));
        reward.setMeasure(trim(request.measure(), 500, true));
        reward.setStatus("PENDING");
        rewardMapper.insert(reward);
        writeLog(reward, "CREATE", null, "PENDING", null);
        return reward.getRewardId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateReward(Long rewardId, RewardRequest request) {
        EvalReward reward = requireReward(rewardId);
        requireRewardWritable(reward.getTaskId());
        if (!"PENDING".equals(reward.getStatus())) {
            throw new ServiceException("只有待确认的建议可以修改");
        }
        validateReward(request.kind(), request.targetType(), request.targetName(), request.deed());
        reward.setKind(request.kind());
        reward.setTargetType(request.targetType());
        reward.setTargetId(request.targetId());
        reward.setTargetName(request.targetName().strip());
        reward.setDeed(request.deed().strip());
        reward.setBasis(trim(request.basis(), 500, true));
        reward.setMeasure(trim(request.measure(), 500, true));
        rewardMapper.updateById(reward);
        writeLog(reward, "EDIT", "PENDING", "PENDING", null);
    }

    /**
     * 逻辑删除待确认的奖励或责任建议。
     *
     * @param rewardId 建议ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteReward(Long rewardId) {
        EvalReward reward = requireReward(rewardId);
        requireRewardWritable(reward.getTaskId());
        if (!"PENDING".equals(reward.getStatus())) {
            throw new ServiceException("只有待确认的建议可以删除");
        }
        rewardMapper.deleteById(rewardId);
        writeLog(reward, "DELETE", "PENDING", "DELETED", null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmReward(Long rewardId, String note) {
        EvalReward reward = requireReward(rewardId);
        requireRewardWritable(reward.getTaskId());
        if (!Set.of("PENDING", "ADJUSTED").contains(reward.getStatus())) {
            throw new ServiceException("只有待确认或已调整的建议可以确认");
        }
        // 先记录真实原状态：ADJUSTED 状态确认时日志不能仍写成 PENDING
        String from = reward.getStatus();
        reward.setStatus("CONFIRMED");
        reward.setReviewedBy(bizScope.userId());
        reward.setReviewedAt(LocalDateTime.now(BUSINESS_ZONE));
        rewardMapper.updateById(reward);
        writeLog(reward, "CONFIRM", from, "CONFIRMED", note);
    }

    @Transactional(rollbackFor = Exception.class)
    public void adjustReward(Long rewardId, RewardAdjustRequest request) {
        EvalReward reward = requireReward(rewardId);
        requireRewardWritable(reward.getTaskId());
        if (!Set.of("PENDING", "CONFIRMED", "ADJUSTED").contains(reward.getStatus())) {
            throw new ServiceException("当前状态不能调整");
        }
        if (!StringUtils.hasText(request.measure())) {
            throw new ServiceException("请填写调整后的建议措施");
        }
        if (!StringUtils.hasText(request.basis())) {
            throw new ServiceException("请填写调整依据");
        }
        String from = reward.getStatus();
        reward.setMeasure(request.measure().strip());
        reward.setBasis(request.basis().strip());
        reward.setStatus("ADJUSTED");
        reward.setReviewedBy(bizScope.userId());
        reward.setReviewedAt(LocalDateTime.now(BUSINESS_ZONE));
        rewardMapper.updateById(reward);
        writeLog(reward, "ADJUST", from, "ADJUSTED", request.note());
    }

    @Transactional(rollbackFor = Exception.class)
    public void revokeReward(Long rewardId, String note) {
        EvalReward reward = requireReward(rewardId);
        requireRewardWritable(reward.getTaskId());
        if (!Set.of("PENDING", "CONFIRMED", "ADJUSTED").contains(reward.getStatus())) {
            throw new ServiceException("当前状态不能撤销");
        }
        if (!StringUtils.hasText(note)) {
            throw new ServiceException("请填写撤销原因");
        }
        String from = reward.getStatus();
        reward.setStatus("REVOKED");
        reward.setReviewedBy(bizScope.userId());
        reward.setReviewedAt(LocalDateTime.now(BUSINESS_ZONE));
        rewardMapper.updateById(reward);
        writeLog(reward, "REVOKE", from, "REVOKED", note);
    }

    public List<EvalRewardLog> rewardLogs(Long rewardId) {
        EvalReward reward = requireReward(rewardId);
        bizScope.assertReadable(reward.getOrgId());
        return rewardLogMapper.selectList(new LambdaQueryWrapper<EvalRewardLog>()
                .eq(EvalRewardLog::getRewardId, rewardId)
                .orderByDesc(EvalRewardLog::getLogId));
    }

    // ------------------------------------------------------------------ 内部
    private EvalCostItem costRow(EvalTask task, String category, String name, String spec, BigDecimal quantity,
                                 String unit, BigDecimal price, String sourceRef) {
        EvalCostItem row = new EvalCostItem();
        row.setTaskId(task.getTaskId());
        row.setEventId(task.getEventId());
        row.setOrgId(task.getOrgId());
        row.setCategory(category);
        row.setItemName(trim(name, 100, false));
        row.setSpec(trim(spec, 100, true));
        row.setQuantity(quantity);
        row.setUnit(trim(unit, 20, true));
        row.setUnitPrice(price);
        row.setAmount(quantity.multiply(price).setScale(2, RoundingMode.HALF_UP));
        row.setSourceType("AUTO");
        row.setSourceRef(trim(sourceRef, 100, true));
        row.setEditedFlag(0);
        if (price.signum() == 0) {
            row.setNote("待补单价");
        }
        return row;
    }

    private boolean autoRowChanged(EvalCostItem row, CostInput input, BigDecimal quantity, BigDecimal unitPrice) {
        return !Objects.equals(row.getItemName(), StringUtils.hasText(input.itemName()) ? input.itemName().strip()
                : row.getItemName())
                || !Objects.equals(row.getSpec(), trim(input.spec(), 100, true))
                || !Objects.equals(row.getUnit(), trim(input.unit(), 20, true))
                || row.getQuantity() == null || row.getQuantity().compareTo(quantity) != 0
                || row.getUnitPrice() == null || row.getUnitPrice().compareTo(unitPrice) != 0;
    }

    private Map<String, BigDecimal> sumByCategory(List<EvalCostItem> items) {
        return items.stream().collect(Collectors.groupingBy(EvalCostItem::getCategory,
                LinkedHashMap::new,
                Collectors.reducing(BigDecimal.ZERO, item -> nvl(item.getAmount()), BigDecimal::add)));
    }

    private List<EvalCostItem> costItems(Long taskId) {
        return costMapper.selectList(new LambdaQueryWrapper<EvalCostItem>()
                .eq(EvalCostItem::getTaskId, taskId)
                .orderByAsc(EvalCostItem::getCategory)
                .orderByAsc(EvalCostItem::getCostItemId));
    }

    private List<EvalLossItem> lossItems(Long taskId) {
        return lossMapper.selectList(new LambdaQueryWrapper<EvalLossItem>()
                .eq(EvalLossItem::getTaskId, taskId)
                .orderByAsc(EvalLossItem::getCategory)
                .orderByAsc(EvalLossItem::getLossItemId));
    }

    private List<Map<String, Object>> parseMaps(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {
            });
        } catch (Exception ex) {
            return List.of();
        }
    }

    private BigDecimal decimalValue(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private Long longValue(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String stringValue(Object value, String fallback) {
        return value == null || !StringUtils.hasText(String.valueOf(value)) ? fallback : String.valueOf(value);
    }

    private EvalTask requireLossTask(Long taskId) {
        EvalTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("评估任务不存在");
        }
        if (!"LOSS".equals(task.getEvalType()) || task.getEventId() == null) {
            throw new ServiceException("只有灾害损失评估可以录入成本与损失");
        }
        bizScope.assertReadable(task.getOrgId());
        return task;
    }

    private EvalTask requireWritableTask(Long taskId) {
        EvalTask task = requireLossTask(taskId);
        bizScope.assertLocalWrite();
        if (!Objects.equals(bizScope.currentOrgId(), task.getOrgId())) {
            throw new ServiceException("只能办理本机构的评估任务");
        }
        if (!"DRAFT".equals(task.getStatus())) {
            throw new ServiceException("评估任务已确认，请先撤回确认再修改");
        }
        return task;
    }

    private EvalTask requireRewardWritable(Long taskId) {
        EvalTask task = requireLossTask(taskId);
        bizScope.assertLocalWrite();
        if (!Objects.equals(bizScope.currentOrgId(), task.getOrgId())) {
            throw new ServiceException("只能办理本机构的评估任务");
        }
        if (Set.of("REPORTED", "ARCHIVED", "CANCELLED").contains(task.getStatus())) {
            throw new ServiceException("评估任务已生成报告或取消，不能修改奖励与责任");
        }
        return task;
    }

    private EvalReward requireReward(Long rewardId) {
        EvalReward reward = rewardMapper.selectById(rewardId);
        if (reward == null) {
            throw new ServiceException("奖励与责任记录不存在");
        }
        bizScope.assertReadable(reward.getOrgId());
        return reward;
    }

    private void validateReward(String kind, String targetType, String targetName, String deed) {
        if (!REWARD_KINDS.contains(kind)) {
            throw new ServiceException("建议类型不支持");
        }
        if (!TARGET_TYPES.contains(targetType)) {
            throw new ServiceException("对象类型不支持");
        }
        if (!StringUtils.hasText(targetName)) {
            throw new ServiceException("请填写对象名称");
        }
        if (!StringUtils.hasText(deed)) {
            throw new ServiceException("请填写主要事迹或主要问题");
        }
    }

    private void writeLog(EvalReward reward, String action, String from, String to, String note) {
        EvalRewardLog log = new EvalRewardLog();
        log.setRewardId(reward.getRewardId());
        log.setAction(action);
        log.setStatusFrom(from);
        log.setStatusTo(to);
        log.setNote(trim(note, 500, true));
        log.setOperator(userName());
        log.setOperatorId(bizScope.userId());
        log.setLogTime(LocalDateTime.now(BUSINESS_ZONE));
        rewardLogMapper.insert(log);
    }

    private String userName() {
        SysUser user = userMapper.selectById(bizScope.userId());
        return user == null ? "系统" : user.getNickName();
    }

    private EvalSetting settingOf(Long orgId) {
        EvalSetting setting = settingMapper.selectOne(new LambdaQueryWrapper<EvalSetting>()
                .eq(EvalSetting::getOrgId, orgId).last("LIMIT 1"));
        if (setting != null) {
            return setting;
        }
        setting = new EvalSetting();
        setting.setOrgId(orgId);
        setting.setLaborPrice(BigDecimal.ZERO);
        setting.setVehiclePrice(BigDecimal.ZERO);
        setting.setEquipmentPrice(BigDecimal.ZERO);
        return setting;
    }

    private boolean editable(EvalTask task) {
        return "DRAFT".equals(task.getStatus())
                && !bizScope.includeChildren()
                && Objects.equals(bizScope.currentOrgId(), task.getOrgId());
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String trim(String value, int max, boolean nullWhenBlank) {
        if (!StringUtils.hasText(value)) {
            return nullWhenBlank ? null : "";
        }
        String text = value.strip();
        return text.length() > max ? text.substring(0, max) : text;
    }

    /** 纯文本转换：成本项名称拼装不套用 CSV 公式转义前缀。 */
    private String safe(String value) {
        return value == null ? "" : value;
    }
}
