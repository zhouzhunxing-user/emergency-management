package com.jtzn.emergency.evaluation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.evaluation.entity.EvalSetting;
import com.jtzn.emergency.evaluation.mapper.EvalSettingMapper;
import com.jtzn.emergency.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 应急评估设置：按机构维护评估周期、级别范围、时限与价格参数。
 */
@Service
@RequiredArgsConstructor
public class EvalSettingService {

    private static final Set<String> CYCLES = Set.of("YEAR", "HALF_YEAR", "QUARTER");
    private static final List<String> LEVELS = List.of("Ⅰ级", "Ⅱ级", "Ⅲ级", "Ⅳ级");
    private static final String DEFAULT_ARRIVE_TARGET = "{\"Ⅰ级\":20,\"Ⅱ级\":30,\"Ⅲ级\":45,\"Ⅳ级\":60}";

    private final EvalSettingMapper settingMapper;
    private final com.jtzn.emergency.system.mapper.SysOrgMapper orgMapper;
    private final BizScope bizScope;
    private final ObjectMapper objectMapper;

    /**
     * 查询本机构设置，不存在时返回默认值；本级可写视图下自动创建。
     *
     * @return 评估设置
     */
    public EvalSetting get() {
        Long orgId = bizScope.currentOrgId();
        EvalSetting setting = settingMapper.selectOne(new LambdaQueryWrapper<EvalSetting>()
                .eq(EvalSetting::getOrgId, orgId)
                .last("LIMIT 1"));
        // 无记录时只读返回默认值，避免并发读触发 uk_eval_setting_org 撞唯一键
        return setting != null ? setting : defaults(orgId);
    }

    /**
     * 保存本机构设置。
     *
     * @param request 设置内容
     * @return 设置ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long save(EvalSetting request) {
        bizScope.assertLocalWrite();
        String cycle = StringUtils.hasText(request.getCycleType()) ? request.getCycleType() : "YEAR";
        if (!CYCLES.contains(cycle)) {
            throw new ServiceException("评估周期不支持");
        }
        validateLevels(request.getEffectRequiredLevels(), "处置效果评估级别");
        validateLevels(request.getLossRequiredLevels(), "灾害损失评估级别");
        int deadline = request.getEvalDeadlineDays() == null ? 30 : request.getEvalDeadlineDays();
        if (deadline < 1 || deadline > 365) {
            throw new ServiceException("评估时限须在 1-365 天之间");
        }
        validateArriveTarget(request.getArriveTargetMinutes());
        if (request.getStaffStandardCount() != null && request.getStaffStandardCount() < 0) {
            throw new ServiceException("人员标准数不能小于0");
        }
        validatePrice(request.getLaborPrice(), "人工单价");
        validatePrice(request.getVehiclePrice(), "车辆单价");
        validatePrice(request.getEquipmentPrice(), "装备单价");
        BigDecimal lowLine = request.getPlanLowScoreLine() == null ? BigDecimal.valueOf(70) : request.getPlanLowScoreLine();
        if (lowLine.compareTo(BigDecimal.ZERO) < 0 || lowLine.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new ServiceException("预案低分线须在 0-100 之间");
        }
        Long orgId = bizScope.currentOrgId();
        // 先锁机构行，再二次判定 insert/update，彻底消除首次并发保存撞唯一索引
        if (orgMapper.lockDutyConfiguration(orgId) == null) {
            throw new ServiceException("当前机构不存在");
        }
        EvalSetting entity = settingMapper.selectOne(new LambdaQueryWrapper<EvalSetting>()
                .eq(EvalSetting::getOrgId, orgId)
                .last("LIMIT 1"));
        if (entity == null) {
            entity = new EvalSetting();
            entity.setOrgId(orgId);
        }
        entity.setCycleType(cycle);
        entity.setEffectRequiredLevels(normalizeLevels(request.getEffectRequiredLevels()));
        entity.setLossRequiredLevels(normalizeLevels(request.getLossRequiredLevels()));
        entity.setEvalDeadlineDays(deadline);
        entity.setArriveTargetMinutes(StringUtils.hasText(request.getArriveTargetMinutes())
                ? request.getArriveTargetMinutes() : DEFAULT_ARRIVE_TARGET);
        entity.setStaffStandardCount(request.getStaffStandardCount() == null ? 0 : request.getStaffStandardCount());
        entity.setLaborPrice(request.getLaborPrice() == null ? BigDecimal.ZERO : request.getLaborPrice());
        entity.setVehiclePrice(request.getVehiclePrice() == null ? BigDecimal.ZERO : request.getVehiclePrice());
        entity.setEquipmentPrice(request.getEquipmentPrice() == null ? BigDecimal.ZERO : request.getEquipmentPrice());
        entity.setPlanLowScoreLine(lowLine);
        if (entity.getSettingId() == null) {
            settingMapper.insert(entity);
        } else {
            settingMapper.updateById(entity);
        }
        return entity.getSettingId();
    }

    private EvalSetting defaults(Long orgId) {
        EvalSetting setting = new EvalSetting();
        setting.setOrgId(orgId);
        setting.setCycleType("YEAR");
        setting.setEffectRequiredLevels("Ⅰ级,Ⅱ级,Ⅲ级");
        setting.setLossRequiredLevels("Ⅰ级,Ⅱ级,Ⅲ级");
        setting.setEvalDeadlineDays(30);
        setting.setArriveTargetMinutes(DEFAULT_ARRIVE_TARGET);
        setting.setStaffStandardCount(0);
        setting.setLaborPrice(BigDecimal.ZERO);
        setting.setVehiclePrice(BigDecimal.ZERO);
        setting.setEquipmentPrice(BigDecimal.ZERO);
        setting.setPlanLowScoreLine(BigDecimal.valueOf(70));
        return setting;
    }

    private void validateLevels(String text, String label) {
        if (!StringUtils.hasText(text)) {
            return;
        }
        for (String level : text.split(",")) {
            if (StringUtils.hasText(level) && !LEVELS.contains(level.strip())) {
                throw new ServiceException(label + "包含不支持的级别：" + level);
            }
        }
    }

    private String normalizeLevels(String text) {
        return StringUtils.hasText(text) ? text.strip() : "Ⅰ级,Ⅱ级,Ⅲ级";
    }

    private void validateArriveTarget(String json) {
        if (!StringUtils.hasText(json)) {
            return;
        }
        try {
            Map<?, ?> map = objectMapper.readValue(json, Map.class);
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!LEVELS.contains(String.valueOf(entry.getKey()))) {
                    throw new ServiceException("到场时限包含不支持的级别：" + entry.getKey());
                }
                int minutes = Integer.parseInt(String.valueOf(entry.getValue()));
                if (minutes <= 0 || minutes > 600) {
                    throw new ServiceException("到场时限须在 1-600 分钟之间");
                }
            }
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException("到场时限目标格式不正确");
        }
    }

    private void validatePrice(BigDecimal price, String label) {
        if (price != null && price.compareTo(BigDecimal.ZERO) < 0) {
            throw new ServiceException(label + "不能小于0");
        }
    }
}
