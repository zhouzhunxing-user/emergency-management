package com.jtzn.emergency.duty.pojo.request.dutyAttendance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public final class AttendanceRegistryRequest {
    private AttendanceRegistryRequest() {}

    public static final String JOB_TYPES = "OFFICE|FIELD|DUTY|PATROL";
    public static final String DEVICE_TYPES = "FACE|FINGERPRINT";
    public static final String LOCATION_TYPES = "OFFICE|DUTY_POINT|WORK_ZONE";

    public record Assignment(@NotNull @Pattern(regexp = JOB_TYPES) String jobType) {}

    public record Person(
            @NotBlank @Size(max = 100) String personnelNo,
            @NotBlank @Size(max = 64) String personName,
            @NotNull @Pattern(regexp = "TEMPORARY|CONTRACTOR") String personType,
            @NotNull @Positive Long deptId,
            @NotNull @Pattern(regexp = JOB_TYPES) String jobType,
            @NotNull Boolean enabled) {}

    public record Device(
            @NotBlank @Size(max = 64) String deviceNo,
            @NotNull @Pattern(regexp = DEVICE_TYPES) String deviceType,
            @NotNull @Pattern(regexp = LOCATION_TYPES) String locationType,
            @NotBlank @Size(max = 200) String location,
            @NotNull @Positive Long deptId,
            @NotNull @Pattern(regexp = JOB_TYPES) String jobType,
            @NotNull LocalDate enabledOn,
            @NotNull @Positive Long ownerId,
            @NotNull Boolean enabled) {}
}
