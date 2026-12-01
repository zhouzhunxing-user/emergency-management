package com.jtzn.emergency.duty.pojo.response.dutyAttendance;

import lombok.Data;

import java.time.LocalDate;
import java.util.List;

public final class AttendanceRegistryVO {
    private AttendanceRegistryVO() {}

    @Data
    public static class Person {
        private Long personId;
        private Long orgId;
        private String orgName;
        private String personnelNo;
        private String personName;
        private String personType;
        private Long deptId;
        private String deptName;
        private String jobType;
        private Boolean enabled;
    }

    @Data
    public static class Device {
        private Long deviceId;
        private Long orgId;
        private String orgName;
        private String deviceNo;
        private String dataSource;
        private String deviceType;
        private String locationType;
        private String location;
        private Long deptId;
        private String deptName;
        private String jobType;
        private LocalDate enabledOn;
        private Long ownerId;
        private String ownerName;
        private Boolean enabled;
        // No device heartbeat integration is configured; management status is separate.
        private final String connectionStatus = "UNKNOWN";
    }

    public record Option(Long id, String label) {}
    public record Options(List<Option> departments, List<Option> owners) {}
}
