package com.jtzn.emergency.duty.pojo.response.dutyAttendance;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 员工考勤响应。
 */
@Data
public class DutyAttendanceVO {

    private Long attendanceId;
    private String plannedKey;
    private String dataSource;
    private Long orgId;
    private Long userId;
    private String externalEmployeeNo;
    private String nickName;
    private String username;
    private String orgName;

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate attendanceDate;

    private String shiftName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime scheduledStart;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime scheduledEnd;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime checkInTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime checkOutTime;

    private String attendanceStatus;
    private Integer lateMinutes;
    private Integer earlyMinutes;
    private Integer workMinutes;
    private Integer exceptionHandled;
    private String exceptionRemark;
    private String handlerName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime handledTime;
}
