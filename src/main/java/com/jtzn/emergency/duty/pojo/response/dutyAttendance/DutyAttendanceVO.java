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

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime scheduledStart;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime scheduledEnd;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime checkInTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime checkOutTime;

    private String attendanceStatus;
    /** 业务状态：未到班/无打卡记录/正常/迟到/早退/缺勤/请假/申诉通过/已补签 */
    private String businessStatus;
    /** 申诉是否已通过：1是，0否 */
    private Integer appealPassed;
    /** 是否补签：1是，0否 */
    private Integer makeupFlag;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime makeupTime;

    private Integer lateMinutes;
    private Integer earlyMinutes;
    private Integer workMinutes;
    private Integer exceptionHandled;
    private String exceptionRemark;
    private String handlerName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime handledTime;
}
