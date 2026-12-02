package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 应急值守考勤规则。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_attendance_rule")
public class DutyAttendanceRule extends BaseEntity {

    /** 规则ID */
    @TableId(type = IdType.AUTO)
    private Long ruleId;

    /** 所属机构ID */
    private Long orgId;

    /** 迟到容忍分钟数 */
    private Integer lateToleranceMinutes;

    /** 早退容忍分钟数 */
    private Integer earlyToleranceMinutes;

    /** 每日工作时长 */
    private BigDecimal workHoursPerDay;

    /** 月度加班上限（小时） */
    private Integer overtimeMonthlyLimit;

    /** 是否要求签到：1是，0否 */
    private Integer checkinRequired;

    /** 是否启用考勤提醒：1是，0否 */
    private Integer reminderEnabled;

    /** 交接是否需要主管审核：1是，0否 */
    private Integer handoverReviewRequired;

    /** 考勤考核达标线（百分比） */
    private Integer assessmentPassRate;
}
