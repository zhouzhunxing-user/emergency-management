package com.jtzn.emergency.resource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.CrossProvinceSharePort;
import com.jtzn.emergency.resource.entity.ResourceCategory;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceShareRecord;
import com.jtzn.emergency.resource.entity.ResourceShareRule;
import com.jtzn.emergency.resource.entity.ResourceWarehouse;
import com.jtzn.emergency.resource.mapper.ResourceCategoryMapper;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.mapper.ResourceShareRecordMapper;
import com.jtzn.emergency.resource.mapper.ResourceShareRuleMapper;
import com.jtzn.emergency.resource.mapper.ResourceWarehouseMapper;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 应急资源自动共享触发器：物资台账发生实际变更后，按本机构已启用的自动/协议共享规则
 * 生成共享台账并推送：命中平台内机构的直发站内信并等待对方确认接收，未命中的外部单位走邻省端口。
 * <p>
 * 刻意不注入 {@link ResourceKnowledgeService}（它反向依赖 {@code ResourceMaterialService}），
 * 只用 Mapper、通知能力与端口，保证零循环依赖；同时本类不加入任何业务事务边界，
 * 所有异常在此吞掉，绝不影响主库存/台账事务提交。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceAutoShareService {

    /** 共享台账 target 列长度上限 */
    private static final int TARGET_MAX = 200;
    /** 共享台账 scope 列长度上限（留余量，避免超长插入失败） */
    private static final int SCOPE_MAX = 950;
    /** 规则未配置接收方时的兜底对象 */
    private static final String DEFAULT_TARGET = "邻省交通运输主管部门";
    /** 自动共享固定渠道（外部单位） */
    private static final String CHANNEL = "邻省推送";
    /** 平台内机构共享渠道 */
    private static final String CHANNEL_INTERNAL = "业务版移动端";
    /** 共享模式：人工，规则为人工时不自动触发 */
    private static final String MODE_MANUAL = "MANUAL";
    /** 共享模式：自动，规则未填时按自动处理 */
    private static final String MODE_AUTO = "AUTO";
    /** 分类分隔符：中英文逗号、顿号、分号、斜杠与空白 */
    private static final String CATEGORY_SPLIT_REGEX = "[,，、;/\\s]+";
    /** 接收方分隔符：中英文逗号、顿号、分号 */
    private static final String TARGET_SPLIT_REGEX = "[,，、;；]+";

    /** 业务时区：共享时间统一按北京时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final ResourceShareRuleMapper shareRuleMapper;
    private final ResourceShareRecordMapper shareRecordMapper;
    private final ResourceMaterialMapper materialMapper;
    private final ResourceCategoryMapper categoryMapper;
    private final ResourceSupport support;
    private final CrossProvinceSharePort crossProvinceSharePort;

    /** 平台内机构目录：用于把规则接收方名称解析为平台内机构ID */
    private SysOrgMapper sysOrgMapper;
    /** 平台内共享站内信 */
    private NoticeService noticeService;
    /** 站内信模板渲染 */
    private CommonTemplateService templateService;
    /** 仓库名称查询：用于共享摘要保留可读存放位置 */
    @Autowired(required = false)
    private ResourceWarehouseMapper warehouseMapper;

    /**
     * 运行期构造器：注入平台内分流所需依赖。
     *
     * @param shareRuleMapper        共享规则 Mapper
     * @param shareRecordMapper      共享记录 Mapper
     * @param materialMapper         物资 Mapper
     * @param categoryMapper         分类 Mapper
     * @param support                机构与操作人支撑
     * @param crossProvinceSharePort 邻省共享端口
     * @param sysOrgMapper           机构 Mapper
     * @param noticeService          站内信服务
     * @param templateService        站内信模板服务
     */
    @Autowired
    public ResourceAutoShareService(ResourceShareRuleMapper shareRuleMapper,
                                    ResourceShareRecordMapper shareRecordMapper,
                                    ResourceMaterialMapper materialMapper,
                                    ResourceCategoryMapper categoryMapper,
                                    ResourceSupport support,
                                    CrossProvinceSharePort crossProvinceSharePort,
                                    SysOrgMapper sysOrgMapper,
                                    NoticeService noticeService,
                                    CommonTemplateService templateService) {
        this.shareRuleMapper = shareRuleMapper;
        this.shareRecordMapper = shareRecordMapper;
        this.materialMapper = materialMapper;
        this.categoryMapper = categoryMapper;
        this.support = support;
        this.crossProvinceSharePort = crossProvinceSharePort;
        this.sysOrgMapper = sysOrgMapper;
        this.noticeService = noticeService;
        this.templateService = templateService;
    }

    /**
     * 物资台账变更后触发自动共享。
     * <p>
     * 异常隔离铁律：任何异常只记 warn，不向上抛，避免把自动共享的失败传染给库存/台账事务。
     *
     * @param orgId      物资归属机构
     * @param materialId 物资ID
     */
    public void triggerOnMaterialChanged(Long orgId, Long materialId) {
        try {
            if (orgId == null || materialId == null) {
                return;
            }
            ResourceMaterial material = materialMapper.selectById(materialId);
            // 物资不存在、跨机构、已停用都不对外推送
            if (material == null || !orgId.equals(material.getOrgId())
                    || !Integer.valueOf(1).equals(material.getStatus())) {
                return;
            }
            String categoryName = categoryName(material.getCategoryId());
            List<ResourceShareRule> rules = shareRuleMapper.selectList(new LambdaQueryWrapper<ResourceShareRule>()
                    .eq(ResourceShareRule::getOrgId, orgId)
                    .eq(ResourceShareRule::getEnabled, 1));
            for (ResourceShareRule rule : rules) {
                if (!matches(rule, categoryName)) {
                    continue;
                }
                share(rule, orgId, material);
            }
        } catch (Exception ex) {
            log.warn("资源变更自动共享触发失败：orgId={}，materialId={}", orgId, materialId, ex);
        }
    }

    /**
     * 判断规则是否命中本次物资。
     *
     * @param rule         共享规则
     * @param categoryName 物资分类名，可空
     * @return 是否命中
     */
    private boolean matches(ResourceShareRule rule, String categoryName) {
        String mode = StringUtils.hasText(rule.getShareMode()) ? rule.getShareMode().strip() : MODE_AUTO;
        if (MODE_MANUAL.equalsIgnoreCase(mode)) {
            return false;
        }
        String categories = rule.getCategories();
        // 规则未限定分类视为全部物资分类
        if (!StringUtils.hasText(categories)) {
            return true;
        }
        if (!StringUtils.hasText(categoryName)) {
            // 物资无分类名时，无法与规则分类词对齐，按不命中处理，避免误推送
            return false;
        }
        String category = categoryName.strip();
        return Arrays.stream(categories.strip().split(CATEGORY_SPLIT_REGEX))
                .map(String::strip)
                .filter(StringUtils::hasText)
                .anyMatch(word -> word.equals(category) || category.contains(word) || word.contains(category));
    }

    /**
     * 按命中规则生成共享台账：接收方逐条拆分，平台内机构直发 SENT + 站内信，外部单位走跨省端口。
     *
     * @param rule     命中的共享规则
     * @param orgId    物资归属机构
     * @param material 变更的物资
     */
    private void share(ResourceShareRule rule, Long orgId, ResourceMaterial material) {
        List<String> targetNames = targetNamesOf(rule);
        Map<String, Long> orgNameToId = enabledOrgNameMap(orgId);
        String shareMode = StringUtils.hasText(rule.getShareMode()) ? rule.getShareMode().strip() : MODE_AUTO;
        String materialIds = String.valueOf(material.getMaterialId());
        for (String targetName : targetNames) {
            Long matchedOrgId = orgNameToId.get(targetName);
            ResourceShareRecord record = new ResourceShareRecord();
            record.setOrgId(orgId);
            record.setTarget(truncate(targetName, TARGET_MAX));
            record.setShareMode(shareMode);
            record.setScope(truncate(scopeOf(material), SCOPE_MAX));
            record.setMaterialIds(materialIds);
            record.setFormat("TEXT");
            record.setShareTime(LocalDateTime.now(BUSINESS_ZONE));
            record.setOperator("系统自动推送");
            if (matchedOrgId != null) {
                record.setTargetOrgId(matchedOrgId);
                record.setChannel(CHANNEL_INTERNAL);
                record.setRecordStatus("SENT");
                shareRecordMapper.insert(record);
                notifyInternalShare(matchedOrgId, record);
                log.info("资源变更自动共享（平台内）：orgId={}，target={}，targetOrgId={}，materialId={}",
                        orgId, record.getTarget(), matchedOrgId, material.getMaterialId());
            } else {
                record.setTargetOrgId(null);
                record.setChannel(CHANNEL);
                record.setRecordStatus("PENDING");
                shareRecordMapper.insert(record);
                // 与手工共享口径一致：模拟推送落 SIMULATED，绝不再永久卡 PENDING
                PortResult result = crossProvinceSharePort.push(record.getRecordId());
                String status = PortResult.SUCCESS.equals(result.result()) ? "SENT"
                        : PortResult.FAILED.equals(result.result()) ? "FAILED" : "SIMULATED";
                record.setRecordStatus(status);
                shareRecordMapper.updateById(record);
                log.info("资源变更自动共享（外部）：orgId={}，target={}，materialId={}，status={}",
                        orgId, record.getTarget(), material.getMaterialId(), status);
            }
        }
    }

    /**
     * 拆分规则接收方：为空时按兜底对象处理，去重保序。
     *
     * @param rule 共享规则
     * @return 接收方名称列表
     */
    private List<String> targetNamesOf(ResourceShareRule rule) {
        String raw = rule.getTarget();
        if (!StringUtils.hasText(raw)) {
            return List.of(DEFAULT_TARGET);
        }
        List<String> names = Arrays.stream(raw.strip().split(TARGET_SPLIT_REGEX))
                .map(String::strip)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        return names.isEmpty() ? List.of(DEFAULT_TARGET) : names;
    }

    /**
     * 启用机构名称映射：排除发起方自身，避免把共享发给自己。
     *
     * @param excludeOrgId 发起方机构ID
     * @return 机构名称 -> 机构ID
     */
    private Map<String, Long> enabledOrgNameMap(Long excludeOrgId) {
        if (sysOrgMapper == null) {
            return Map.of();
        }
        List<SysOrg> orgs = sysOrgMapper.selectList(new LambdaQueryWrapper<SysOrg>()
                .eq(SysOrg::getStatus, 1));
        if (orgs == null || orgs.isEmpty()) {
            return Map.of();
        }
        Map<String, Long> result = new HashMap<>();
        for (SysOrg org : orgs) {
            if (org.getOrgId() == null || Objects.equals(org.getOrgId(), excludeOrgId)
                    || !StringUtils.hasText(org.getOrgName())) {
                continue;
            }
            result.putIfAbsent(org.getOrgName().strip(), org.getOrgId());
        }
        return result;
    }

    /**
     * 平台内共享站内信：接收方点击直接落位「我收到的」列表，异常吞掉不影响主事务。
     *
     * @param targetOrgId 接收机构
     * @param record      共享记录
     */
    private void notifyInternalShare(Long targetOrgId, ResourceShareRecord record) {
        if (noticeService == null || templateService == null) {
            return;
        }
        try {
            Set<Long> receivers = new LinkedHashSet<>();
            List<Long> viewReceivers = noticeService.receiversByPermission(targetOrgId, "resource:share:view");
            if (viewReceivers != null) {
                receivers.addAll(viewReceivers);
            }
            List<Long> materialReceivers = noticeService.receiversByPermission(targetOrgId, "resource:material:list");
            if (materialReceivers != null) {
                receivers.addAll(materialReceivers);
            }
            receivers.remove(null);
            if (receivers.isEmpty()) {
                return;
            }
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("orgName", support.orgName(targetOrgId));
            vars.put("fromOrgName", support.orgName(record.getOrgId()));
            vars.put("count", "1");
            vars.put("summary", record.getScope());
            String title = templateService.title(targetOrgId, "RESOURCE_SHARE_INCOMING", vars);
            if (!StringUtils.hasText(title)) {
                return;
            }
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("RESOURCE_SHARE_INCOMING")
                    .orgId(targetOrgId)
                    .bizType("RESOURCE_SHARE")
                    .bizId(record.getRecordId())
                    .bizPath("/resource/share?tab=records&direction=INBOUND")
                    .title(title)
                    .content(templateService.content(targetOrgId, "RESOURCE_SHARE_INCOMING", vars))
                    .dedupKey("RES_AUTO_SHARE_IN:" + record.getRecordId())
                    .receiverIds(new ArrayList<>(receivers))
                    .build());
        } catch (RuntimeException ex) {
            log.warn("自动共享平台内站内信发送失败：recordId={}，targetOrgId={}", record.getRecordId(), targetOrgId, ex);
        }
    }

    /**
     * 共享内容摘要：物资名称 + 可调拨数量 + 单位（有仓库名时附存放仓库）。
     *
     * @param material 物资
     * @return 摘要文本
     */
    private String scopeOf(ResourceMaterial material) {
        BigDecimal qty = material.getQuantity() == null ? BigDecimal.ZERO : material.getQuantity();
        if (material.getSelfReserveQty() != null && material.getSelfReserveQty().compareTo(BigDecimal.ZERO) > 0) {
            qty = qty.subtract(material.getSelfReserveQty()).max(BigDecimal.ZERO);
        }
        String quantity = qty.stripTrailingZeros().toPlainString();
        String unit = material.getUnit() == null ? "" : material.getUnit();
        String warehouseName = warehouseNameOf(material.getWarehouseId());
        String suffix = StringUtils.hasText(warehouseName) ? "（" + warehouseName + "）" : "";
        return material.getMaterialName() + " " + quantity + unit + suffix;
    }

    /**
     * 查询物资存放仓库名称，查不到返回空串。
     *
     * @param warehouseId 仓库ID
     * @return 仓库名称
     */
    private String warehouseNameOf(Long warehouseId) {
        if (warehouseId == null || warehouseMapper == null) {
            return "";
        }
        ResourceWarehouse warehouse = warehouseMapper.selectById(warehouseId);
        return warehouse == null || warehouse.getWarehouseName() == null ? "" : warehouse.getWarehouseName();
    }

    /**
     * 查物资分类名，查不到返回空串。
     *
     * @param categoryId 分类ID
     * @return 分类名
     */
    private String categoryName(Long categoryId) {
        if (categoryId == null) {
            return "";
        }
        ResourceCategory category = categoryMapper.selectById(categoryId);
        return category == null || category.getCategoryName() == null ? "" : category.getCategoryName();
    }

    /**
     * 按列上限截断。
     *
     * @param value 原值
     * @param max   上限
     * @return 截断后的值
     */
    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
