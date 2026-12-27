package com.jtzn.emergency.plan.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.plan.service.PlanAttachmentService;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * 预案附件：参考文件、事件过程视频/轨迹/指令。
 */
@RestController
@RequestMapping("/emgPlanAttachment")
public class PlanAttachmentController {

    @jakarta.annotation.Resource
    private PlanAttachmentService planAttachmentService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('plan:doc:list', 'plan:event:list', 'plan:trace:view', 'plan:drill:list')")
    public ApiResult<List<Map<String, Object>>> list(@RequestParam String bizType, @RequestParam Long bizId) {
        return ApiResult.ok(planAttachmentService.list(bizType, bizId));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('plan:ref:edit', 'plan:drill:edit', 'plan:event:generate', 'plan:event:push', 'plan:event:close')")
    public ApiResult<Long> upload(@RequestParam String bizType, @RequestParam Long bizId,
                                  @RequestParam(required = false) String category,
                                  @RequestParam("file") MultipartFile file) {
        return ApiResult.ok(planAttachmentService.upload(bizType, bizId, category, file));
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("hasAnyAuthority('plan:doc:list', 'plan:event:list', 'plan:trace:view', 'plan:drill:list')")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        return planAttachmentService.download(id);
    }

    @GetMapping("/{id}/preview")
    @PreAuthorize("hasAnyAuthority('plan:doc:list', 'plan:event:list', 'plan:trace:view', 'plan:drill:list')")
    public ResponseEntity<Resource> preview(@PathVariable Long id) {
        return planAttachmentService.preview(id);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('plan:ref:edit', 'plan:drill:edit', 'plan:event:generate', 'plan:event:push', 'plan:event:close')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        planAttachmentService.delete(id);
        return ApiResult.ok();
    }
}
