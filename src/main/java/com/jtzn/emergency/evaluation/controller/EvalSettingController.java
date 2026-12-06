package com.jtzn.emergency.evaluation.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.evaluation.entity.EvalSetting;
import com.jtzn.emergency.evaluation.service.EvalSettingService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 应急评估设置。
 */
@RestController
@RequestMapping("/emgEvalSetting")
public class EvalSettingController {

    @Resource
    private EvalSettingService settingService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('eval:setting:view', 'eval:setting:edit')")
    public ApiResult<EvalSetting> get() {
        return ApiResult.ok(settingService.get());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('eval:setting:edit')")
    public ApiResult<Long> save(@RequestBody EvalSetting request) {
        return ApiResult.ok(settingService.save(request));
    }
}
