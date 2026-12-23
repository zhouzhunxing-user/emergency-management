package com.jtzn.emergency.plan.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.plan.entity.PlanDrill;
import com.jtzn.emergency.plan.service.PlanDrillService;
import jakarta.annotation.Resource;
import org.springframework.format.annotation.DateTimeFormat;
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
 * 应急预案演练与培训计划。
 */
@RestController
@RequestMapping("/emgPlanDrill")
public class PlanDrillController {

    @Resource
    private PlanDrillService drillService;

    public record FinishRequest(LocalDate actualDate,
                                String result,
                                String issues,
                                List<Map<String, Object>> simSteps,
                                Boolean needRectify,
                                String rectifyOwner,
                                LocalDate rectifyDueDate) {
    }

    public record RectifyRequest(String rectifyNote) {
    }

    @GetMapping("/staff-options")
    @PreAuthorize("hasAnyAuthority('plan:drill:list', 'plan:doc:list', 'plan:drill:edit')")
    public ApiResult<List<Map<String, Object>>> staffOptions() {
        return ApiResult.ok(drillService.staffOptions());
    }

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('plan:drill:list', 'plan:doc:list', 'plan:drill:edit')")
    public ApiResult<List<PlanDrill>> list(@RequestParam(required = false) String status,
                                           @RequestParam(required = false) Long planId,
                                           @RequestParam(required = false) String drillType,
                                           @RequestParam(required = false) String rectifyStatus,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                           @RequestParam(required = false) String keyword) {
        return ApiResult.ok(drillService.list(status, planId, drillType, rectifyStatus, startDate, endDate, keyword));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAnyAuthority('plan:doc:export', 'plan:drill:edit', 'plan:drill:list')")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String status,
                                         @RequestParam(required = false) Long planId,
                                         @RequestParam(required = false) String drillType,
                                         @RequestParam(required = false) String rectifyStatus,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                         @RequestParam(required = false) String keyword) {
        String content = drillService.exportCsv(status, planId, drillType, rectifyStatus, startDate, endDate, keyword);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"plan-drills.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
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
    public ApiResult<Void> finish(@PathVariable Long id, @RequestBody(required = false) FinishRequest request) {
        if (request == null) {
            drillService.finish(id, null, null, null, null, null, null, null);
        } else {
            drillService.finish(id, request.actualDate(), request.result(), request.issues(),
                    request.simSteps(), request.needRectify(), request.rectifyOwner(), request.rectifyDueDate());
        }
        return ApiResult.ok();
    }

    @PostMapping("/{id}/rectify")
    @PreAuthorize("hasAuthority('plan:drill:edit')")
    public ApiResult<Void> rectify(@PathVariable Long id, @RequestBody RectifyRequest request) {
        drillService.rectify(id, request == null ? null : request.rectifyNote());
        return ApiResult.ok();
    }

    @PostMapping("/{id}/revise-plan")
    @PreAuthorize("hasAuthority('plan:doc:edit')")
    public ApiResult<Long> revisePlan(@PathVariable Long id) {
        return ApiResult.ok(drillService.revisePlan(id));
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
