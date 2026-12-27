package com.jtzn.emergency.plan.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.entity.PlanVersion;
import com.jtzn.emergency.plan.service.PlanDocService;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 应急预案：台账、编制、审核、发布、废止、版本与批量生成。
 */
@RestController
@RequestMapping("/emgPlanDoc")
public class PlanDocController {

    @Resource
    private PlanDocService planService;

    public record AuditRequest(boolean approved, String remark, Boolean publishNow, LocalDate effectiveDate) {
    }

    public record PublishRequest(LocalDate effectiveDate) {
    }

    public record AbolishRequest(String reason) {
    }

    public record ReviewRequest(String remark) {
    }

    /**
     * 上级指导意见请求。
     *
     * @param comment 意见正文，1~1000 字
     */
    public record GuidanceRequest(String comment) {
    }

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('plan:doc:list', 'plan:trace:view', 'plan:drill:list', 'plan:drill:edit')")
    public ApiResult<List<PlanDoc>> list(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String category,
                                         @RequestParam(required = false) String eventType,
                                         @RequestParam(required = false) String level,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) Boolean reviewDueOnly) {
        return ApiResult.ok(planService.list(keyword, category, eventType, level, status, reviewDueOnly));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('plan:doc:list', 'plan:doc:edit', 'plan:doc:compose', 'plan:trace:view', 'eval:task:view', 'emg:evaluation:plan:list', 'plan:drill:list', 'plan:drill:edit')")
    public ApiResult<PlanDoc> detail(@PathVariable Long id) {
        return ApiResult.ok(planService.detail(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('plan:doc:create')")
    public ApiResult<Long> add(@RequestBody PlanDoc request) {
        request.setPlanId(null);
        return ApiResult.ok(planService.save(request));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('plan:doc:edit')")
    public ApiResult<Long> edit(@RequestBody PlanDoc request) {
        if (request.getPlanId() == null) {
            throw new ServiceException("编辑预案必须传入预案ID");
        }
        return ApiResult.ok(planService.save(request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('plan:doc:delete')")
    public ApiResult<Void> delete(@PathVariable Long id, @RequestParam(required = false) String reason) {
        planService.delete(id, reason);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAuthority('plan:doc:submit')")
    public ApiResult<Void> submit(@PathVariable Long id) {
        planService.submit(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasAnyAuthority('plan:doc:submit', 'plan:doc:edit')")
    public ApiResult<Void> withdraw(@PathVariable Long id) {
        planService.withdraw(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('plan:doc:approve')")
    public ApiResult<Void> approve(@PathVariable Long id, @RequestBody AuditRequest request) {
        planService.approve(id, request.approved(), request.remark(),
                Boolean.TRUE.equals(request.publishNow()), request.effectiveDate());
        return ApiResult.ok();
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAuthority('plan:doc:publish')")
    public ApiResult<Void> publish(@PathVariable Long id, @RequestBody(required = false) PublishRequest request) {
        planService.publish(id, request == null ? null : request.effectiveDate());
        return ApiResult.ok();
    }

    @PostMapping("/{id}/abolish")
    @PreAuthorize("hasAuthority('plan:doc:abolish')")
    public ApiResult<Void> abolish(@PathVariable Long id, @RequestBody AbolishRequest request) {
        planService.abolish(id, request.reason());
        return ApiResult.ok();
    }

    @PostMapping("/{id}/review")
    @PreAuthorize("hasAnyAuthority('plan:doc:approve', 'plan:doc:publish')")
    public ApiResult<Void> review(@PathVariable Long id, @RequestBody(required = false) ReviewRequest request) {
        planService.review(id, request == null ? null : request.remark());
        return ApiResult.ok();
    }

    /**
     * 上级对下级预案下发指导意见（只写意见与通知，绝不修改下级预案状态）。
     *
     * @param id      预案ID
     * @param request 指导意见
     * @return 指导意见记录ID
     */
    @PostMapping("/{id}/guidance")
    @PreAuthorize("hasAuthority('plan:doc:approve')")
    public ApiResult<Long> guidance(@PathVariable Long id, @RequestBody GuidanceRequest request) {
        return ApiResult.ok(planService.guidance(id, request == null ? null : request.comment()));
    }

    /**
     * 查询预案的上级指导意见。
     *
     * @param id 预案ID
     * @return 指导意见列表
     */
    @GetMapping("/{id}/guidances")
    @PreAuthorize("hasAnyAuthority('plan:doc:list', 'plan:doc:edit', 'plan:doc:approve', 'plan:trace:view')")
    public ApiResult<List<com.jtzn.emergency.plan.entity.PlanReview>> guidances(@PathVariable Long id) {
        return ApiResult.ok(planService.guidances(id));
    }

    @GetMapping("/{id}/versions")
    @PreAuthorize("hasAnyAuthority('plan:doc:list', 'plan:trace:view')")
    public ApiResult<List<PlanVersion>> versions(@PathVariable Long id) {
        return ApiResult.ok(planService.versions(id));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('plan:doc:export')")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String category,
                                         @RequestParam(required = false) String eventType,
                                         @RequestParam(required = false) String level,
                                         @RequestParam(required = false) String status) {
        String content = planService.exportCsv(keyword, category, eventType, level, status);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"plan-docs.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/from-template")
    @PreAuthorize("hasAuthority('plan:doc:create')")
    public ApiResult<Long> fromTemplate(@RequestBody PlanDoc request) {
        return ApiResult.ok(planService.createFromTemplate(request));
    }

    @PostMapping("/batch-generate")
    @PreAuthorize("hasAuthority('plan:doc:batch')")
    public ApiResult<List<Long>> batchGenerate(@RequestBody PlanDocService.BatchRequest request) {
        return ApiResult.ok(planService.batchGenerate(request));
    }

    @GetMapping("/match")
    @PreAuthorize("hasAnyAuthority('plan:doc:list', 'plan:event:match')")
    public ApiResult<List<Map<String, Object>>> match(@RequestParam(required = false) String category,
                                                      @RequestParam(required = false) String level,
                                                      @RequestParam(required = false) String impact,
                                                      @RequestParam(required = false) String impactScope,
                                                      @RequestParam(required = false) String road,
                                                      @RequestParam(required = false) String region,
                                                      @RequestParam(required = false) String keyword) {
        return ApiResult.ok(planService.match(category, level, impact, impactScope, road, region, keyword));
    }
}
