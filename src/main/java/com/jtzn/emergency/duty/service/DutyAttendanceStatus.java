package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 考勤状态判定，纯计算无依赖。
 */
public final class DutyAttendanceStatus {
    private static final Set<String> EXCEPTION_STATUS = Set.of("LATE", "EARLY", "ABSENT");
    public static final String LEAVE = "LEAVE";

    private DutyAttendanceStatus() {
    }

    public static boolean isException(String status, Integer late, Integer early) {
        return status != null && (EXCEPTION_STATUS.contains(status) || ("NORMAL".equals(status)
                && ((late != null && late > 0) || (early != null && early > 0))));
    }

    /**
     * 系统按规则判定的考勤结论；分钟数记超出容忍值的部分，容忍范围内记 0 以免被当作异常。
     */
    public record Judgement(String status, int lateMinutes, int earlyMinutes) {
    }

    /**
     * 外部推送未给状态时，按应上下班时间与容忍规则判定。
     * 既无签到也无签退视为缺勤；存在排班应上下班时间但单边漏打卡按异常（缺勤）处理，不再误判正常。
     */
    public static Judgement judge(LocalDateTime scheduledStart, LocalDateTime scheduledEnd,
                                  LocalDateTime checkIn, LocalDateTime checkOut,
                                  Integer pushedLate, Integer pushedEarly,
                                  int lateTolerance, int earlyTolerance) {
        if (checkIn == null && checkOut == null) {
            return new Judgement("ABSENT", 0, 0);
        }
        int late = checkIn != null && scheduledStart != null
                ? (int) Duration.between(scheduledStart, checkIn).toMinutes() : orZero(pushedLate);
        int early = checkOut != null && scheduledEnd != null
                ? (int) Duration.between(checkOut, scheduledEnd).toMinutes() : orZero(pushedEarly);
        int lateOver = Math.max(0, late - Math.max(0, lateTolerance));
        int earlyOver = Math.max(0, early - Math.max(0, earlyTolerance));
        boolean singleSideMissing = (checkIn == null && scheduledStart != null)
                || (checkOut == null && scheduledEnd != null);
        String status = lateOver > 0 ? "LATE"
                : earlyOver > 0 ? "EARLY"
                : singleSideMissing ? "ABSENT" : "NORMAL";
        return new Judgement(status, lateOver, earlyOver);
    }

    /**
     * 班次时段与任一已批准请假有交集即视为请假；没有应上下班时间的行按整天算。
     */
    public static boolean onLeave(LocalDateTime scheduledStart, LocalDateTime scheduledEnd,
                                  LocalDate attendanceDate, List<DutyAttendanceApplication> leaves) {
        if (leaves == null || leaves.isEmpty()) {
            return false;
        }
        LocalDateTime start = scheduledStart != null ? scheduledStart : attendanceDate.atStartOfDay();
        LocalDateTime end = scheduledEnd != null ? scheduledEnd : attendanceDate.plusDays(1).atStartOfDay();
        for (DutyAttendanceApplication leave : leaves) {
            if (leave.getStartTime() != null && leave.getEndTime() != null
                    && start.isBefore(leave.getEndTime()) && leave.getStartTime().isBefore(end)) {
                return true;
            }
        }
        return false;
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : Math.max(0, value);
    }
}
