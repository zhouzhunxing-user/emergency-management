package com.jtzn.emergency.duty.pojo.request.dutySchedule;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

/**
 * 排班单元格调整参数。
 */
@Data
public class DutyScheduleCellRequest {

    /** 排班ID */
    @NotNull(message = "排班ID不能为空")
    private Long scheduleId;

    /** 值班日期 */
    @NotNull(message = "值班日期不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate dutyDate;

    /** 班次ID */
    @NotNull(message = "班次不能为空")
    private Long shiftId;

    /** 班组ID */
    @NotNull(message = "班组不能为空")
    private Long groupId;
}
