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

    /** 每日工作时长（当前业务未消费，可不传；不传保持原值） */
    @DecimalMin(value = "1.0", message = "每日工作时长不能小于1小时")
    @DecimalMax(value = "24.0", message = "每日工作时长不能超过24小时")
    private BigDecimal workHoursPerDay;

    /** 月度加班上限（小时），加班申请提交时校验累计；0 表示不限制 */
    @NotNull(message = "月度加班上限不能为空")
    @Min(value = 0, message = "月度加班上限不能小于0")
    @Max(value = 300, message = "月度加班上限不能超过300小时")
    private Integer overtimeMonthlyLimit;

    /** 是否要求签到：1是，0否（当前业务未消费，可不传；不传保持原值） */
    private Integer checkinRequired;

    /** 是否启用考勤提醒：1是，0否（当前业务未消费，可不传；不传保持原值） */
    private Integer reminderEnabled;

    /** 交接是否需要主管审核：1是，0否；默认关闭 */
    private Integer handoverReviewRequired;

    /** 考勤考核达标线（百分比），默认 95 */
    @Min(value = 0, message = "达标线不能小于0")
    @Max(value = 100, message = "达标线不能超过100")
    private Integer assessmentPassRate;
}
