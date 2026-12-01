package com.jtzn.emergency.resource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.resource.entity.ResourceSetting;
import com.jtzn.emergency.resource.mapper.ResourceSettingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * 应急资源统一配置：资质提醒天数、盘点周期。
 */
@Service
@RequiredArgsConstructor
public class ResourceSettingService {

    private static final Set<String> CYCLES = Set.of("NONE", "MONTHLY", "QUARTERLY");
    private static final int DEFAULT_WARN_DAYS = 60;

    private final ResourceSettingMapper settingMapper;
    private final ResourceSupport support;

    public ResourceSetting get() {
        return settingOf(support.currentOrgId());
    }

    /**
     * 指定机构配置，未配置时返回默认值。
     *
     * @param orgId 机构ID
     * @return 配置
     */
    public ResourceSetting settingOf(Long orgId) {
        ResourceSetting setting = settingMapper.selectOne(new LambdaQueryWrapper<ResourceSetting>()
                .eq(ResourceSetting::getOrgId, orgId)
                .last("LIMIT 1"));
        if (setting != null) {
            return setting;
        }
        ResourceSetting fallback = new ResourceSetting();
        fallback.setOrgId(orgId);
        fallback.setCertWarnDays(DEFAULT_WARN_DAYS);
        fallback.setCheckCycle("NONE");
        return fallback;
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(ResourceSetting request) {
        support.assertLocalWrite();
        int warnDays = request.getCertWarnDays() == null ? DEFAULT_WARN_DAYS : request.getCertWarnDays();
        if (warnDays < 0 || warnDays > 365) {
            throw new ServiceException("资质提醒天数须在 0-365 之间");
        }
        String cycle = request.getCheckCycle() == null ? "NONE" : request.getCheckCycle();
        if (!CYCLES.contains(cycle)) {
            throw new ServiceException("盘点周期不支持");
        }
        Long orgId = support.currentOrgId();
        ResourceSetting entity = settingMapper.selectOne(new LambdaQueryWrapper<ResourceSetting>()
                .eq(ResourceSetting::getOrgId, orgId)
                .last("LIMIT 1"));
        if (entity == null) {
            entity = new ResourceSetting();
            entity.setOrgId(orgId);
        }
        entity.setCertWarnDays(warnDays);
        entity.setCheckCycle(cycle);
        if (entity.getSettingId() == null) {
            settingMapper.insert(entity);
        } else {
            settingMapper.updateById(entity);
        }
    }
}
