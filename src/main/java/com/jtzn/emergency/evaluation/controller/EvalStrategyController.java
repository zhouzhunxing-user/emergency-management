package com.jtzn.emergency.evaluation.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.evaluation.entity.EvalStrategy;
import com.jtzn.emergency.evaluation.service.EvalStrategyService;
import jakarta.annotation.Resource;
import com.jtzn.emergency.evaluation.support.EvalPermissions;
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

import java.util.List;
import java.util.Map;

/**
 * 评估策略与效果差异分析。
 */
@RestController
@RequestMapping("/emgEvalStrategy")
public class EvalStrategyController {

    @Resource
    private EvalStrategyService strategyService;

    @GetMapping("/list")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<List<EvalStrategy>> list(@RequestParam(required = false) String status,
                                              @RequestParam(required = false) String scenarioCategory,
                                              @RequestParam(required = false) String keyword) {
        return ApiResult.ok(strategyService.list(status, scenarioCategory, keyword));
    }

    @GetMapping("/{id}/diff")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<Map<String, Object>> diff(@PathVariable Long id) {
        return ApiResult.ok(strategyService.diff(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('eval:strategy:edit')")
    public ApiResult<Long> create(@RequestBody EvalStrategyService.StrategyRequest request) {
        return ApiResult.ok(strategyService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('eval:strategy:edit')")
    public ApiResult<Void> update(@PathVariable Long id,
                                  @RequestBody EvalStrategyService.StrategyRequest request) {
        strategyService.update(id, request);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/enable")
    @PreAuthorize("hasAuthority('eval:strategy:edit')")
    public ApiResult<Void> enable(@PathVariable Long id) {
        strategyService.enable(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/disable")
    @PreAuthorize("hasAuthority('eval:strategy:edit')")
    public ApiResult<Void> disable(@PathVariable Long id) {
        strategyService.disable(id);
        return ApiResult.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('eval:strategy:edit')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        strategyService.delete(id);
        return ApiResult.ok();
    }
}
