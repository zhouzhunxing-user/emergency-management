package com.jtzn.emergency.resource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.CrossProvinceSharePort;
import com.jtzn.emergency.resource.entity.ResourceCategory;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceShareRecord;
import com.jtzn.emergency.resource.entity.ResourceShareRule;
import com.jtzn.emergency.resource.mapper.ResourceCategoryMapper;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.mapper.ResourceShareRecordMapper;
import com.jtzn.emergency.resource.mapper.ResourceShareRuleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

/**
 * 应急资源自动共享触发器：物资台账发生实际变更后，按本机构已启用的自动/协议共享规则
 * 生成共享台账并推送邻省端口，打通「自动共享规则」从配置到执行的闭环。
 * <p>
 * 刻意不注入 {@link ResourceKnowledgeService}（它反向依赖 {@code ResourceMaterialService}），
 * 只用 Mapper 与端口，保证零循环依赖；同时本类不加入任何业务事务边界，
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
    /** 自动共享固定渠道 */
    private static final String CHANNEL = "邻省推送";
    /** 共享模式：人工，规则为人工时不自动触发 */
    private static final String MODE_MANUAL = "MANUAL";
    /** 共享模式：自动，规则未填时按自动处理 */
    private static final String MODE_AUTO = "AUTO";
    /** 分类分隔符：中英文逗号、顿号、分号、斜杠与空白 */
    private static final String CATEGORY_SPLIT_REGEX = "[,，、;/\\s]+";

    /** 业务时区：共享时间统一按北京时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final ResourceShareRuleMapper shareRuleMapper;
    private final ResourceShareRecordMapper shareRecordMapper;
    private final ResourceMaterialMapper materialMapper;
    private final ResourceCategoryMapper categoryMapper;
    private final ResourceSupport support;
    private final CrossProvinceSharePort crossProvinceSharePort;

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
     * 按命中规则生成一条共享台账并推送邻省端口，口径与手工导出共享保持一致。
     *
     * @param rule     命中的共享规则
     * @param orgId    物资归属机构
     * @param material 变更的物资
     */
    private void share(ResourceShareRule rule, Long orgId, ResourceMaterial material) {
        ResourceShareRecord record = new ResourceShareRecord();
        record.setOrgId(orgId);
        record.setTarget(StringUtils.hasText(rule.getTarget())
                ? truncate(rule.getTarget().strip(), TARGET_MAX) : DEFAULT_TARGET);
        record.setChannel(CHANNEL);
        record.setShareMode(StringUtils.hasText(rule.getShareMode()) ? rule.getShareMode().strip() : MODE_AUTO);
        record.setScope(truncate(scopeOf(material), SCOPE_MAX));
        record.setFormat("TEXT");
        record.setShareTime(LocalDateTime.now(BUSINESS_ZONE));
        record.setRecordStatus("PENDING");
        record.setOperator("系统自动推送");
        shareRecordMapper.insert(record);
        // 与 ResourceKnowledgeService.exportShare 完全一致的结果口径
        PortResult result = crossProvinceSharePort.push(record.getRecordId());
        // 与手工共享口径一致：模拟推送落 SIMULATED，绝不再永久卡 PENDING
        String status = PortResult.SUCCESS.equals(result.result()) ? "SENT"
                : PortResult.FAILED.equals(result.result()) ? "FAILED" : "SIMULATED";
        record.setRecordStatus(status);
        shareRecordMapper.updateById(record);
        log.info("资源变更自动共享：orgId={}，target={}，materialId={}，status={}",
                orgId, record.getTarget(), material.getMaterialId(), status);
    }

    /**
     * 共享内容摘要：物资名称 + 数量 + 单位。
     *
     * @param material 物资
     * @return 摘要文本
     */
    private String scopeOf(ResourceMaterial material) {
        String quantity = material.getQuantity() == null ? "0" : material.getQuantity().stripTrailingZeros().toPlainString();
        String unit = material.getUnit() == null ? "" : material.getUnit();
        return material.getMaterialName() + " " + quantity + unit;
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
