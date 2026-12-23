package com.jtzn.emergency.plan.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanTemplate;
import com.jtzn.emergency.plan.entity.PlanTemplateApply;
import com.jtzn.emergency.plan.entity.PlanTemplateBackup;
import com.jtzn.emergency.plan.entity.PlanTemplateFeedback;
import com.jtzn.emergency.plan.entity.PlanTemplateLog;
import com.jtzn.emergency.plan.entity.PlanTemplateRule;
import com.jtzn.emergency.plan.service.PlanTemplateApplyService;
import com.jtzn.emergency.plan.service.PlanTemplateGovernanceService;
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
import java.util.Map;

/**
 * 应急预案模板：维护、发布、停用、留痕、反馈、使用申请审批、校验规则与备份恢复。
 */
@RestController
@RequestMapping("/emgPlanTemplate")
public class PlanTemplateController {

    @Resource
    private PlanTemplateService planTemplateService;
    @Resource
    private PlanTemplateApplyService applyService;
    @Resource
    private PlanTemplateGovernanceService governanceService;

    public record PublishRequest(LocalDate effectiveDate) {
    }

    public record ApplyCreateRequest(Long templateId, String applicantUnit, String usageScene, LocalDate validUntil) {
    }

    public record ValidityUpdateRequest(LocalDate validUntil, String remark) {
    }

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('plan:template:list', 'plan:doc:create', 'plan:doc:edit', 'plan:doc:batch', 'plan:doc:compose', 'plan:trace:view')")
    public ApiResult<List<PlanTemplate>> list(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String eventType,
                                              @RequestParam(required = false) String category,
                                              @RequestParam(required = false) String status) {
        return ApiResult.ok(planTemplateService.list(keyword, eventType, category, status));
    }

    /**
     * 模板资源联动可选的物资、人员与队伍。
     *
     * @return 选项
     */
    @GetMapping("/link-options")
    @PreAuthorize("hasAnyAuthority('plan:template:create', 'plan:template:edit', 'plan:doc:create', 'plan:doc:edit', 'plan:doc:compose', 'plan:event:generate')")
    public ApiResult<Map<String, Object>> linkOptions() {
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

    // ------------------------------------------------------------------ 模板使用申请

    @GetMapping("/apply/list")
    @PreAuthorize("hasAnyAuthority('plan:template:list', 'plan:template:apply', 'plan:template:approve')")
    public ApiResult<List<PlanTemplateApply>> listApplies(@RequestParam(required = false) String status,
                                                          @RequestParam(required = false) Long templateId,
                                                          @RequestParam(required = false) String keyword) {
        return ApiResult.ok(applyService.list(status, templateId, keyword));
    }

    @GetMapping("/apply/stats")
    @PreAuthorize("hasAnyAuthority('plan:template:list', 'plan:template:apply', 'plan:template:approve')")
    public ApiResult<Map<String, Object>> applyStats() {
        return ApiResult.ok(applyService.stats());
    }

    @GetMapping("/apply/{id}")
    @PreAuthorize("hasAnyAuthority('plan:template:list', 'plan:template:apply', 'plan:template:approve')")
    public ApiResult<PlanTemplateApply> applyDetail(@PathVariable Long id) {
        return ApiResult.ok(applyService.detail(id));
    }

    @PostMapping("/apply")
    @PreAuthorize("hasAuthority('plan:template:apply')")
    public ApiResult<Long> createApply(@RequestBody ApplyCreateRequest request) {
        if (request == null) {
            throw new ServiceException("请填写模板使用申请内容");
        }
        return ApiResult.ok(applyService.create(request.templateId(), request.applicantUnit(),
                request.usageScene(), request.validUntil()));
    }

    @PutMapping("/apply/{id}/validity")
    @PreAuthorize("hasAnyAuthority('plan:template:approve', 'plan:template:publish')")
    public ApiResult<Void> updateApplyValidity(@PathVariable Long id, @RequestBody ValidityUpdateRequest request) {
        if (request == null) {
            throw new ServiceException("请填写新的有效期");
        }
        applyService.updateValidity(id, request.validUntil(), request.remark());
        return ApiResult.ok();
    }

    @PostMapping("/apply/{id}/withdraw")
    @PreAuthorize("hasAuthority('plan:template:apply')")
    public ApiResult<Void> withdrawApply(@PathVariable Long id) {
        applyService.withdraw(id);
        return ApiResult.ok();
    }

    // ------------------------------------------------------------------ 可配置校验规则

    @GetMapping("/rules")
    @PreAuthorize("hasAnyAuthority('plan:template:list', 'plan:template:create', 'plan:template:edit', 'plan:template:govern')")
    public ApiResult<List<PlanTemplateRule>> listRules() {
        return ApiResult.ok(governanceService.listEffectiveRules());
    }

    @PostMapping("/rules")
    @PreAuthorize("hasAnyAuthority('plan:template:govern', 'plan:template:publish')")
    public ApiResult<Long> addRule(@RequestBody PlanTemplateRule request) {
        if (request != null) {
            request.setRuleId(null);
        }
        return ApiResult.ok(governanceService.saveRule(request));
    }

    @PutMapping("/rules")
    @PreAuthorize("hasAnyAuthority('plan:template:govern', 'plan:template:publish')")
    public ApiResult<Long> editRule(@RequestBody PlanTemplateRule request) {
        if (request == null || request.getRuleId() == null) {
            throw new ServiceException("编辑校验规则必须传入规则ID");
        }
        return ApiResult.ok(governanceService.saveRule(request));
    }

    @DeleteMapping("/rules/{ruleId}")
    @PreAuthorize("hasAnyAuthority('plan:template:govern', 'plan:template:publish')")
    public ApiResult<Void> deleteRule(@PathVariable Long ruleId) {
        governanceService.deleteRule(ruleId);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/validate")
    @PreAuthorize("hasAnyAuthority('plan:template:list', 'plan:template:edit', 'plan:template:publish')")
    public ApiResult<PlanTemplateGovernanceService.ValidationResult> validateTemplate(@PathVariable Long id) {
        return ApiResult.ok(governanceService.validateById(id));
    }

    // ------------------------------------------------------------------ 模板备份与恢复

    @GetMapping("/backups")
    @PreAuthorize("hasAuthority('plan:template:list')")
    public ApiResult<Map<String, Object>> listBackups(@RequestParam(required = false) Long templateId) {
        return ApiResult.ok(governanceService.listBackups(templateId));
    }

    @PostMapping("/{id}/backup")
    @PreAuthorize("hasAnyAuthority('plan:template:govern', 'plan:template:edit', 'plan:template:publish')")
    public ApiResult<Long> backupTemplate(@PathVariable Long id) {
        return ApiResult.ok(governanceService.manualBackup(id));
    }

    @PostMapping("/backups/{backupId}/restore")
    @PreAuthorize("hasAnyAuthority('plan:template:govern', 'plan:template:edit')")
    public ApiResult<Void> restoreBackup(@PathVariable Long backupId) {
        governanceService.restoreBackup(backupId);
        return ApiResult.ok();
    }

    @GetMapping("/backups/{backupId}/download")
    @PreAuthorize("hasAuthority('plan:template:list')")
    public ResponseEntity<byte[]> downloadBackup(@PathVariable Long backupId) {
        PlanTemplateBackup backup = governanceService.getDownloadableBackup(backupId);
        String filename = "plan-template-backup-" + backup.getBackupId() + ".json";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(backup.getSnapshotJson().getBytes(StandardCharsets.UTF_8));
    }
}
