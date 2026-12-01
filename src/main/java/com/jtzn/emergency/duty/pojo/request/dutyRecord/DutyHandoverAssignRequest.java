package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 接班指派参数。
 */
@Data
public class DutyHandoverAssignRequest {

    /** 指派给值班员ID */
    @NotNull(message = "请选择值班员")
    private Long assigneeId;
}
