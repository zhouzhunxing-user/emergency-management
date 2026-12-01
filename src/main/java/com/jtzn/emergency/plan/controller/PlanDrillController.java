package com.jtzn.emergency.plan.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.plan.entity.PlanDrill;
import com.jtzn.emergency.plan.service.PlanDrillService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 应急预案演练与培训计划。
 */
@RestController
@RequestMapping("/emgPlanDrill")
public class PlanDrillController {

    @Resource
    private PlanDrillService drillService;

    public record FinishRequest(LocalDate actualDate, String result, String issues) {
    }

    @GetMapping("/list")
    @PreAuthorize("hasAuthority('plan:doc:list')")
    public ApiResult<List<PlanDrill>> list(@RequestParam(required = false) String status,
                                           @RequestParam(required = false) Long planId) {
        return ApiResult.ok(drillService.list(status, planId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('plan:drill:edit')")
    public ApiResult<Long> add(@RequestBody PlanDrill request) {
        return ApiResult.ok(drillService.save(request));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('plan:drill:edit')")
    public ApiResult<Long> edit(@RequestBody PlanDrill request) {
        return ApiResult.ok(drillService.save(request));
    }

    @PostMapping("/{id}/finish")
    @PreAuthorize("hasAuthority('plan:drill:edit')")
    public ApiResult<Void> finish(@PathVariable Long id, @RequestBody FinishRequest request) {
        drillService.finish(id, request.actualDate(), request.result(), request.issues());
        return ApiResult.ok();
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('plan:drill:edit')")
    public ApiResult<Void> cancel(@PathVariable Long id) {
        drillService.cancel(id);
        return ApiResult.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('plan:drill:edit')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        drillService.delete(id);
        return ApiResult.ok();
    }
}
