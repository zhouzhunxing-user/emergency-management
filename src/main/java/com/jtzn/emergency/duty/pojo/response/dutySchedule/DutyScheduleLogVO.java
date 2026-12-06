package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 排班变更流水。
 */
@Data
public class DutyScheduleLogVO {

    private Long logId;
    private Long scheduleId;
    private String scheduleMonth;
    private String action;
    private Integer version;

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate dutyDate;

    private Long shiftId;
    private String shiftName;
    private Long beforeGroupId;
    private String beforeGroupName;
    private Long afterGroupId;
    private String afterGroupName;
    private Long swappedShiftId;
    private String swappedShiftName;
    private String reason;
    private Long operatorId;
    private String operatorName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime occurredAt;
}
