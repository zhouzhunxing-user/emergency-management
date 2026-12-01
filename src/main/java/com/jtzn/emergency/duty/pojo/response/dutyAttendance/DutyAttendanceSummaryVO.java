package com.jtzn.emergency.duty.pojo.response.dutyAttendance;

import lombok.Data;

import java.util.List;

/**
 * 考勤看板响应。
 */
@Data
public class DutyAttendanceSummaryVO {

    private boolean canGenerateDemo;
    private int total;
    private int normal;
    private int late;
    private int early;
    private int absent;
    private int leave;
    private int notSynced;
    private int pendingExceptions;
    private List<DutyAttendanceVO> records;
}
