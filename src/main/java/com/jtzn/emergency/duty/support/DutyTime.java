package com.jtzn.emergency.duty.support;

import com.jtzn.emergency.duty.entity.DutyShift;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

/** 值守业务日期和墙上时间统一按北京时间计算。 */
public final class DutyTime {
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private DutyTime() { }

    /** 统一判定班次是否跨天：显式标记跨天，或结束时刻不晚于开始时刻（如 16:00-00:00、20:00-08:00）。 */
    public static boolean isCrossDay(DutyShift shift) {
        if (shift == null) {
            return false;
        }
        if (Integer.valueOf(1).equals(shift.getCrossDay())) {
            return true;
        }
        LocalTime start = shift.getStartTime();
        LocalTime end = shift.getEndTime();
        return start != null && end != null && !end.isAfter(start);
    }

    /** 统一计算班次结束时刻：跨天班次在次日结束，非跨天班次在当日结束。 */
    public static LocalDateTime shiftEndDateTime(LocalDate dutyDate, DutyShift shift) {
        if (dutyDate == null) {
            return null;
        }
        if (shift == null || shift.getStartTime() == null || shift.getEndTime() == null) {
            return dutyDate.atStartOfDay();
        }
        LocalDate endDate = isCrossDay(shift) ? dutyDate.plusDays(1) : dutyDate;
        return endDate.atTime(shift.getEndTime());
    }
}
