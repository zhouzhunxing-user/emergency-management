package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.entity.DutyShift;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** 排班轮转算法：物理时间轴轮转必须零连轴转。 */
class DutyScheduleGeneratorTest {

    private static final YearMonth MONTH = YearMonth.of(2026, 12);

    @Test
    @DisplayName("白08-16/中16-00/夜00-08 四班三倒：连值2天与1天都零连轴转、最短休整不低于16小时")
    void chronologicalRotationHasNoConsecutiveShift() {
        List<DutyShift> shifts = List.of(
                shift(1L, "夜班", "00:00", "08:00", 0, 3),
                shift(2L, "白班", "08:00", "16:00", 0, 1),
                shift(3L, "中班", "16:00", "00:00", 1, 2));
        List<DutyGroup> groups = groups(4);
        for (int daysPerTurn : new int[] {2, 1}) {
            List<DutyScheduleGenerator.GeneratedCell> cells = DutyScheduleGenerator.generateCells(
                    MONTH, shifts, groups, daysPerTurn, "FORWARD", 1L, 2L, 0, Map.of());
            DutyScheduleGenerator.RestEvaluation rest = DutyScheduleGenerator.evaluateRest(
                    cells, List.of(), shiftMap(shifts), groupMap(groups));
            assertThat(rest.zeroRestCount())
                    .as("daysPerTurn=%d 不应出现连轴转", daysPerTurn).isZero();
            assertThat(rest.minRestHours())
                    .as("daysPerTurn=%d 最短休整", daysPerTurn).isGreaterThanOrEqualTo(16d);
        }
    }

    @Test
    @DisplayName("白08-15/中15-22/夜22-08 四班三倒：零连轴转")
    void earlyShiftLayoutHasNoConsecutiveShift() {
        List<DutyShift> shifts = List.of(
                shift(1L, "白班", "08:00", "15:00", 0, 1),
                shift(2L, "中班", "15:00", "22:00", 0, 2),
                shift(3L, "夜班", "22:00", "08:00", 1, 3));
        List<DutyGroup> groups = groups(4);
        List<DutyScheduleGenerator.GeneratedCell> cells = DutyScheduleGenerator.generateCells(
                MONTH, shifts, groups, 2, "FORWARD", 1L, 1L, 0, Map.of());
        DutyScheduleGenerator.RestEvaluation rest = DutyScheduleGenerator.evaluateRest(
                cells, List.of(), shiftMap(shifts), groupMap(groups));
        assertThat(rest.zeroRestCount()).isZero();
        // 夜班 22:00-08:00 连值，次日 22:00 再接，属于 14 小时正常休整，不算短休
        assertThat(rest.shortRestCount()).isZero();
        assertThat(rest.minRestHours()).isGreaterThanOrEqualTo(14d);
    }

    @Test
    @DisplayName("白08-20/夜20-08 三班两倒：不再出现24小时连班")
    void twoShiftRotationHasNoConsecutiveShift() {
        List<DutyShift> shifts = List.of(
                shift(1L, "白班", "08:00", "20:00", 0, 1),
                shift(2L, "夜班", "20:00", "08:00", 1, 2));
        List<DutyGroup> groups = groups(3);
        List<DutyScheduleGenerator.GeneratedCell> cells = DutyScheduleGenerator.generateCells(
                MONTH, shifts, groups, 1, "FORWARD", 1L, 1L, 0, Map.of());
        DutyScheduleGenerator.RestEvaluation rest = DutyScheduleGenerator.evaluateRest(
                cells, List.of(), shiftMap(shifts), groupMap(groups));
        assertThat(rest.zeroRestCount()).isZero();
        assertThat(rest.minRestHours()).isGreaterThanOrEqualTo(24d);
    }

    @Test
    @DisplayName("跨月承接：上月末连值第1天时偏移1天，次月1日继续第2天、2日换班")
    void crossMonthContinuity() {
        List<DutyShift> shifts = List.of(
                shift(1L, "夜班", "00:00", "08:00", 0, 3),
                shift(2L, "白班", "08:00", "16:00", 0, 1),
                shift(3L, "中班", "16:00", "00:00", 1, 2));
        List<DutyGroup> groups = groups(4);
        // 上月最后一天处于「一轮连值第 1 天」：与 offset=0 时 1 号的图案一致
        List<DutyScheduleGenerator.GeneratedCell> baseline = DutyScheduleGenerator.generateCells(
                MONTH, shifts, groups, 2, "FORWARD", 1L, 2L, 0, Map.of());
        Map<Long, Long> endPattern = pattern(baseline, MONTH.atDay(1));
        List<DutyScheduleGenerator.GeneratedCell> withOffset = DutyScheduleGenerator.generateCells(
                MONTH, shifts, groups, 2, "FORWARD", 1L, 2L, 1, Map.of());
        Map<Long, Long> day1 = pattern(withOffset, MONTH.atDay(1));
        Map<Long, Long> day2 = pattern(withOffset, MONTH.atDay(2));
        assertThat(day1).as("1日继续上月第2天").isEqualTo(endPattern);
        assertThat(day2).as("2日进入下一轮").isNotEqualTo(endPattern);

        assertThat(pattern(baseline, MONTH.atDay(1))).isEqualTo(endPattern);
        assertThat(pattern(baseline, MONTH.atDay(2))).isEqualTo(endPattern);
    }

    @Test
    @DisplayName("重生成保留过去日期：锁定日期不被覆写")
    void preservedDatesAreNotOverwritten() {
        List<DutyShift> shifts = List.of(
                shift(1L, "白班", "08:00", "16:00", 0, 1),
                shift(2L, "夜班", "20:00", "08:00", 1, 2));
        List<DutyGroup> groups = groups(3);
        LocalDate locked = MONTH.atDay(1);
        Map<LocalDate, List<DutyScheduleGenerator.GeneratedCell>> preserved = Map.of(locked,
                List.of(new DutyScheduleGenerator.GeneratedCell(locked, 1L, 3L),
                        new DutyScheduleGenerator.GeneratedCell(locked, 2L, 1L)));
        List<DutyScheduleGenerator.GeneratedCell> cells = DutyScheduleGenerator.generateCells(
                MONTH, shifts, groups, 1, "FORWARD", 1L, 1L, 0, preserved);
        assertThat(pattern(cells, locked)).containsEntry(1L, 3L).containsEntry(2L, 1L);
    }

    private static Map<Long, Long> pattern(List<DutyScheduleGenerator.GeneratedCell> cells, LocalDate date) {
        return cells.stream().filter(cell -> cell.dutyDate().equals(date))
                .collect(Collectors.toMap(DutyScheduleGenerator.GeneratedCell::shiftId,
                        DutyScheduleGenerator.GeneratedCell::groupId, (a, b) -> a, LinkedHashMap::new));
    }

    private static Map<Long, DutyShift> shiftMap(List<DutyShift> shifts) {
        return shifts.stream().collect(Collectors.toMap(DutyShift::getShiftId, Function.identity()));
    }

    private static Map<Long, DutyGroup> groupMap(List<DutyGroup> groups) {
        return groups.stream().collect(Collectors.toMap(DutyGroup::getGroupId, Function.identity()));
    }

    private static List<DutyGroup> groups(int count) {
        List<DutyGroup> groups = new ArrayList<>();
        for (int index = 1; index <= count; index++) {
            DutyGroup group = new DutyGroup();
            group.setGroupId((long) index);
            group.setGroupName("监控" + index + "组");
            group.setLeaderId(1000L + index);
            group.setStatus(1);
            group.setSortOrder(index);
            group.setMemberIds(new ArrayList<>(List.of(2000L + index)));
            groups.add(group);
        }
        return groups;
    }

    private static DutyShift shift(Long id, String name, String start, String end, int crossDay, int sortOrder) {
        DutyShift shift = new DutyShift();
        shift.setShiftId(id);
        shift.setShiftName(name);
        shift.setStartTime(LocalTime.parse(start));
        shift.setEndTime(LocalTime.parse(end));
        shift.setCrossDay(crossDay);
        shift.setSortOrder(sortOrder);
        shift.setStatus(1);
        return shift;
    }
}
