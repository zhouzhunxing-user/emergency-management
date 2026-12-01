package com.jtzn.emergency.duty.pojo.request.dutyConfig;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 考勤规则保存参数。
 */
@Data
public class DutyAttendanceRuleRequest {

    /** 迟到容忍分钟数 */
    @NotNull(message = "迟到容忍不能为空")
    @Min(value = 0, message = "迟到容忍不能小于0")
    @Max(value = 120, message = "迟到容忍不能超过120分钟")
    private Integer lateToleranceMinutes;

    /** 早退容忍分钟数 */
    @NotNull(message = "早退容忍不能为空")
    @Min(value = 0, message = "早退容忍不能小于0")
    @Max(value = 120, message = "早退容忍不能超过120分钟")
    private Integer earlyToleranceMinutes;

    /** 每日工作时长 */
    @NotNull(message = "每日工作时长不能为空")
    @DecimalMin(value = "1.0", message = "每日工作时长不能小于1小时")
    @DecimalMax(value = "24.0", message = "每日工作时长不能超过24小时")
    private BigDecimal workHoursPerDay;

    /** 月度加班上限（小时） */
    @NotNull(message = "月度加班上限不能为空")
    @Min(value = 0, message = "月度加班上限不能小于0")
    @Max(value = 300, message = "月度加班上限不能超过300小时")
    private Integer overtimeMonthlyLimit;

    /** 是否要求签到：1是，0否 */
    @NotNull(message = "签到要求不能为空")
    private Integer checkinRequired;

    /** 是否启用考勤提醒：1是，0否 */
    @NotNull(message = "考勤提醒不能为空")
    private Integer reminderEnabled;
}
