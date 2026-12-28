package com.jtzn.emergency.evaluation.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.service.EvalImprovementService;
import com.jtzn.emergency.evaluation.service.EvalTaskService;
import jakarta.annotation.Resource;
import com.jtzn.emergency.evaluation.support.EvalPermissions;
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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 应急评估任务。
 */
@RestController
@RequestMapping("/emgEvalTask")
public class EvalTaskController {

    @Resource
    private EvalTaskService taskService;

    @Resource
    private EvalImprovementService improvementService;

    public record CancelRequest(String reason) {
    }

    @PostMapping("/page")
    @PreAuthorize(EvalPermissions.READ_TASK_PAGE)
    public ApiResult<PageResult<EvalTask>> page(@RequestBody EvalTaskService.PageRequest request) {
        return ApiResult.ok(taskService.page(request));
    }

    @GetMapping("/overview")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<Map<String, Object>> overview(@RequestParam(required = false) String period) {
        return ApiResult.ok(taskService.overview(period));
    }

    @GetMapping("/objects")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<List<Map<String, Object>>> objects(@RequestParam String evalType,
                                                        @RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) Boolean excludeEvaluated) {
        return ApiResult.ok(taskService.objects(evalType, keyword, excludeEvaluated));
    }

    @PostMapping
    @PreAuthorize(EvalPermissions.WRITE_SCORE)
    public ApiResult<Long> create(@RequestBody EvalTaskService.CreateRequest request) {
        return ApiResult.ok(taskService.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<Map<String, Object>> detail(@PathVariable Long id) {
        return ApiResult.ok(taskService.detail(id));
    }

    @PostMapping("/{id}/calculate")
    @PreAuthorize("hasAuthority('eval:task:score')")
    public ApiResult<Map<String, Object>> calculate(@PathVariable Long id) {
        return ApiResult.ok(taskService.calculate(id));
    }

    @PutMapping("/{id}/scores")
    @PreAuthorize(EvalPermissions.WRITE_SCORE)
    public ApiResult<Map<String, Object>> saveScores(@PathVariable Long id,
                                                     @RequestBody EvalTaskService.ScoreRequest request) {
        return ApiResult.ok(taskService.saveScores(id, request));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('eval:task:confirm')")
    public ApiResult<Void> confirm(@PathVariable Long id) {
        taskService.confirm(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/revoke")
    @PreAuthorize("hasAuthority('eval:task:confirm')")
    public ApiResult<Void> revoke(@PathVariable Long id) {
        taskService.revoke(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('eval:task:confirm')")
    public ApiResult<Void> cancel(@PathVariable Long id, @RequestBody CancelRequest request) {
        // 空请求防御：取消原因允许为空时由业务层给出明确提示，避免 NPE
        taskService.cancel(id, request == null ? null : request.reason());
        return ApiResult.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(EvalPermissions.DELETE_TASK)
    public ApiResult<Void> delete(@PathVariable Long id) {
        taskService.delete(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/report")
    @PreAuthorize("hasAuthority('eval:report:generate')")
    public ApiResult<Long> report(@PathVariable Long id) {
        return ApiResult.ok(taskService.generateReport(id));
    }

    @GetMapping("/{id}/export")
    @PreAuthorize("hasAuthority('eval:export')")
    public ResponseEntity<byte[]> export(@PathVariable Long id) {
        String content = taskService.export(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"eval-task.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/{id}/previous")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<Map<String, Object>> previous(@PathVariable Long id) {
        return ApiResult.ok(taskService.previous(id));
    }

    @GetMapping("/plan-score")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<BigDecimal> planScore(@RequestParam Long planId) {
        return ApiResult.ok(taskService.planScore(planId));
    }

    @GetMapping("/plan-events")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<List<com.jtzn.emergency.plan.entity.PlanEvent>> planEvents(
            @RequestParam Long planId,
            @RequestParam(required = false) String period) {
        return ApiResult.ok(taskService.planEvents(planId, period));
    }

    @PostMapping("/{id}/improvements")
    @PreAuthorize("hasAuthority('eval:task:confirm')")
    public ApiResult<List<Map<String, Object>>> transferImprovements(
            @PathVariable Long id, @RequestBody EvalImprovementService.ImprovementRequest request) {
        return ApiResult.ok(improvementService.transfer(id, request));
    }

    @GetMapping("/{id}/improvements")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<List<Map<String, Object>>> improvements(@PathVariable Long id) {
        return ApiResult.ok(improvementService.list(id));
    }
}
