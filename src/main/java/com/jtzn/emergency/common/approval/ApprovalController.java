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
import java.util.Objects;

/**
 * 统一审批历史只读查询：供前端通用审批历史组件复用。
 */
@RestController
@RequestMapping("/emgApproval")
public class ApprovalController {

    @Resource
    private ApprovalPort approvalPort;

    @Resource
    private BizScope bizScope;

    /**
     * 查询某业务单据的完整审批历史（按时间正序）。
     * <p>
     * 只读接口：任一审批记录所属机构不在当前可读范围即拒绝，避免跨单位窥探审批留痕。
     *
     * @param bizType 业务类型
     * @param bizId   业务对象ID
     * @return 审批历史
     */
    @GetMapping("/history")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<List<ApprovalRecord>> history(@RequestParam String bizType,
                                                  @RequestParam Long bizId) {
        List<ApprovalRecord> records = approvalPort.history(bizType, bizId);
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
}
