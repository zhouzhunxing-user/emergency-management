package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.support.DutyTime;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 排班轮转纯算法。
 *
 * <p>核心原则：轮转相位按班次<b>真实物理起止时间</b>（{@code startTime} 升序）计算，与页面展示顺序解耦。
 * 这样「夜班 00:00-08:00 → 白班 08:00-16:00 → 中班 16:00-00:00」的物理顺序自然成立，
 * 换班时中间必然留出完整休整窗口，不会再出现「今日中班接次日夜班」的 0 小时连轴转。</p>
 */
final class DutyScheduleGenerator {

    private static final double SHORT_REST_HOURS = 12d;

    private DutyScheduleGenerator() { }

    /** 生成结果中的一个单元格。 */
    record GeneratedCell(LocalDate dutyDate, Long shiftId, Long groupId) { }

    /** 休整评估：最短休整小时数、连轴转次数、短休次数。 */
    record RestEvaluation(double minRestHours, int zeroRestCount, int shortRestCount) { }

    /** 一个已落定的值守时段，用于休整评估。 */
    private record Interval(Long groupId, LocalDateTime start, LocalDateTime end) { }

    /**
     * 按物理时间轴排序班次。展示顺序（{@code sortOrder}）不参与轮转计算。
     */
    static List<DutyShift> chronologicalShifts(List<DutyShift> displayShifts) {
        List<DutyShift> result = new ArrayList<>(displayShifts);
        result.sort(Comparator.comparing(DutyShift::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(DutyShift::getShiftId));
        return result;
    }

    /**
     * 计算当月重生成时的轮转起始日号：无保留日期时为 1，存在保留日期时取最大保留日期的次日（上限月末）。
     */
    static int resolveBaseDay(YearMonth month, Map<LocalDate, ?> preserved) {
        if (preserved == null || preserved.isEmpty()) {
            return 1;
        }
        LocalDate maxPreserved = preserved.keySet().stream()
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);
        if (maxPreserved == null) {
            return 1;
        }
        return Math.min(month.lengthOfMonth(), maxPreserved.getDayOfMonth() + 1);
    }

    /**
     * 生成整月单元格。
     *
     * @param preserved 需要原样保留的日期（当月重生成时 {@code < today} 的历史单元格），键为日期
     */
    static List<GeneratedCell> generateCells(YearMonth month, List<DutyShift> displayShifts,
            List<DutyGroup> orderedGroups, int daysPerTurn, String direction,
            Long startGroupId, Long startShiftId, int initialTurnOffset,
            Map<LocalDate, List<GeneratedCell>> preserved) {
        if (displayShifts.isEmpty() || orderedGroups.isEmpty()) {
            return List.of();
        }
        List<DutyShift> chronoShifts = chronologicalShifts(displayShifts);
        int startChronoIndex = indexOfShift(chronoShifts, startShiftId);
        int startGroupIndex = indexOfGroup(orderedGroups, startGroupId);
        int groupCount = orderedGroups.size();
        int step = "BACKWARD".equals(direction) ? 1 : -1;
        int offset = Math.max(0, initialTurnOffset);
        if (daysPerTurn > 0) {
            offset = offset % daysPerTurn;
        }
        int baseDay = resolveBaseDay(month, preserved);
        List<GeneratedCell> cells = new ArrayList<>();
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            LocalDate dutyDate = month.atDay(day);
            List<GeneratedCell> kept = preserved == null ? null : preserved.get(dutyDate);
            if (kept != null) {
                cells.addAll(kept);
                continue;
            }
            int turn = daysPerTurn == 0 ? 0 : (day - baseDay + offset) / daysPerTurn;
            for (int chronoIndex = 0; chronoIndex < chronoShifts.size(); chronoIndex++) {
                int groupIndex = Math.floorMod(
                        startGroupIndex + chronoIndex - startChronoIndex + step * turn, groupCount);
                cells.add(new GeneratedCell(dutyDate, chronoShifts.get(chronoIndex).getShiftId(),
                        orderedGroups.get(groupIndex).getGroupId()));
            }
        }
        return cells;
    }

    /**
     * 计算最短休整间隔。
     *
     * <p>按班组统计相邻两班的间隔；同一人跨多个班组兼职时，额外统计跨班组之间的间隔，
     * 避免与班组内间隔重复计数。</p>
     */
    static RestEvaluation evaluateRest(List<GeneratedCell> current, List<GeneratedCell> adjacent,
            Map<Long, DutyShift> shifts, Map<Long, DutyGroup> groups) {
        List<GeneratedCell> all = new ArrayList<>();
        if (adjacent != null) {
            all.addAll(adjacent);
        }
        if (current != null) {
            all.addAll(current);
        }
        if (all.isEmpty()) {
            return new RestEvaluation(0d, 0, 0);
        }
        Map<Long, List<Interval>> byGroup = new java.util.HashMap<>();
        Map<Long, List<Interval>> byUser = new java.util.HashMap<>();
        Map<Long, Set<Long>> userGroups = new java.util.HashMap<>();
        for (GeneratedCell cell : all) {
            DutyShift shift = shifts.get(cell.shiftId());
            DutyGroup group = groups.get(cell.groupId());
            if (shift == null || group == null) continue;
            LocalDateTime start = cell.dutyDate().atTime(shift.getStartTime() == null
                    ? LocalTime.MIN : shift.getStartTime());
            LocalDateTime end = endOf(cell.dutyDate(), shift);
            Interval interval = new Interval(cell.groupId(), start, end);
            byGroup.computeIfAbsent(cell.groupId(), key -> new ArrayList<>()).add(interval);
            for (Long userId : people(group)) {
                byUser.computeIfAbsent(userId, key -> new ArrayList<>()).add(interval);
                userGroups.computeIfAbsent(userId, key -> new LinkedHashSet<>()).add(cell.groupId());
            }
        }
        Tally tally = new Tally();
        byGroup.values().forEach(rows -> tally.accept(rows, false));
        userGroups.forEach((userId, groupIds) -> {
            if (groupIds.size() > 1) {
                tally.accept(byUser.getOrDefault(userId, List.of()), true);
            }
        });
        return new RestEvaluation(tally.minHours(), tally.zeroRest, tally.shortRest);
    }

    private static LocalDateTime endOf(LocalDate date, DutyShift shift) {
        return DutyTime.shiftEndDateTime(date, shift);
    }

    private static Set<Long> people(DutyGroup group) {
        Set<Long> ids = new LinkedHashSet<>();
        if (group.getLeaderId() != null) {
            ids.add(group.getLeaderId());
        }
        if (group.getMemberIds() != null) {
            group.getMemberIds().stream().filter(Objects::nonNull).forEach(ids::add);
        }
        return ids;
    }

    private static int indexOfShift(List<DutyShift> shifts, Long shiftId) {
        for (int index = 0; index < shifts.size(); index++) {
            if (Objects.equals(shifts.get(index).getShiftId(), shiftId)) {
                return index;
            }
        }
        return 0;
    }

    private static int indexOfGroup(List<DutyGroup> groups, Long groupId) {
        for (int index = 0; index < groups.size(); index++) {
            if (Objects.equals(groups.get(index).getGroupId(), groupId)) {
                return index;
            }
        }
        return 0;
    }

    /** 休整间隔累计器。 */
    private static final class Tally {

        private double min = Double.MAX_VALUE;
        private int zeroRest;
        private int shortRest;

        void accept(List<Interval> rows, boolean crossGroupOnly) {
            if (rows == null || rows.size() < 2) {
                return;
            }
            List<Interval> sorted = new ArrayList<>(rows);
            sorted.sort(Comparator.comparing(Interval::start));
            for (int index = 1; index < sorted.size(); index++) {
                Interval previous = sorted.get(index - 1);
                Interval current = sorted.get(index);
                if (crossGroupOnly && Objects.equals(previous.groupId(), current.groupId())) {
                    continue;
                }
                double hours = Duration.between(previous.end(), current.start()).toMinutes() / 60d;
                if (hours <= 0) {
                    zeroRest++;
                } else if (hours < SHORT_REST_HOURS) {
                    shortRest++;
                }
                if (hours < min) {
                    min = hours;
                }
            }
        }

        double minHours() {
            if (min == Double.MAX_VALUE) {
                return 0d;
            }
            return Math.round(Math.max(0d, min) * 10d) / 10d;
        }
    }
}
