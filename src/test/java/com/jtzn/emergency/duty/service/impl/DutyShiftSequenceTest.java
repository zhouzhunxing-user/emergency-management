package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.duty.entity.DutyShift;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class DutyShiftSequenceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 1);

    @Test
    void wrapsToFirstShiftOnNextDay() {
        LocalDate next = DutyShiftSequence.nextDutyDate(DATE, shift("08:00", "16:00", false), shift("16:00", "23:59", false));
        assertThat(next).isEqualTo(DATE);
        LocalDate wrapped = DutyShiftSequence.nextDutyDate(DATE, shift("16:00", "23:59", false), shift("08:00", "16:00", false));
        assertThat(wrapped).isEqualTo(DATE.plusDays(1));
        assertThat(DutyShiftSequence.nextIndex(2, 1)).isZero();
    }

    @Test
    void crossDayNightShiftHandsOverToMorningOnItsEndDate() {
        LocalDate next = DutyShiftSequence.nextDutyDate(DATE, shift("22:00", "06:00", true), shift("08:00", "16:00", false));
        assertThat(next).isEqualTo(DATE.plusDays(1));
        LocalDate sameDay = DutyShiftSequence.nextDutyDate(DATE, shift("16:00", "08:00", true), shift("08:00", "16:00", false));
        assertThat(sameDay).isEqualTo(DATE.plusDays(1));
    }

    @Test
    void wrapsFromEveningToNextMorning() {
        LocalDate next = DutyShiftSequence.nextDutyDate(DATE, shift("16:00", "23:59", false), shift("08:00", "16:00", false));
        LocalDate nextAgain = DutyShiftSequence.nextDutyDate(next, shift("08:00", "16:00", false), shift("16:00", "23:59", false));
        assertThat(nextAgain).isEqualTo(DATE.plusDays(1));
    }

    private static DutyShift shift(String start, String end, boolean crossDay) {
        DutyShift shift = new DutyShift();
        shift.setStartTime(LocalTime.parse(start));
        shift.setEndTime(LocalTime.parse(end));
        shift.setCrossDay(crossDay ? 1 : 0);
        return shift;
    }
}
