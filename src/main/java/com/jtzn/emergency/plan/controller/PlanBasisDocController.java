package com.jtzn.emergency.plan.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.plan.entity.PlanBasisDoc;
import com.jtzn.emergency.plan.service.PlanBasisDocService;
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
 * 应急预案参考文件。
 */
@RestController
@RequestMapping("/emgPlanRefDoc")
public class PlanBasisDocController {

    @Resource
    private PlanBasisDocService docService;

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('plan:doc:list', 'plan:doc:create', 'plan:doc:edit', 'plan:doc:compose', 'plan:ref:edit')")
    public ApiResult<List<PlanBasisDoc>> list(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String status) {
        return ApiResult.ok(docService.list(keyword, status));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('plan:doc:list', 'plan:doc:create', 'plan:doc:edit', 'plan:doc:compose', 'plan:ref:edit')")
    public ApiResult<PlanBasisDoc> detail(@PathVariable Long id) {
        return ApiResult.ok(docService.detail(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('plan:ref:edit')")
    public ApiResult<Long> add(@RequestBody PlanBasisDoc request) {
        return ApiResult.ok(docService.save(request));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('plan:ref:edit')")
    public ApiResult<Long> edit(@RequestBody PlanBasisDoc request) {
        return ApiResult.ok(docService.save(request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('plan:ref:edit')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        docService.delete(id);
        return ApiResult.ok();
    }
}
