package com.jtzn.emergency.duty.pojo.request.dutyConfig;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

/** 新建或复制修改巡查计划。周期按北京时间计算。 */
public record DutyPatrolPlanRequest(
        @NotBlank @Size(max = 100) String planName,
        @Size(max = 200) String pointName,
        @NotNull(message = "请选择视频点位") @Positive Long cameraId,
        @NotBlank @Size(max = 2000) String checklist,
        @NotNull Long ownerId,
        @NotBlank @Pattern(regexp = "DAILY|WEEKLY") String frequency,
        @Min(1) @Max(7) Integer weekday,
        @NotNull @JsonFormat(pattern = "HH:mm") LocalTime planAt,
        @NotNull LocalDate startsOn,
        @NotNull Boolean enabled
) {
}
