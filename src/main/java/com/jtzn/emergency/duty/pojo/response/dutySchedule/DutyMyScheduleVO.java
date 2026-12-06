package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 我的值班。
 */
@Data
public class DutyMyScheduleVO {

    private String scheduleMonth;
    private boolean published;
    private Integer version;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime publishTime;

    private int totalShifts;
    private Map<String, Integer> shiftCounts;
    private int upcomingCount;
    private List<MyShiftItem> items;

    /** 单条值班安排。 */
    @Data
    public static class MyShiftItem {
        @JsonFormat(pattern = "yyyy-MM-dd")
        private LocalDate dutyDate;

        private String weekday;
        private Long shiftId;
        private String shiftName;
        private String shiftTime;
        private Long groupId;
        private String groupName;
        private boolean leader;
        private List<String> teammates;
        private String specialDateName;
        private boolean onLeave;
        private String leavePeriod;
    }
}
