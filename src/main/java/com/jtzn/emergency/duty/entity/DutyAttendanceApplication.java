package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("emg_duty_attendance_application")
public class DutyAttendanceApplication {
    @TableId(type = IdType.AUTO)
    private Long applicationId;
    private Long orgId;
    private Long applicantId;
    private String applicationType;
    private Long attendanceId;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String reason;
    private String status;
    private Long reviewerId;
    private String reviewRemark;
    private LocalDateTime reviewedAt;
    private LocalDateTime withdrawnAt;
    private LocalDateTime createTime;
    @TableField(exist = false)
    private String applicantName;
    @TableField(exist = false)
    private String orgName;
    @TableField(exist = false)
    private String reviewerName;
}
