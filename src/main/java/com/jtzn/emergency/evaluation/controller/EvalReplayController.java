package com.jtzn.emergency.evaluation.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.evaluation.entity.EvalReplayNode;
import com.jtzn.emergency.evaluation.service.EvalReplayService;
import jakarta.annotation.Resource;
import com.jtzn.emergency.evaluation.support.EvalPermissions;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 事件过程再现。
 */
@RestController
@RequestMapping("/emgEvalReplay")
public class EvalReplayController {

    @Resource
    private EvalReplayService replayService;

    @PostMapping("/{taskId}/extract")
    @PreAuthorize("hasAuthority('eval:replay:edit')")
    public ApiResult<List<EvalReplayNode>> extract(@PathVariable Long taskId) {
        return ApiResult.ok(replayService.extract(taskId));
    }

    @PostMapping("/{taskId}/extract/confirm")
    @PreAuthorize("hasAuthority('eval:replay:edit')")
    public ApiResult<Map<String, Object>> confirmExtract(@PathVariable Long taskId) {
        return ApiResult.ok(replayService.confirmExtract(taskId));
    }

    @GetMapping("/{taskId}")
    @PreAuthorize(EvalPermissions.READ_ALL)
    public ApiResult<Map<String, Object>> detail(@PathVariable Long taskId) {
        return ApiResult.ok(replayService.detail(taskId));
    }

    @PostMapping("/nodes")
    @PreAuthorize("hasAuthority('eval:replay:edit')")
    public ApiResult<Long> createNode(@RequestBody EvalReplayService.NodeRequest request) {
        return ApiResult.ok(replayService.createNode(request));
    }

    @PutMapping("/nodes/{nodeId}")
    @PreAuthorize("hasAuthority('eval:replay:edit')")
    public ApiResult<Void> updateNode(@PathVariable Long nodeId,
                                      @RequestBody EvalReplayService.NodeRequest request) {
        replayService.updateNode(nodeId, request);
        return ApiResult.ok();
    }

    @DeleteMapping("/nodes/{nodeId}")
    @PreAuthorize("hasAuthority('eval:replay:edit')")
    public ApiResult<Void> deleteNode(@PathVariable Long nodeId) {
        replayService.deleteNode(nodeId);
        return ApiResult.ok();
    }

    @PostMapping("/{taskId}/confirm")
    @PreAuthorize("hasAuthority('eval:replay:edit')")
    public ApiResult<Map<String, Object>> confirm(@PathVariable Long taskId) {
        return ApiResult.ok(replayService.confirm(taskId));
    }

    @PostMapping("/{taskId}/reopen")
    @PreAuthorize("hasAuthority('eval:replay:edit')")
    public ApiResult<Map<String, Object>> reopen(@PathVariable Long taskId) {
        return ApiResult.ok(replayService.reopen(taskId));
    }

    @PostMapping("/{taskId}/report")
    @PreAuthorize("hasAuthority('eval:report:generate')")
    public ApiResult<Long> report(@PathVariable Long taskId) {
        return ApiResult.ok(replayService.generateReport(taskId));
    }
}
