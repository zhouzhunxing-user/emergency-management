package com.jtzn.emergency.plan.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.plan.service.PlanDocService;
import com.jtzn.emergency.plan.service.PlanDrillService;
import com.jtzn.emergency.plan.service.PlanEventService;
import com.jtzn.emergency.plan.service.PlanTemplateService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 应急预案总览：预案、事件、模板与演练统计。
 */
@RestController
@RequestMapping("/emgPlanOverview")
public class PlanOverviewController {

    @Resource
    private PlanDocService planService;

    @Resource
    private PlanEventService eventService;

    @Resource
    private PlanTemplateService templateService;

    @Resource
    private PlanDrillService drillService;

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('plan:doc:list')")
    public ApiResult<Map<String, Object>> summary() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("plan", planService.stats());
        result.put("event", eventService.stats());
        result.put("templatePublished", templateService.publishedCount());
        result.put("drillPlanned", drillService.plannedCount());
        return ApiResult.ok(result);
    }
}
