package com.jtzn.emergency.evaluation.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.evaluation.entity.EvalIndicatorSystem;
import com.jtzn.emergency.evaluation.service.EvalIndicatorService;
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

import java.util.List;

/**
 * 应急评估指标体系。
 */
@RestController
@RequestMapping("/emgEvalIndicator")
public class EvalIndicatorController {

    @Resource
    private EvalIndicatorService indicatorService;

    @GetMapping("/systems")
    @PreAuthorize("hasAnyAuthority('eval:indicator:view', 'eval:indicator:edit')")
    public ApiResult<List<EvalIndicatorSystem>> systems(@RequestParam(required = false) String evalType,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(required = false) String keyword) {
        return ApiResult.ok(indicatorService.list(evalType, status, keyword));
    }

    @GetMapping("/systems/{id}")
    @PreAuthorize("hasAnyAuthority('eval:indicator:view', 'eval:indicator:edit')")
    public ApiResult<EvalIndicatorSystem> detail(@PathVariable Long id) {
        return ApiResult.ok(indicatorService.detail(id));
    }

    @PostMapping("/systems")
    @PreAuthorize("hasAuthority('eval:indicator:edit')")
    public ApiResult<Long> add(@RequestBody EvalIndicatorSystem request) {
        request.setSystemId(null);
        return ApiResult.ok(indicatorService.save(request));
    }

    @PutMapping("/systems/{id}")
    @PreAuthorize("hasAuthority('eval:indicator:edit')")
    public ApiResult<Long> edit(@PathVariable Long id, @RequestBody EvalIndicatorSystem request) {
        request.setSystemId(id);
        return ApiResult.ok(indicatorService.save(request));
    }

    @PostMapping("/systems/{id}/publish")
    @PreAuthorize("hasAuthority('eval:indicator:edit')")
    public ApiResult<Void> publish(@PathVariable Long id) {
        indicatorService.publish(id);
        return ApiResult.ok();
    }

    @PostMapping("/systems/{id}/disable")
    @PreAuthorize("hasAuthority('eval:indicator:edit')")
    public ApiResult<Void> disable(@PathVariable Long id) {
        indicatorService.disable(id);
        return ApiResult.ok();
    }

    @PostMapping("/systems/{id}/copy")
    @PreAuthorize("hasAuthority('eval:indicator:edit')")
    public ApiResult<Long> copy(@PathVariable Long id) {
        return ApiResult.ok(indicatorService.copy(id));
    }

    @DeleteMapping("/systems/{id}")
    @PreAuthorize("hasAuthority('eval:indicator:edit')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        indicatorService.delete(id);
        return ApiResult.ok();
    }
}
