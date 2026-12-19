package com.jtzn.emergency.plan.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.plan.entity.PlanCase;
import com.jtzn.emergency.plan.service.PlanCaseService;
import jakarta.annotation.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 应急预案历史案例库。
 */
@RestController
@RequestMapping("/emgPlanCase")
public class PlanCaseController {

    @Resource
    private PlanCaseService caseService;

    @GetMapping("/list")
    @PreAuthorize("hasAuthority('plan:trace:view')")
    public ApiResult<List<PlanCase>> list(@RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String eventType) {
        return ApiResult.ok(caseService.list(keyword, eventType));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('plan:trace:view')")
    public ApiResult<PlanCase> detail(@PathVariable Long id) {
        return ApiResult.ok(caseService.detail(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('plan:case:edit')")
    public ApiResult<Long> add(@RequestBody PlanCase request) {
        return ApiResult.ok(caseService.save(request));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('plan:case:edit')")
    public ApiResult<Long> edit(@RequestBody PlanCase request) {
        return ApiResult.ok(caseService.save(request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('plan:case:edit')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        caseService.delete(id);
        return ApiResult.ok();
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('plan:case:export')")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String eventType) {
        String content = caseService.exportCsv(keyword, eventType);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"plan-cases.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }
}
