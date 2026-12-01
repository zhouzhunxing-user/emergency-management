package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.duty.entity.DutyShift;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 排班班次先后推算。班次日期取班次开始所在的日历日，跨天班次在次日结束。 */
final class DutyShiftSequence {

    private DutyShiftSequence() { }

    /**
     * 月度班次顺序中的下一个班次下标，末位回到首位。
     *
     * @param size     班次数量
     * @param index    当前班次下标
     * @return 下一个班次下标
     */
    static int nextIndex(int size, int index) {
        return (index + 1) % size;
    }

    /**
     * 推算下一班次的值班日期：取下一班次开始时间晚于当前班次开始时间的最近一天。
     * 当前班次末位时下一班次日复一日，跨天班次则可能落在同一日历日。
     *
     * @param dutyDate 当前班次值班日期
     * @param current  当前班次
     * @param next     下一班次
     * @return 下一班次值班日期
     */
    static LocalDate nextDutyDate(LocalDate dutyDate, DutyShift current, DutyShift next) {
        LocalDateTime currentStart = dutyDate.atTime(current.getStartTime());
        for (int offset = -1; offset <= 2; offset++) {
            LocalDate candidate = dutyDate.plusDays(offset);
            if (candidate.atTime(next.getStartTime()).isAfter(currentStart)) {
                return candidate;
            }
        }
        throw new IllegalStateException("无法推算下一班次日期");
    }
}
