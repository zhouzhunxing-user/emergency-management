package com.jtzn.emergency.resource.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.resource.service.ResourceAttachmentService;
import jakarta.annotation.Resource;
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
 * 应急资源附件：物资图片、出入库审批单、盘点/调拨附件。
 */
@RestController
@RequestMapping("/emgResourceAttachment")
public class ResourceAttachmentController {

    @Resource
    private ResourceAttachmentService resourceAttachmentService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('resource:material:list', 'resource:ledger:view')")
    public ApiResult<List<Map<String, Object>>> list(@RequestParam String bizType,
                                                     @RequestParam Long bizId) {
        return ApiResult.ok(resourceAttachmentService.list(bizType, bizId));
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('resource:stock:in', 'resource:stock:out', 'resource:stock:approve', "
            + "'resource:material:create', 'resource:material:edit', 'resource:transfer:create', "
            + "'resource:transfer:approve', 'resource:transfer:sign', 'resource:check:create', "
            + "'resource:check:approve')")
    public ApiResult<Long> upload(@RequestParam String bizType, @RequestParam Long bizId,
                                  @RequestParam("file") MultipartFile file) {
        return ApiResult.ok(resourceAttachmentService.upload(bizType, bizId, file));
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("hasAnyAuthority('resource:material:list', 'resource:ledger:view')")
    public ResponseEntity<org.springframework.core.io.Resource> download(@PathVariable Long id) {
        return resourceAttachmentService.download(id);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('resource:stock:in', 'resource:stock:out', 'resource:stock:approve', "
            + "'resource:material:create', 'resource:material:edit', 'resource:transfer:create', "
            + "'resource:transfer:approve', 'resource:transfer:sign', 'resource:check:create', "
            + "'resource:check:approve')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        resourceAttachmentService.delete(id);
        return ApiResult.ok();
    }
}
