package com.jtzn.emergency.resource.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.resource.entity.KnowledgeDoc;
import com.jtzn.emergency.resource.entity.ResourceShareRecord;
import com.jtzn.emergency.resource.entity.ResourceShareRule;
import com.jtzn.emergency.resource.entity.ResourceShareTarget;
import com.jtzn.emergency.resource.service.ResourceKnowledgeService;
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
 * 应急知识文献与资源共享。
 */
@RestController
@RequestMapping("/emgResourceKnowledge")
public class ResourceKnowledgeController {

    @Resource
    private ResourceKnowledgeService knowledgeService;

    public record AuditRequest(boolean approved, String remark, Boolean shared) {
    }

    public record ShareRequest(List<Long> materialIds, String target, String channel, String mode, String format) {
    }

    /**
     * 一键共享请求。
     *
     * @param materialIds 选中的物资
     * @param targets     目标单位（平台内机构带 targetOrgId，外部单位只带名称与类型）
     * @param channel     渠道
     * @param remark      备注
     */
    public record SharePushRequest(List<Long> materialIds,
                                   List<ResourceKnowledgeService.ShareTarget> targets,
                                   String channel, String remark) {
    }

    // ------------------------------------------------------------------ 文献

    @GetMapping("/docs")
    @PreAuthorize("hasAuthority('resource:knowledge:list')")
    public ApiResult<List<KnowledgeDoc>> docs(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String category,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) Boolean sharedOnly) {
        return ApiResult.ok(knowledgeService.listDocs(keyword, category, status, sharedOnly));
    }

    @GetMapping("/docs/{id}")
    @PreAuthorize("hasAuthority('resource:knowledge:list')")
    public ApiResult<Map<String, Object>> docDetail(@PathVariable Long id) {
        return ApiResult.ok(knowledgeService.docDetail(id));
    }

    @PostMapping("/docs")
    @PreAuthorize("hasAuthority('resource:knowledge:create')")
    public ApiResult<Long> addDoc(@RequestBody KnowledgeDoc request) {
        return ApiResult.ok(knowledgeService.saveDoc(request));
    }

    @PutMapping("/docs")
    @PreAuthorize("hasAuthority('resource:knowledge:edit')")
    public ApiResult<Long> editDoc(@RequestBody KnowledgeDoc request) {
        return ApiResult.ok(knowledgeService.saveDoc(request));
    }

    @DeleteMapping("/docs/{id}")
    @PreAuthorize("hasAuthority('resource:knowledge:delete')")
    public ApiResult<Void> deleteDoc(@PathVariable Long id) {
        knowledgeService.deleteDoc(id);
        return ApiResult.ok();
    }

    @PostMapping("/docs/{id}/submit")
    @PreAuthorize("hasAnyAuthority('resource:knowledge:create', 'resource:knowledge:edit')")
    public ApiResult<Void> submitDoc(@PathVariable Long id) {
        knowledgeService.submitDoc(id);
        return ApiResult.ok();
    }

    @PostMapping("/docs/{id}/audit")
    @PreAuthorize("hasAuthority('resource:knowledge:review')")
    public ApiResult<Void> auditDoc(@PathVariable Long id, @RequestBody AuditRequest request) {
        knowledgeService.auditDoc(id, request.approved(), request.remark(), request.shared());
        return ApiResult.ok();
    }

    @PostMapping("/docs/sync-industry")
    @PreAuthorize("hasAuthority('resource:knowledge:create')")
    public ApiResult<Map<String, Object>> syncIndustryDocs() {
        return ApiResult.ok(knowledgeService.syncIndustryDocs());
    }

    @PostMapping("/docs/{id}/download")
    @PreAuthorize("hasAuthority('resource:knowledge:list')")
    public ApiResult<Void> download(@PathVariable Long id) {
        knowledgeService.incrementDownload(id);
        return ApiResult.ok();
    }

    // ------------------------------------------------------------------ 共享

    @GetMapping("/share/rules")
    @PreAuthorize("hasAnyAuthority('resource:share:view', 'resource:share:export', 'resource:share:rule', "
            + "'resource:setting:edit', 'resource:knowledge:list')")
    public ApiResult<List<ResourceShareRule>> shareRules() {
        return ApiResult.ok(knowledgeService.listShareRules());
    }

    @PostMapping("/share/rules")
    @PreAuthorize("hasAuthority('resource:share:rule')")
    public ApiResult<Long> addShareRule(@RequestBody ResourceShareRule request) {
        return ApiResult.ok(knowledgeService.saveShareRule(request));
    }

    @PutMapping("/share/rules")
    @PreAuthorize("hasAuthority('resource:share:rule')")
    public ApiResult<Long> editShareRule(@RequestBody ResourceShareRule request) {
        return ApiResult.ok(knowledgeService.saveShareRule(request));
    }

    @DeleteMapping("/share/rules/{id}")
    @PreAuthorize("hasAuthority('resource:share:rule')")
    public ApiResult<Void> deleteShareRule(@PathVariable Long id) {
        knowledgeService.deleteShareRule(id);
        return ApiResult.ok();
    }

    /**
     * 共享目标目录：平台内机构 + 预置/自建外部协作单位，供前端分组多选下拉。
     *
     * @return 分组目标列表
     */
    @GetMapping("/share/targets")
    @PreAuthorize("hasAnyAuthority('resource:share:view', 'resource:share:export', 'resource:knowledge:list', "
            + "'resource:share:rule', 'resource:setting:edit')")
    public ApiResult<Map<String, Object>> shareTargets() {
        return ApiResult.ok(knowledgeService.shareTargets());
    }

    /**
     * 维护本机构常用外部协作单位。
     *
     * @param request 单位信息
     * @return 主键ID
     */
    @PostMapping("/share/targets")
    @PreAuthorize("hasAuthority('resource:share:rule')")
    public ApiResult<Long> addShareTarget(@RequestBody ResourceShareTarget request) {
        return ApiResult.ok(knowledgeService.saveShareTarget(request));
    }

    /**
     * 一键发起共享：逐目标推送并落共享台账。
     *
     * @param request 共享请求
     * @return 推送结果汇总
     */
    @PostMapping("/share/push")
    @PreAuthorize("hasAuthority('resource:share:export')")
    public ApiResult<Map<String, Object>> pushShare(@RequestBody SharePushRequest request) {
        return ApiResult.ok(knowledgeService.pushShare(request.materialIds(), request.targets(),
                request.channel(), request.remark()));
    }

    @GetMapping("/share/records")
    @PreAuthorize("hasAnyAuthority('resource:share:view', 'resource:share:export', 'resource:share:rule', "
            + "'resource:knowledge:list')")
    public ApiResult<List<ResourceShareRecord>> shareRecords(
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return ApiResult.ok(knowledgeService.listShareRecords(direction, keyword, status));
    }

    /**
     * 接收机构确认接收平台内共享记录。
     *
     * @param id 共享记录ID
     * @return 操作结果
     */
    @PostMapping("/share/records/{id}/ack")
    @PreAuthorize("hasAnyAuthority('resource:share:view', 'resource:share:export', 'resource:share:rule')")
    public ApiResult<Void> ackShareRecord(@PathVariable Long id) {
        knowledgeService.ackShareRecord(id);
        return ApiResult.ok();
    }

    @PostMapping("/share/export")
    @PreAuthorize("hasAuthority('resource:share:export')")
    public ResponseEntity<byte[]> exportShare(@RequestBody ShareRequest request) {
        String content = knowledgeService.exportShare(request.materialIds(), request.target(),
                request.channel(), request.mode(), request.format());
        boolean isText = "TEXT".equalsIgnoreCase(request.format());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        isText ? "attachment; filename=\"resource-share.txt\""
                                : "attachment; filename=\"resource-share.csv\"")
                .contentType(isText ? new MediaType("text", "plain", StandardCharsets.UTF_8)
                        : new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/share/text")
    @PreAuthorize("hasAuthority('resource:share:export')")
    public ApiResult<String> shareText(@RequestBody ShareRequest request) {
        return ApiResult.ok(knowledgeService.shareText(request.materialIds(), request.target(), request.channel()));
    }
}
