package com.jtzn.emergency.visualization.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.visualization.service.VisualDashboardService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 综合态势全景指标：跨模块宏观概览只读接口。
 */
@RestController
@RequestMapping("/emgVisualDashboard")
public class VisualDashboardController {

    @Resource
    private VisualDashboardService dashboardService;

    /**
     * 应急资源与体系全景：物资预警数、已审队伍数、已发布预案数、本年评估均分。
     *
     * @return 全景指标
     */
    @GetMapping("/panorama")
    @PreAuthorize("hasAnyAuthority('emg:visual:dashboard:list', 'visual:map:view', 'emg:visual:map:list', 'emg:visual:query:list')")
    public ApiResult<Map<String, Object>> panorama() {
        return ApiResult.ok(dashboardService.panorama());
    }
}
