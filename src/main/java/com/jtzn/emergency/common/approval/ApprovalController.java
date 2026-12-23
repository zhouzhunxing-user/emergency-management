package com.jtzn.emergency.common.approval;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.scope.BizScope;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 统一审批接口：包含审批历史查询、全局审批中心办理与流程定义配置。
 */
@RestController
@RequestMapping("/emgApproval")
public class ApprovalController {

    /** RESOURCE_* 前缀业务（资源台账、物资、检查、共享等）统一按资源台账查看/审核权限放行 */
    private static final String RESOURCE_BIZ_PREFIX = "RESOURCE_";

    private static final List<String> RESOURCE_PERMISSIONS = List.of(
            "resource:ledger:view",
            "resource:org:audit",
            "resource:team:audit",
            "resource:staff:audit",
            "resource:expert:audit",
            "resource:transport:audit");

    /**
     * 各业务类型的查看权限白名单：命中任一权限码即放行。
     * 与各业务 Controller 的真实权限码保持一致，避免越权窥探审批留痕或误伤普通办理人。
     */
    private static final Map<String, List<String>> BIZ_TYPE_PERMISSIONS = Map.ofEntries(
            Map.entry("ATTENDANCE_APP", List.of(
                    "emg:duty:attendance:apply",
                    "emg:duty:attendance:approve",
                    "emg:duty:attendance:list")),
            Map.entry("DUTY_DOCUMENT", List.of(
                    "emg:duty:document:list",
                    "emg:duty:document:approve",
                    "emg:duty:document:create",
                    "emg:duty:document:distribute")),
            Map.entry("DUTY_TRANSFER", List.of(
                    "emg:duty:comm:list",
                    "emg:duty:transfer:dispatch",
                    "emg:duty:transfer:approve",
                    "emg:duty:transfer:work")),
            Map.entry("ASSURANCE_TASK", List.of(
                    "emg:duty:assurance:list",
                    "emg:duty:assurance:accept",
                    "emg:duty:assurance:work")),
            Map.entry("PATROL_PLAN", List.of(
                    "emg:duty:patrol:list",
                    "emg:duty:patrol:review",
                    "emg:duty:patrol:create")),
            Map.entry("PLAN_DOC", List.of(
                    "plan:doc:list",
                    "plan:doc:edit",
                    "plan:doc:compose",
                    "plan:doc:approve",
                    "plan:trace:view",
                    "eval:task:view",
                    "emg:evaluation:plan:list")),
            Map.entry("PLAN_TEMPLATE_APPLY", List.of(
                    "plan:template:list",
                    "plan:template:apply",
                    "plan:template:approve",
                    "plan:template:publish",
                    "plan:doc:create")),
            Map.entry("KNOWLEDGE_DOC", List.of(
                    "resource:knowledge:list",
                    "resource:knowledge:review")),
            Map.entry("STOCK_MOVE", List.of(
                    "resource:material:list",
                    "resource:stock:approve",
                    "resource:check:approve",
                    "resource:transfer:approve")),
            Map.entry("STOCK_CHECK", List.of(
                    "resource:material:list",
                    "resource:stock:approve",
                    "resource:check:approve",
                    "resource:transfer:approve")),
            Map.entry("STOCK_TRANSFER", List.of(
                    "resource:material:list",
                    "resource:stock:approve",
                    "resource:check:approve",
                    "resource:transfer:approve")),
            Map.entry("EVAL_TASK", List.of(
                    "eval:task:view",
                    "eval:task:confirm",
                    "emg:evaluation:overview:list",
                    "emg:evaluation:system:list",
                    "emg:evaluation:capability:list",
                    "emg:evaluation:plan:list",
                    "emg:evaluation:effect:list",
                    "emg:evaluation:loss:list")),
            Map.entry("EVAL_REPORT", List.of(
                    "visual:report:list",
                    "emg:visual:report:list",
                    "visual:report:confirm",
                    "eval:task:view",
                    "eval:report:generate",
                    "emg:evaluation:overview:list",
                    "emg:evaluation:system:list",
                    "emg:evaluation:capability:list",
                    "emg:evaluation:plan:list",
                    "emg:evaluation:effect:list",
                    "emg:evaluation:loss:list")));

    @Resource
    private ApprovalPort approvalPort;

    @Resource
    private ApprovalEngineService engineService;

    @Resource
    private BizScope bizScope;

    @Resource
    private List<ApprovalAccessPolicy> accessPolicies;

    /**
     * 查询某业务单据的完整审批历史（按时间正序）。
     */
    @GetMapping("/history")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<List<ApprovalRecord>> history(@RequestParam String bizType,
                                                  @RequestParam Long bizId) {
        String normalizedType = bizType == null ? "" : bizType.trim().toUpperCase(Locale.ROOT);
        requireBizViewPermission(normalizedType, bizId);
        List<ApprovalRecord> records = approvalPort.history(normalizedType, bizId);
        if (records.isEmpty()) {
            return ApiResult.ok(records);
        }
        List<Long> readable = bizScope.readableOrgIds();
        boolean allowed = records.stream()
                .map(ApprovalRecord::getOrgId)
                .filter(Objects::nonNull)
                .allMatch(readable::contains)
                || canViewByPolicy(normalizedType, bizId);
        if (!allowed) {
            throw new AccessDeniedException("无权访问该审批历史");
        }
        return ApiResult.ok(records);
    }

    // ==================== 审批流程配置 ====================

    /** 查询当前机构生效的全部审批流程定义及节点列表 */
    @GetMapping("/flows")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<List<Map<String, Object>>> listFlows() {
        return ApiResult.ok(engineService.listFlows());
    }

    /** 审批节点设计器下拉候选项（角色/本机构人员/审批权限码） */
    @GetMapping("/options")
    @PreAuthorize("hasAnyAuthority('emg:config:approval:edit', 'emg:config:view')")
    public ApiResult<Map<String, Object>> approverOptions() {
        return ApiResult.ok(engineService.approverOptions());
    }

    /** 保存本机构自定义审批流程配置 */
    @PutMapping("/flows/{bizType}")
    @PreAuthorize("hasAuthority('emg:config:approval:edit')")
    public ApiResult<Map<String, Object>> saveFlow(@PathVariable String bizType,
                                                   @RequestBody ApprovalEngineService.FlowSaveRequest req) {
        return ApiResult.ok(engineService.saveOrgFlow(bizType, req));
    }

    /** 恢复指定业务类型为平台默认流程 */
    @PostMapping("/flows/{bizType}/reset")
    @PreAuthorize("hasAuthority('emg:config:approval:edit')")
    public ApiResult<Void> resetFlow(@PathVariable String bizType) {
        engineService.resetOrgFlow(bizType);
        return ApiResult.ok(null);
    }

    // ==================== 全局审批中心与实例办理 ====================

    /** 审批中心轻量待办计数（供侧边栏角标使用） */
    @GetMapping("/todo-count")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<Map<String, Object>> todoCount() {
        return ApiResult.ok(engineService.todoCount());
    }

    /** 审批中心分页查询（TODO/MINE/DONE/ALL） */
    @GetMapping("/instances")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<Map<String, Object>> pageInstances(
            @RequestParam(defaultValue = "TODO") String scope,
            @RequestParam(required = false) String bizType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResult.ok(engineService.pageInstances(scope, bizType, status, keyword, page, size));
    }

    /** 查询单个审批实例详情（含节点进度、审批记录、操作权限） */
    @GetMapping("/instances/{instanceId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<Map<String, Object>> detailInstance(@PathVariable Long instanceId) {
        return ApiResult.ok(engineService.detailInstance(instanceId));
    }

    /** 按业务类型与业务ID查询最新审批实例及节点进度（供各业务详情页内嵌） */
    @GetMapping("/instances/by-biz")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<Map<String, Object>> latestByBiz(@RequestParam String bizType,
                                                      @RequestParam Long bizId) {
        String normalizedType = bizType == null ? "" : bizType.trim().toUpperCase(Locale.ROOT);
        requireBizViewPermission(normalizedType, bizId);
        return ApiResult.ok(engineService.latestByBiz(normalizedType, bizId));
    }

    /** 审批通过 */
    @PostMapping("/instances/{instanceId}/approve")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<ApprovalInstance> approve(@PathVariable Long instanceId,
                                               @RequestBody(required = false) ActionRequest req) {
        return ApiResult.ok(engineService.approve(instanceId, req == null ? null : req.getRemark()));
    }

    /** 审批退回 */
    @PostMapping("/instances/{instanceId}/reject")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<ApprovalInstance> reject(@PathVariable Long instanceId,
                                              @RequestBody(required = false) ActionRequest req) {
        return ApiResult.ok(engineService.reject(instanceId, req == null ? null : req.getRemark()));
    }

    /** 申请人撤回 */
    @PostMapping("/instances/{instanceId}/withdraw")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<ApprovalInstance> withdraw(@PathVariable Long instanceId,
                                                @RequestBody(required = false) ActionRequest req) {
        return ApiResult.ok(engineService.withdraw(instanceId, req == null ? null : req.getRemark()));
    }

    private void requireBizViewPermission(String bizType, Long bizId) {
        if (bizType == null || bizType.isBlank()) {
            throw new AccessDeniedException("无权访问该审批历史");
        }
        List<String> required = bizType.startsWith(RESOURCE_BIZ_PREFIX)
                ? RESOURCE_PERMISSIONS
                : BIZ_TYPE_PERMISSIONS.get(bizType);
        if (required == null) {
            throw new AccessDeniedException("无权访问该审批历史");
        }
        if (required.stream().anyMatch(bizScope::hasPermission)) {
            return;
        }
        if (canViewByPolicy(bizType, bizId)) {
            return;
        }
        // 自定义流程审批人/审批中心用户允许查看已知业务类型的进度
        if (!"ATTENDANCE_APP".equals(bizType)
                && (bizScope.hasPermission("emg:approval:center:list")
                || bizScope.hasPermission("emg:approval:center:handle"))) {
            return;
        }
        throw new AccessDeniedException("无权访问该审批历史");
    }

    private boolean canViewByPolicy(String bizType, Long bizId) {
        if (accessPolicies == null || bizId == null) {
            return false;
        }
        for (ApprovalAccessPolicy policy : accessPolicies) {
            if (policy != null && policy.supports(bizType) && policy.canView(bizId, bizScope)) {
                return true;
            }
        }
        return false;
    }

    /** 审批办理意见请求体 */
    @Data
    public static class ActionRequest {
        private String remark;
    }
}
