package com.jtzn.emergency.dashboard.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.dashboard.pojo.response.DashboardSummaryVO;
import com.jtzn.emergency.dashboard.pojo.response.WorkbenchVO;
import com.jtzn.emergency.dashboard.service.DashboardService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 工作台接口。
 */
@RestController
@RequestMapping("/dashboard")
public class DashboardController {

    @Resource
    private DashboardService dashboardService;

    /** 工作台汇总 */
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('emg:dashboard:view')")
    public ApiResult<DashboardSummaryVO> summary() {
        return ApiResult.ok(dashboardService.summary());
    }

    /** 值守工作台：当前班次、待办、事项与通知 */
    @GetMapping("/workbench")
    @PreAuthorize("hasAuthority('emg:dashboard:view')")
    public ApiResult<WorkbenchVO> workbench() {
        return ApiResult.ok(dashboardService.workbench());
    }
}
