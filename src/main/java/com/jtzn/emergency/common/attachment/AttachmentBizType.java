package com.jtzn.emergency.common.attachment;

import com.jtzn.emergency.exception.ServiceException;

import java.util.Arrays;
import java.util.Locale;

/**
 * 统一附件允许的业务类型。新模块使用附件前先在这里登记。
 */
public enum AttachmentBizType {

    /** 评估证据材料 */
    EVAL_EVIDENCE("评估证据"),
    /** 过程再现材料 */
    EVAL_REPLAY("过程再现"),
    /** 评估与统计报告 */
    REPORT("报告"),
    /** 事件处置结果材料 */
    EVENT_OUTCOME("处置结果"),
    /** 知识文献附件 */
    KNOWLEDGE("知识文献");

    private final String label;

    AttachmentBizType(String label) {
        this.label = label;
    }

    /**
     * 业务类型中文名称。
     *
     * @return 名称
     */
    public String label() {
        return label;
    }

    /**
     * 按编码解析，未登记的类型直接拒绝。
     *
     * @param code 业务类型编码
     * @return 业务类型
     */
    public static AttachmentBizType of(String code) {
        if (code == null || code.isBlank()) {
            throw new ServiceException("附件业务类型不能为空");
        }
        return Arrays.stream(values())
                .filter(type -> type.name().equals(code.trim().toUpperCase(Locale.ROOT)))
                .findFirst()
                .orElseThrow(() -> new ServiceException("不支持的附件业务类型：" + code));
    }
}
