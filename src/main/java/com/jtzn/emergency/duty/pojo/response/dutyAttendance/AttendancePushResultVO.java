package com.jtzn.emergency.duty.pojo.response.dutyAttendance;

import lombok.Data;

/**
 * 考勤推送结果。
 */
@Data
public class AttendancePushResultVO {

    private String batchNo;
    private int total;
    private int success;
    private int failed;
    private String message;
}
