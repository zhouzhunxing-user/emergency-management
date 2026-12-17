package com.jtzn.emergency.plan.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanTemplate;
import com.jtzn.emergency.plan.entity.PlanTemplateFeedback;
import com.jtzn.emergency.plan.entity.PlanTemplateLog;
import com.jtzn.emergency.plan.service.PlanTemplateService;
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

/**
 * 应急预案模板：维护、发布、停用、留痕与反馈。
 */
@RestController
@RequestMapping("/emgPlanTemplate")
public class PlanTemplateController {

    @Resource
    private PlanTemplateService planTemplateService;

    public record PublishRequest(LocalDate effectiveDate) {
    }

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('plan:template:list', 'plan:doc:create', 'plan:doc:edit', 'plan:doc:batch', 'plan:doc:compose', 'plan:trace:view')")
    public ApiResult<List<PlanTemplate>> list(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String eventType,
                                              @RequestParam(required = false) String status) {
        return ApiResult.ok(planTemplateService.list(keyword, eventType, status));
    }

    /**
     * 模板资源联动可选的物资、人员与队伍。
     *
     * @return 选项
     */
    @GetMapping("/link-options")
    @PreAuthorize("hasAnyAuthority('plan:template:create', 'plan:template:edit', 'plan:doc:create', 'plan:doc:edit', 'plan:doc:compose', 'plan:event:generate')")
    public ApiResult<java.util.Map<String, Object>> linkOptions() {
        return ApiResult.ok(planTemplateService.linkOptions());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('plan:template:list', 'plan:doc:create', 'plan:doc:edit', 'plan:doc:batch', 'plan:doc:compose', 'plan:trace:view')")
    public ApiResult<PlanTemplate> detail(@PathVariable Long id) {
        return ApiResult.ok(planTemplateService.detail(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('plan:template:create')")
    public ApiResult<Long> add(@RequestBody PlanTemplate request,
                               @RequestParam(defaultValue = "false") boolean publishNow) {
        request.setTemplateId(null);
        return ApiResult.ok(planTemplateService.save(request, publishNow));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('plan:template:edit')")
    public ApiResult<Long> edit(@RequestBody PlanTemplate request,
                                @RequestParam(defaultValue = "false") boolean publishNow) {
        if (request.getTemplateId() == null) {
            throw new ServiceException("编辑模板必须传入模板ID");
        }
        return ApiResult.ok(planTemplateService.save(request, publishNow));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('plan:template:delete')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        planTemplateService.delete(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAuthority('plan:template:publish')")
    public ApiResult<Void> publish(@PathVariable Long id, @RequestBody(required = false) PublishRequest request) {
        planTemplateService.publish(id, request == null ? null : request.effectiveDate());
        return ApiResult.ok();
    }

    @PostMapping("/{id}/disable")
    @PreAuthorize("hasAuthority('plan:template:publish')")
    public ApiResult<Void> disable(@PathVariable Long id) {
        planTemplateService.disable(id);
        return ApiResult.ok();
    }

    @GetMapping("/{id}/logs")
    @PreAuthorize("hasAuthority('plan:template:list')")
    public ApiResult<List<PlanTemplateLog>> logs(@PathVariable Long id) {
        return ApiResult.ok(planTemplateService.logs(id));
    }

    @GetMapping("/{id}/logs/export")
    @PreAuthorize("hasAuthority('plan:template:export')")
    public ResponseEntity<byte[]> exportLogs(@PathVariable Long id) {
        String content = planTemplateService.exportLogsCsv(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"plan-template-logs.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/{id}/feedbacks")
    @PreAuthorize("hasAuthority('plan:template:list')")
    public ApiResult<List<PlanTemplateFeedback>> feedbacks(@PathVariable Long id) {
        return ApiResult.ok(planTemplateService.feedbacks(id));
    }

    @PostMapping("/{id}/feedback")
    @PreAuthorize("hasAuthority('plan:template:feedback')")
    public ApiResult<Void> feedback(@PathVariable Long id, @RequestBody PlanTemplateFeedback request) {
        planTemplateService.addFeedback(id, request);
        return ApiResult.ok();
    }
}

