package com.jtzn.emergency.duty.pojo.request.dutyAttendance;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 外部考勤推送参数。
 */
@Data
public class AttendancePushRequest {

    /** 批次号 */
    @NotBlank(message = "批次号不能为空")
    private String batchNo;

    /** 考勤记录 */
    @NotEmpty(message = "考勤记录不能为空")
    private List<@Valid AttendancePushRecord> records;

    /**
     * 单条外部考勤。
     */
    @Data
    public static class AttendancePushRecord {

        /** 外部考勤记录ID，必须唯一 */
        @NotBlank(message = "外部考勤记录ID不能为空")
        private String recordId;

        /** 外部工号 */
        @NotBlank(message = "外部工号不能为空")
        private String employeeNo;

        /** 考勤日期 */
        @JsonFormat(pattern = "yyyy-MM-dd")
        private LocalDate attendanceDate;

        /** 班次名称 */
        private String shiftName;

        /** 应上班时间 */
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime scheduledStart;

        /** 应下班时间 */
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime scheduledEnd;

        /** 实际签到时间 */
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime checkInTime;

        /** 实际签退时间 */
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime checkOutTime;

        /** 考勤状态：NORMAL/LATE/EARLY/ABSENT/LEAVE */
        private String status;

        /** 迟到分钟数 */
        private Integer lateMinutes;

        /** 早退分钟数 */
        private Integer earlyMinutes;

        /** 工作分钟数 */
        private Integer workMinutes;

        /** 外部更新时间 */
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        private LocalDateTime externalUpdatedAt;

        /** 外部原始报文 */
        private String rawPayload;
    }
}
