package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 信息记录转派参数
 */
@Data
public class DutyRecordAssignRequest {

    /** 记录ID */
    @NotNull(message = "记录ID不能为空")
    private Long recordId;

    /** 新责任人ID */
    @NotNull(message = "请选择责任人")
    private Long assigneeId;

    /** 转派说明 */
    private String remark;
}
