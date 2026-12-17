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

    /** 当月已结束应出勤班次（含无打卡记录、不含请假与未到班） */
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

    /** 当月已结束无打卡记录班次（计入应出勤分母） */
    private int unrecorded;

    /** 异常合计 */
    private int exceptionCount;

    /** 出勤率百分比（正常出勤 / 当月已结束应出勤班次，无应出勤班次时为空） */
    private BigDecimal attendanceRate;

    /** 考核状态：PASS 达标、FAIL 未达标、PENDING 待统计 */
    private String assessmentStatus;

    /** 是否达标（出勤率不低于机构配置的达标线；待统计时为 false） */
    private boolean pass;

    /** 机构配置的出勤率达标线（百分比），前端据此展示达标线文案 */
    private BigDecimal passRate;
}
