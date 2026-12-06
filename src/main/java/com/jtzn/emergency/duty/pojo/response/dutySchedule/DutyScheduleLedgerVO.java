package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 年度排班台账。
 */
@Data
public class DutyScheduleLedgerVO {

    private Integer year;
    private Summary summary;
    private List<MonthRow> months;
    private List<GroupStatRow> groupStats;

    /** 年度汇总。 */
    @Data
    public static class Summary {
        private int totalMonths;
        private int publishedMonths;
        private int draftMonths;
        private int totalChanges;
        private int totalDutySlots;
    }

    /** 月度行。 */
    @Data
    public static class MonthRow {
        private Long scheduleId;
        private String scheduleMonth;
        private String status;
        private Integer version;
        private String publishByName;

        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
        private LocalDateTime publishTime;

        private Integer changeCount;
        private int requiredSlots;
        private int assignedSlots;
        private int coveragePercent;
        private List<String> shiftNames;
        private int groupCount;
        private int myOrFilteredSlots;
        private long handoverConfirmedCount;
        private BigDecimal attendanceNormalRate;
    }

    /** 班组年度班次统计。 */
    @Data
    public static class GroupStatRow {
        private Long groupId;
        private String groupName;
        private String leaderName;
        private int totalDays;
        private Map<String, Integer> shiftCounts;
        private int specialDateDays;
        private int restDays;
    }
}
