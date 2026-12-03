package com.jtzn.emergency.visualization.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.visualization.entity.Report;
import com.jtzn.emergency.visualization.service.ReportService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 报告查询：WP-26 提供评估报告草稿的详情，编辑与归档在 WP-36 完成。
 */
@RestController
@RequestMapping("/emgReport")
public class ReportController {

    @Resource
    private ReportService reportService;

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('eval:task:view')")
    public ApiResult<Report> detail(@PathVariable Long id) {
        return ApiResult.ok(reportService.get(id));
    }
}
