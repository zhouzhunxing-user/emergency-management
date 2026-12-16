package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 员工考勤记录，原始数据来自外部考勤接口。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_attendance")
public class DutyAttendance extends BaseEntity {

    /** 考勤ID */
    @TableId(type = IdType.AUTO)
    private Long attendanceId;

    /** 所属机构ID */
    private Long orgId;

    /** 用户ID */
    private Long userId;

    /** 外部工号 */
    private String externalEmployeeNo;

    /** 外部考勤记录ID */
    private String externalRecordId;

    /** 来源：EXTERNAL 或 DEMO。 */
    private String dataSource;

    /** 考勤日期 */
    private LocalDate attendanceDate;

    /** 班次名称 */
    private String shiftName;

    /** 应上班时间 */
    private LocalDateTime scheduledStart;

    /** 应下班时间 */
    private LocalDateTime scheduledEnd;

    /** 实际签到时间 */
    private LocalDateTime checkInTime;

    /** 实际签退时间 */
    private LocalDateTime checkOutTime;

    /** 考勤状态：NORMAL/LATE/EARLY/ABSENT/LEAVE */
    private String attendanceStatus;

    /** 迟到分钟数 */
    private Integer lateMinutes;

    /** 早退分钟数 */
    private Integer earlyMinutes;

    /** 工作分钟数 */
    private Integer workMinutes;

    /** 异常是否已处理：1是，0否 */
    private Integer exceptionHandled;

    /** 异常处理说明 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String exceptionRemark;

    /** 处理人 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long handledBy;

    /** 处理时间 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime handledTime;

    /** 外部更新时间 */
    private LocalDateTime externalUpdatedAt;

    /** 接入时间 */
    private LocalDateTime syncTime;

    /** 是否补签：0否，1是 */
    private Integer makeupFlag;

    /** 补签操作人 */
    private Long makeupBy;

    /** 补签时间 */
    private LocalDateTime makeupTime;

    /** 申诉是否已通过：1是，0否 */
    private Integer appealPassed;

    /** 外部原始报文 */
    private String rawPayload;
}
