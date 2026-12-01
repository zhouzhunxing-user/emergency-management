package com.jtzn.emergency.duty.pojo.response.dutyAttendance;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 月度出勤考核汇总行。
 */
@Data
public class AttendanceAssessmentVO {

    /** 人员ID */
    private Long userId;

    /** 姓名 */
    private String nickName;

    /** 机构名称 */
    private String orgName;

    /** 应出勤班次（不含请假） */
    private int expected;

    /** 正常出勤 */
    private int normal;

    /** 迟到 */
    private int late;

    /** 早退 */
    private int early;

    /** 缺勤 */
    private int absent;

    /** 请假 */
    private int leave;

    /** 异常合计 */
    private int exceptionCount;

    /** 出勤率百分比 */
    private BigDecimal attendanceRate;

    /** 是否达标（出勤率不低于 95%） */
    private boolean pass;
}
