package com.jtzn.emergency.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanSetting;
import com.jtzn.emergency.plan.mapper.PlanSettingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 应急预案配置：复审周期与提醒天数。
 */
@Service
@RequiredArgsConstructor
public class PlanSettingService {

    private final PlanSettingMapper settingMapper;
    private final PlanSupport support;

    public PlanSetting get() {
        PlanSetting setting = find(support.currentOrgId());
        if (setting != null) {
            return setting;
        }
        PlanSetting defaults = new PlanSetting();
        defaults.setOrgId(support.currentOrgId());
        defaults.setReviewCycleMonths(12);
        defaults.setReviewWarnDays(30);
        defaults.setDrillWarnDays(7);
        return defaults;
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(PlanSetting request) {
        support.assertLocalWrite();
        if (request.getReviewCycleMonths() == null || request.getReviewCycleMonths() < 1
                || request.getReviewCycleMonths() > 60) {
            throw new ServiceException("复审周期需在 1—60 个月之间");
        }
        if (request.getReviewWarnDays() == null || request.getReviewWarnDays() < 0
                || request.getReviewWarnDays() > 180) {
            throw new ServiceException("复审提醒天数需在 0—180 天之间");
        }
        if (request.getDrillWarnDays() == null || request.getDrillWarnDays() < 0
                || request.getDrillWarnDays() > 90) {
            throw new ServiceException("演练提醒天数需在 0—90 天之间");
        }
        PlanSetting entity = find(support.currentOrgId());
        if (entity == null) {
            request.setOrgId(support.currentOrgId());
            settingMapper.insert(request);
            return;
        }
        settingMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PlanSetting>()
                .eq(PlanSetting::getSettingId, entity.getSettingId())
                .set(PlanSetting::getReviewCycleMonths, request.getReviewCycleMonths())
                .set(PlanSetting::getReviewWarnDays, request.getReviewWarnDays())
                .set(PlanSetting::getDrillWarnDays, request.getDrillWarnDays())
                .set(PlanSetting::getRemark, request.getRemark()));
    }

    /**
     * 机构配置，缺省返回默认值。
     */
    public PlanSetting of(Long orgId) {
        PlanSetting setting = find(orgId);
        if (setting != null) {
            return setting;
        }
        PlanSetting defaults = new PlanSetting();
        defaults.setOrgId(orgId);
        defaults.setReviewCycleMonths(12);
        defaults.setReviewWarnDays(30);
        defaults.setDrillWarnDays(7);
        return defaults;
    }

    private PlanSetting find(Long orgId) {
        return settingMapper.selectOne(new LambdaQueryWrapper<PlanSetting>()
                .eq(PlanSetting::getOrgId, orgId)
                .last("LIMIT 1"));
    }
}
