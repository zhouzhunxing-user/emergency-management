package com.jtzn.emergency.common.approval;

import com.jtzn.emergency.exception.ServiceException;

import java.util.Arrays;
import java.util.Locale;

/**
 * 统一审批状态。新接入审批的模块禁止再发明新的状态拼写。
 */
public enum ApprovalState {

    /** 草稿 */
    DRAFT,
    /** 待审批 */
    PENDING,
    /** 已通过 */
    APPROVED,
    /** 已退回 */
    REJECTED,
    /** 已撤回 */
    WITHDRAWN,
    /** 已取消 */
    CANCELLED;

    /**
     * 按编码解析，未知编码直接拒绝。
     *
     * @param code 状态编码
     * @return 审批状态
     */
    public static ApprovalState of(String code) {
        if (code == null || code.isBlank()) {
            throw new ServiceException("审批状态不能为空");
        }
        return Arrays.stream(values())
                .filter(item -> item.name().equals(code.trim().toUpperCase(Locale.ROOT)))
                .findFirst()
                .orElseThrow(() -> new ServiceException("不支持的审批状态：" + code));
    }
}
