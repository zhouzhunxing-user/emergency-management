package com.jtzn.emergency.duty.pojo.request.dutySchedule;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.List;

/**
 * 月度排班生成参数。
 */
@Data
public class DutyScheduleGenerateRequest {

    /** 排班月份 yyyy-MM */
    @NotBlank(message = "排班月份不能为空")
    @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "排班月份格式应为 yyyy-MM")
    private String scheduleMonth;

    /** 参与班组，按轮转顺序排列 */
    @NotEmpty(message = "请选择参与班组")
    private List<Long> groupIds;

    /** 本月参与班次，按页面显示顺序排列 */
    @NotEmpty(message = "请选择参与班次")
    private List<Long> shiftIds;

    /** 每个班组在同一班次连续值守的天数，0 表示整月固定不轮转 */
    @NotNull(message = "每班连续天数不能为空")
    @Min(value = 0, message = "每班连续天数不能小于 0")
    @Max(value = 31, message = "每班连续天数不能大于 31")
    private Integer daysPerTurn;

    /** 轮转方向：FORWARD 按物理时间顺轮（如夜→白→中→休，换班休整≥24h）；BACKWARD 逆轮（用于三班三倒等无轮休组场景） */
    @Pattern(regexp = "FORWARD|BACKWARD", message = "轮转方向不正确")
    private String direction;

    /** 起始班组ID */
    @NotNull(message = "起始班组不能为空")
    private Long startGroupId;

    /** 起始班次ID */
    @NotNull(message = "起始班次不能为空")
    private Long startShiftId;

    /** 跨月承接偏移量：0 表示从新一轮开始，n 表示上月底已连值 n 天 */
    @Min(value = 0, message = "承接偏移量不能小于 0")
    @Max(value = 30, message = "承接偏移量不能大于 30")
    private Integer initialTurnOffset;

    /** 模板标识，仅用于回显与快照记录 */
    private String template;
}
