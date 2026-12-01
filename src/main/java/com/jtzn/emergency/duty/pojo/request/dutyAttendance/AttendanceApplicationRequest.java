package com.jtzn.emergency.duty.pojo.request.dutyAttendance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record AttendanceApplicationRequest(
        @NotBlank @Pattern(regexp = "APPEAL|LEAVE|OVERTIME") String type,
        Long attendanceId, LocalDateTime startTime, LocalDateTime endTime,
        @NotBlank @Size(max = 1000) String reason) {

    public record Review(@NotBlank @Pattern(regexp = "APPROVED|REJECTED") String decision,
                         @Size(max = 1000) String remark) {
    }
}
