package com.jtzn.emergency.plan.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.plan.entity.PlanSetting;
import com.jtzn.emergency.plan.service.PlanSettingService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 应急预案配置：复审周期与提醒天数。
 */
@RestController
@RequestMapping("/emgPlanSetting")
public class PlanSettingController {

    @Resource
    private PlanSettingService settingService;

    @GetMapping
    @PreAuthorize("hasAuthority('plan:setting:edit')")
    public ApiResult<PlanSetting> get() {
        return ApiResult.ok(settingService.get());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('plan:setting:edit')")
    public ApiResult<Void> save(@RequestBody PlanSetting request) {
        settingService.save(request);
        return ApiResult.ok();
    }
}
