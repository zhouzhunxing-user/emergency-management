package com.jtzn.emergency.duty.pojo.response.dutyAttendance;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 考勤数据来源状态：提供方、最近同步时间与结果。
 */
@Data
public class AttendanceSourceStatusVO {

    /** 数据提供方 */
    private String provider;

    /** 最近同步时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime lastSyncTime;

    /** 最近同步结果 SUCCESS/PARTIAL/FAILED */
    private String lastStatus;

    /** 最近同步说明 */
    private String lastMessage;

    /** 是否允许生成演示考勤 */
    private boolean demoEnabled;
}
