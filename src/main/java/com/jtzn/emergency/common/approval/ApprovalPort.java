package com.jtzn.emergency.common.approval;

import java.util.List;

/**
 * 统一审批端口：业务模块只依赖本接口。
 * <p>
 * 当前默认实现为本地库表留痕（{@link LocalApprovalPort}）；将来对接集团业务中台审批流时，
 * 只需新增一个实现类并把 {@code emergency.approval.provider} 切到对应值，
 * <b>业务代码零改动</b>。
 */
public interface ApprovalPort {

    /**
     * 提交审批。
     *
     * @param cmd 审批动作入参
     * @return 审批记录
     */
    ApprovalRecord submit(ApprovalCommand cmd);

    /**
     * 审批通过。
     *
     * @param cmd 审批动作入参
     * @return 审批记录
     */
    ApprovalRecord approve(ApprovalCommand cmd);

    /**
     * 审批退回。
     *
     * @param cmd 审批动作入参
     * @return 审批记录
     */
    ApprovalRecord reject(ApprovalCommand cmd);

    /**
     * 撤回提交。
     *
     * @param cmd 审批动作入参
     * @return 审批记录
     */
    ApprovalRecord withdraw(ApprovalCommand cmd);

    /**
     * 取消作废。
     *
     * @param cmd 审批动作入参
     * @return 审批记录
     */
    ApprovalRecord cancel(ApprovalCommand cmd);

    /**
     * 查询某业务单据的完整审批历史，按时间正序。
     *
     * @param bizType 业务类型
     * @param bizId   业务对象ID
     * @return 审批历史
     */
    List<ApprovalRecord> history(String bizType, Long bizId);
}
