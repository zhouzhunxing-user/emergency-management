package com.jtzn.emergency.plan.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.plan.entity.PlanDrill;
import com.jtzn.emergency.plan.entity.PlanTemplate;
import com.jtzn.emergency.plan.mapper.PlanDrillMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateMapper;
import com.jtzn.emergency.plan.service.PlanDocService;
import com.jtzn.emergency.plan.service.PlanEventService;
import com.jtzn.emergency.plan.service.PlanSupport;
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
    private PlanTemplateMapper templateMapper;

    @Resource
    private PlanDrillMapper drillMapper;

    @Resource
    private PlanSupport support;

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('plan:doc:list')")
    public ApiResult<Map<String, Object>> summary() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("plan", planService.stats());
        result.put("event", eventService.stats());
        result.put("templatePublished", templateMapper.selectCount(new LambdaQueryWrapper<PlanTemplate>()
                .in(PlanTemplate::getOrgId, support.readableOrgIds())
                .eq(PlanTemplate::getStatus, "PUBLISHED")));
        result.put("drillPlanned", drillMapper.selectCount(new LambdaQueryWrapper<PlanDrill>()
                .in(PlanDrill::getOrgId, support.readableOrgIds())
                .eq(PlanDrill::getStatus, "PLANNED")));
        return ApiResult.ok(result);
    }
}
