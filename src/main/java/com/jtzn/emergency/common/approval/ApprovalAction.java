package com.jtzn.emergency.common.approval;

import com.jtzn.emergency.exception.ServiceException;

import java.util.Arrays;
import java.util.Locale;

/**
 * 统一审批动作。新接入审批的模块禁止再发明新的动作拼写。
 */
public enum ApprovalAction {

    /** 提交审批 */
    SUBMIT,
    /** 审批通过 */
    APPROVE,
    /** 审批退回 / 驳回 */
    REJECT,
    /** 撤回提交 */
    WITHDRAW,
    /** 取消作废 */
    CANCEL,
    /** 归档 */
    ARCHIVE;

    /**
     * 按编码解析，未知编码直接拒绝。
     *
     * @param code 动作编码
     * @return 审批动作
     */
    public static ApprovalAction of(String code) {
        if (code == null || code.isBlank()) {
            throw new ServiceException("审批动作不能为空");
        }
        return Arrays.stream(values())
                .filter(item -> item.name().equals(code.trim().toUpperCase(Locale.ROOT)))
                .findFirst()
                .orElseThrow(() -> new ServiceException("不支持的审批动作：" + code));
    }
}
