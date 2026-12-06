package com.jtzn.emergency.duty.pojo.request.dutySchedule;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 已发布排班临时调班请求。
 */
@Data
public class DutyScheduleAdjustRequest {

    /** 调班日期 */
    @NotNull(message = "调班日期不能为空")
    private LocalDate dutyDate;

    /** 班次ID */
    @NotNull(message = "班次不能为空")
    private Long shiftId;

    /** 调整后的班组ID */
    @NotNull(message = "班组不能为空")
    private Long groupId;

    /** 调班原因 */
    @NotBlank(message = "请填写调班原因")
    @Size(min = 2, max = 200, message = "调班原因需为 2-200 个字符")
    private String reason;
}
