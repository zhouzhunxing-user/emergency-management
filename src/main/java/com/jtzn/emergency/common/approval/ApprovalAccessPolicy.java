package com.jtzn.emergency.common.approval;

import com.jtzn.emergency.common.scope.BizScope;

/**
 * 审批历史访问策略：为未持有模块查看权限的普通办理人提供按业务单据维度的自助查看能力。
 * <p>
 * 具体业务模块实现本接口并注册为 Spring Bean，由 {@link ApprovalController} 统一调度，
 * 避免公共底座反向依赖业务模块。
 */
public interface ApprovalAccessPolicy {

    /**
     * 是否支持该业务类型。
     *
     * @param bizType 已规范化的业务类型
     * @return 是否支持
     */
    boolean supports(String bizType);

    /**
     * 判断当前登录用户是否可查看指定业务单据的审批历史。
     *
     * @param bizId    业务单据ID
     * @param bizScope 当前机构范围上下文
     * @return 是否允许查看
     */
    boolean canView(Long bizId, BizScope bizScope);
}
