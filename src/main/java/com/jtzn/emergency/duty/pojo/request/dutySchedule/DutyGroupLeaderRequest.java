package com.jtzn.emergency.duty.pojo.request.dutySchedule;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 班组组长设置参数。
 */
@Data
public class DutyGroupLeaderRequest {

    /** 组长用户ID */
    @NotNull(message = "组长不能为空")
    private Long userId;
}
