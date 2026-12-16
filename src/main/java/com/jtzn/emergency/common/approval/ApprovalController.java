package com.jtzn.emergency.common.approval;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.scope.BizScope;
import jakarta.annotation.Resource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 统一审批历史只读查询：供前端通用审批历史组件复用。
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
    private BizScope bizScope;

    @Resource
    private List<ApprovalAccessPolicy> accessPolicies;

    /**
     * 查询某业务单据的完整审批历史（按时间正序）。
     * <p>
     * 只读接口：先校验调用方是否拥有该业务类型对应的模块查看权限，未授权或未知类型一律拒绝；
     * 通过后再按审批记录所属机构校验可读范围，任一记录不在可读范围即整体拒绝，避免跨单位窥探审批留痕。
     *
     * @param bizType 业务类型
     * @param bizId   业务对象ID
     * @return 审批历史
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
                .allMatch(readable::contains);
        if (!allowed) {
            // 混合机构：只要存在任一条不在可读范围内的记录就整体拒绝，
            // 绝不「只看第一条」放行，否则会连带泄露其它机构的审批意见与操作人。
            throw new AccessDeniedException("无权访问该审批历史");
        }
        return ApiResult.ok(records);
    }

    /**
     * 校验审批历史查看权限：优先按业务类型权限白名单放行；
     * 未命中时交由对应业务的访问策略按单据维度判断（如申请人查看本人记录）。
     *
     * @param bizType 已规范化（trim + 大写）的业务类型
     * @param bizId   业务对象ID
     */
    private void requireBizViewPermission(String bizType, Long bizId) {
        List<String> required = bizType.startsWith(RESOURCE_BIZ_PREFIX)
                ? RESOURCE_PERMISSIONS
                : BIZ_TYPE_PERMISSIONS.get(bizType);
        if (required != null && required.stream().anyMatch(bizScope::hasPermission)) {
            return;
        }
        if (accessPolicies != null) {
            for (ApprovalAccessPolicy policy : accessPolicies) {
                if (policy.supports(bizType) && policy.canView(bizId, bizScope)) {
                    return;
                }
            }
        }
        throw new AccessDeniedException("无权访问该审批历史");
    }
}
