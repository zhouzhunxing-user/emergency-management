package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_attendance_device")
public class DutyAttendanceDevice extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long deviceId;
    private Long orgId;
    private String deviceNo;
    private String dataSource;
    private String deviceType;
    private String locationType;
    private String location;
    private Long deptId;
    private String jobType;
    private LocalDate enabledOn;
    private Long ownerId;
    private Boolean enabled;
}
