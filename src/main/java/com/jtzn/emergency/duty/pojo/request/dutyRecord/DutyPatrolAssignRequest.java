package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 分配巡查任务参数
 */
@Data
public class DutyPatrolAssignRequest {

    /** 新责任人ID */
    @NotNull(message = "请选择责任人")
    private Long ownerId;
}
