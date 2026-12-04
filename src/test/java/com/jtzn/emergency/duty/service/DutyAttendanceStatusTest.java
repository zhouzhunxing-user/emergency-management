package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DutyAttendanceStatusTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 1);
    private static final LocalDateTime START = DATE.atTime(8, 0);
    private static final LocalDateTime END = DATE.atTime(16, 0);

    @Test
    void withinToleranceIsNormalAndRecordsZeroMinutes() {
        DutyAttendanceStatus.Judgement judgement = DutyAttendanceStatus.judge(START, END,
                START.plusMinutes(5), END.minusMinutes(8), null, null, 10, 10);
        assertThat(judgement.status()).isEqualTo("NORMAL");
        assertThat(judgement.lateMinutes()).isZero();
        assertThat(judgement.earlyMinutes()).isZero();
        assertThat(DutyAttendanceStatus.isException(judgement.status(), judgement.lateMinutes(), judgement.earlyMinutes())).isFalse();
    }

    @Test
    void beyondToleranceCountsOnlyTheExcess() {
        DutyAttendanceStatus.Judgement judgement = DutyAttendanceStatus.judge(START, END,
                START.plusMinutes(15), END.minusMinutes(30), null, null, 10, 10);
        assertThat(judgement.status()).isEqualTo("LATE");
        assertThat(judgement.lateMinutes()).isEqualTo(5);
        assertThat(judgement.earlyMinutes()).isEqualTo(20);
    }

    @Test
    void earlyLeaveWithoutBeingLate() {
        DutyAttendanceStatus.Judgement judgement = DutyAttendanceStatus.judge(START, END,
                START.minusMinutes(3), END.minusMinutes(45), null, null, 10, 10);
        assertThat(judgement.status()).isEqualTo("EARLY");
        assertThat(judgement.earlyMinutes()).isEqualTo(35);
    }

    @Test
    void noPunchAtAllIsAbsent() {
        assertThat(DutyAttendanceStatus.judge(START, END, null, null, null, null, 10, 10).status())
                .isEqualTo("ABSENT");
    }

    @Test
    void singleSideMissingPunchIsNotNormal() {
        DutyAttendanceStatus.Judgement missingOut = DutyAttendanceStatus.judge(START, END, START, null, null, null, 10, 10);
        DutyAttendanceStatus.Judgement missingIn = DutyAttendanceStatus.judge(START, END, null, END, null, null, 10, 10);
        assertThat(missingOut.status()).isEqualTo("ABSENT");
        assertThat(missingIn.status()).isEqualTo("ABSENT");
        assertThat(DutyAttendanceStatus.isException(missingOut.status(), missingOut.lateMinutes(), missingOut.earlyMinutes())).isTrue();
        assertThat(DutyAttendanceStatus.isException(missingIn.status(), missingIn.lateMinutes(), missingIn.earlyMinutes())).isTrue();
    }

    @Test
    void fallsBackToPushedMinutesWhenTimesMissing() {
        DutyAttendanceStatus.Judgement judgement = DutyAttendanceStatus.judge(null, null, START, null, 12, null, 10, 10);
        assertThat(judgement.status()).isEqualTo("LATE");
        assertThat(judgement.lateMinutes()).isEqualTo(2);
    }

    @Test
    void leaveCoversAnyShiftItTouches() {
        DutyAttendanceApplication leave = leave(DATE.atTime(12, 0), DATE.plusDays(1).atTime(12, 0));
        assertThat(DutyAttendanceStatus.onLeave(START, END, DATE, List.of(leave))).isTrue();
        assertThat(DutyAttendanceStatus.onLeave(DATE.plusDays(1).atTime(8, 0), DATE.plusDays(1).atTime(16, 0),
                DATE.plusDays(1), List.of(leave))).isTrue();
        assertThat(DutyAttendanceStatus.onLeave(DATE.plusDays(2).atTime(8, 0), DATE.plusDays(2).atTime(16, 0),
                DATE.plusDays(2), List.of(leave))).isFalse();
        assertThat(DutyAttendanceStatus.onLeave(null, null, DATE, List.of(leave))).isTrue();
        assertThat(DutyAttendanceStatus.onLeave(START, END, DATE, List.of())).isFalse();
    }

    @Test
    void adjacentShiftAndLeaveDoNotOverlap() {
        DutyAttendanceApplication leave = leave(END, DATE.atTime(20, 0));
        assertThat(DutyAttendanceStatus.onLeave(START, END, DATE, List.of(leave))).isFalse();
    }

    private static DutyAttendanceApplication leave(LocalDateTime start, LocalDateTime end) {
        DutyAttendanceApplication leave = new DutyAttendanceApplication();
        leave.setStartTime(start);
        leave.setEndTime(end);
        return leave;
    }
}
