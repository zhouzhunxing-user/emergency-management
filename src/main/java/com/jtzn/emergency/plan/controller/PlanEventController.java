package com.jtzn.emergency.plan.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.entity.PlanEventLog;
import com.jtzn.emergency.plan.entity.PlanReview;
import com.jtzn.emergency.plan.pojo.PlanReviewRequest;
import com.jtzn.emergency.plan.service.PlanEventService;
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
import java.util.Map;

/**
 * 突发事件：匹配预案、生成处置方案、推送协同调度、回溯与评价。
 */
@RestController
@RequestMapping("/emgPlanEvent")
public class PlanEventController {

    @Resource
    private PlanEventService eventService;

    public record ConfirmRequest(String level, String impactDegree) {
    }

    public record GenerateRequest(Long planId, Long templateId) {
    }

    public record AdjustRequest(String note,
                                List<Map<String, Object>> nodes,
                                List<Map<String, Object>> tasks,
                                List<Map<String, Object>> resources,
                                List<Map<String, Object>> staff) {
    }

    public record PushRequest(String note) {
    }

    public record CancelRequest(String reason) {
    }

    public record CloseRequest(Boolean confirmOutcome) {
    }

    public record ExecutionFeedbackRequest(String targetType, Integer no, String execStatus, String feedback) {
    }

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('plan:event:list', 'plan:trace:view')")
    public ApiResult<List<PlanEvent>> list(@RequestParam(required = false) String status,
                                           @RequestParam(required = false) String category,
                                           @RequestParam(required = false) String keyword) {
        return ApiResult.ok(eventService.list(status, category, keyword));
    }

    /**
     * 事件数量轻量统计，供页面 KPI 直接取数，避免前端拉全量事件。
     *
     * @return 事件统计
     */
    @GetMapping("/stats")
    @PreAuthorize("hasAnyAuthority('plan:event:list', 'plan:trace:view')")
    public ApiResult<Map<String, Object>> stats() {
        return ApiResult.ok(eventService.stats());
    }

    /**
     * 事件数量范围摘要，用于空状态区分本级与下级。
     *
     * @return 本级与下级事件数量
     */
    @GetMapping("/scope-summary")
    @PreAuthorize("hasAnyAuthority('plan:event:list', 'plan:trace:view')")
    public ApiResult<Map<String, Object>> scopeSummary() {
        return ApiResult.ok(eventService.scopeSummary());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('plan:event:list', 'plan:trace:view')")
    public ApiResult<Map<String, Object>> detail(@PathVariable Long id) {
        return ApiResult.ok(eventService.detail(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('plan:event:create')")
    public ApiResult<Long> add(@RequestBody PlanEvent request) {
        return ApiResult.ok(eventService.create(request));
    }

    /**
     * 开发/演示环境模拟外部推送：复用外部事件入站与自动生成初稿逻辑。
     *
     * @param request 可选的事件信息，为空时使用演示默认值
     * @return 模拟推送结果摘要
     */
    @PostMapping("/simulate-external-push")
    @PreAuthorize("hasAuthority('plan:event:create')")
    public ApiResult<Map<String, Object>> simulateExternalPush(@RequestBody(required = false) PlanEvent request) {
        return ApiResult.ok(eventService.simulateExternalPush(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('plan:event:create', 'plan:event:confirm', 'plan:event:generate')")
    public ApiResult<Void> edit(@PathVariable Long id, @RequestBody PlanEvent request) {
        eventService.update(id, request);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('plan:event:confirm')")
    public ApiResult<Void> confirm(@PathVariable Long id, @RequestBody ConfirmRequest request) {
        eventService.confirm(id, request.level(), request.impactDegree());
        return ApiResult.ok();
    }

    @GetMapping("/{id}/matches")
    @PreAuthorize("hasAnyAuthority('plan:event:list', 'plan:event:match', 'plan:event:generate')")
    public ApiResult<Map<String, Object>> matches(@PathVariable Long id) {
        return ApiResult.ok(eventService.matches(id));
    }

    @PostMapping("/{id}/generate")
    @PreAuthorize("hasAuthority('plan:event:generate')")
    public ApiResult<Long> generate(@PathVariable Long id, @RequestBody GenerateRequest request) {
        return ApiResult.ok(eventService.generate(id, request.planId(), request.templateId()));
    }

    @PostMapping("/{id}/adjust")
    @PreAuthorize("hasAuthority('plan:event:generate')")
    public ApiResult<Void> adjust(@PathVariable Long id, @RequestBody AdjustRequest request) {
        eventService.adjustContent(id, request.note(), request.nodes(), request.tasks(),
                request.resources(), request.staff());
        return ApiResult.ok();
    }

    @PostMapping("/{id}/push")
    @PreAuthorize("hasAuthority('plan:event:push')")
    public ApiResult<String> push(@PathVariable Long id, @RequestBody(required = false) PushRequest request) {
        return ApiResult.ok(eventService.push(id, request == null ? null : request.note()));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAnyAuthority('plan:event:close', 'plan:event:push', 'plan:event:generate')")
    public ApiResult<Void> start(@PathVariable Long id, @RequestBody(required = false) PushRequest request) {
        eventService.startHandling(id, request == null ? null : request.note());
        return ApiResult.ok();
    }

    @PostMapping("/{id}/execution-feedback")
    @PreAuthorize("hasAnyAuthority('plan:event:push', 'plan:event:close', 'plan:event:generate')")
    public ApiResult<Void> executionFeedback(@PathVariable Long id,
                                             @RequestBody ExecutionFeedbackRequest request) {
        eventService.recordExecutionFeedback(id,
                request == null ? null : request.targetType(),
                request == null ? null : request.no(),
                request == null ? null : request.execStatus(),
                request == null ? null : request.feedback());
        return ApiResult.ok();
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyAuthority('plan:event:close', 'plan:event:confirm', 'plan:event:create')")
    public ApiResult<Void> cancel(@PathVariable Long id, @RequestBody CancelRequest request) {
        eventService.cancel(id, request == null ? null : request.reason());
        return ApiResult.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('plan:event:close', 'plan:event:confirm', 'plan:event:create')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        eventService.delete(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAuthority('plan:event:close')")
    public ApiResult<Void> close(@PathVariable Long id, @RequestBody(required = false) CloseRequest request) {
        eventService.close(id, request != null && Boolean.TRUE.equals(request.confirmOutcome()));
        return ApiResult.ok();
    }

    /**
     * 机构协同联动参考：按事件类别匹配应急机构协同台账，供处置方案展示。
     *
     * @param id 事件ID
     * @return 协同关系列表
     */
    @GetMapping("/{id}/synergy-links")
    @PreAuthorize("hasAnyAuthority('plan:event:list', 'plan:trace:view', 'plan:doc:list')")
    public ApiResult<List<Map<String, Object>>> synergyLinks(@PathVariable Long id) {
        return ApiResult.ok(eventService.synergyLinks(id));
    }

    @GetMapping("/{id}/timeline")
    @PreAuthorize("hasAnyAuthority('plan:event:list', 'plan:trace:view')")
    public ApiResult<List<PlanEventLog>> timeline(@PathVariable Long id) {
        return ApiResult.ok(eventService.timeline(id));
    }

    @GetMapping("/{id}/reviews")
    @PreAuthorize("hasAnyAuthority('plan:event:list', 'plan:trace:view')")
    public ApiResult<List<PlanReview>> reviews(@PathVariable Long id) {
        return ApiResult.ok(eventService.reviews(id));
    }

    @PostMapping("/review")
    @PreAuthorize("hasAuthority('plan:event:review')")
    public ApiResult<Long> review(@RequestBody PlanReviewRequest request) {
        return ApiResult.ok(eventService.addReview(request));
    }

    @PostMapping("/{id}/to-case")
    @PreAuthorize("hasAuthority('plan:case:edit')")
    public ApiResult<Long> toCase(@PathVariable Long id) {
        return ApiResult.ok(eventService.toCase(id));
    }

    @PostMapping("/{id}/to-template")
    @PreAuthorize("hasAuthority('plan:template:create')")
    public ApiResult<Long> toTemplate(@PathVariable Long id) {
        return ApiResult.ok(eventService.toTemplate(id));
    }

    @GetMapping("/{id}/compare")
    @PreAuthorize("hasAuthority('plan:trace:view')")
    public ApiResult<Map<String, Object>> compare(@PathVariable Long id,
                                                  @RequestParam(required = false) Long caseId) {
        return ApiResult.ok(eventService.compare(id, caseId));
    }

    @GetMapping("/compare-direct")
    @PreAuthorize("hasAuthority('plan:trace:view')")
    public ApiResult<Map<String, Object>> compareDirect(@RequestParam Long planId,
                                                        @RequestParam Long caseId) {
        return ApiResult.ok(eventService.compareDirect(planId, caseId));
    }

    @GetMapping("/compare-direct/export")
    @PreAuthorize("hasAuthority('plan:trace:export')")
    public ResponseEntity<byte[]> exportCompareDirect(@RequestParam Long planId,
                                                      @RequestParam Long caseId) {
        String content = eventService.exportCompareDirect(planId, caseId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"plan-case-compare.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/{id}/trace/export")
    @PreAuthorize("hasAuthority('plan:trace:export')")
    public ResponseEntity<byte[]> exportTrace(@PathVariable Long id) {
        String content = eventService.exportTrace(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"plan-event-trace.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }
}
