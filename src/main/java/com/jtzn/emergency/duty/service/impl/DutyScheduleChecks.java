package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.entity.DutyScheduleCell;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleIssueVO;
import com.jtzn.emergency.duty.support.DutyTime;
import com.jtzn.emergency.system.entity.SysUser;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** 月度草稿发布校验。业务时间为北京时间，区间按左闭右开处理。 */
final class DutyScheduleChecks {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final long SHORT_REST_MINUTES = 8L * 60L;

    private DutyScheduleChecks() { }

    /** 班次键；相邻月份冲突也可带上另一侧的班次和日期。 */
    private record Slot(LocalDate date, Long shiftId) { }

    /** 已分配的值守时段。 */
    private record Assignment(Slot slot, DutyShift shift, DutyGroup group, LocalDateTime start,
                              LocalDateTime end, TreeSet<Long> people, boolean adjacent) { }

    /** 单元格上的请假与人员信息，供前端矩阵轻量展示。 */
    record CellLeaveInfo(int leaveCount, List<String> leaveNotes, int memberCount, List<String> memberNames) { }

    /** 校验结果：问题列表 + 每个单元格的请假/人员信息。 */
    record Result(List<DutyScheduleIssueVO> issues, Map<String, CellLeaveInfo> cellLeaves) { }

    static List<DutyScheduleIssueVO> check(YearMonth month, List<Long> requiredShiftIds,
            Map<Long, DutyShift> shifts, List<DutyScheduleCell> cells, List<DutyScheduleCell> adjacentCells,
            Map<Long, DutyGroup> groups, Map<Long, SysUser> users, List<DutyAttendanceApplication> leave) {
        return analyze(month, requiredShiftIds, shifts, cells, adjacentCells, groups, users, leave, null).issues();
    }

    /**
     * 执行排班检查。
     *
     * @param today 业务今天；为空表示不做历史日期过滤（兼容旧调用与单测）
     */
    static Result analyze(YearMonth month, List<Long> requiredShiftIds,
            Map<Long, DutyShift> shifts, List<DutyScheduleCell> cells, List<DutyScheduleCell> adjacentCells,
            Map<Long, DutyGroup> groups, Map<Long, SysUser> users, List<DutyAttendanceApplication> leave,
            LocalDate today) {
        return analyze(month, requiredShiftIds, shifts, cells, adjacentCells, groups, null, users, leave, today);
    }

    /**
     * 执行排班检查，支持按邻居排班 {@code scheduleId} 隔离上下两邻月的已发布人员快照。
     */
    static Result analyze(YearMonth month, List<Long> requiredShiftIds,
            Map<Long, DutyShift> shifts, List<DutyScheduleCell> cells, List<DutyScheduleCell> adjacentCells,
            Map<Long, DutyGroup> groups, Map<Long, Map<Long, DutyGroup>> adjacentGroupsBySchedule,
            Map<Long, SysUser> users, List<DutyAttendanceApplication> leave, LocalDate today) {
        List<DutyScheduleIssueVO> issues = new ArrayList<>();
        Map<String, CellLeaveInfo> cellLeaves = new LinkedHashMap<>();
        if (requiredShiftIds.isEmpty()) {
            add(issues, "INVALID_SHIFT", null, null, "没有可用班次", "先在业务配置启用班次，再重新生成草稿。");
            return new Result(issues, cellLeaves);
        }
        var bySlot = cells.stream().collect(Collectors.toMap(DutyScheduleChecks::slot, cell -> cell, (a, b) -> a));
        var leaveByUser = leave.stream().collect(Collectors.groupingBy(DutyAttendanceApplication::getApplicantId));
        List<Assignment> assignments = new ArrayList<>();
        for (Long shiftId : requiredShiftIds) {
            DutyShift shift = shifts.get(shiftId);
            if (shift == null || !Integer.valueOf(1).equals(shift.getStatus()) || !validTime(shift)) {
                String label = shift == null ? "班次 #" + shiftId : shift.getShiftName();
                // 历史月份不再提示整月班次配置问题；当月/未来月份仍提示。
                if (today == null || !month.atEndOfMonth().isBefore(today)) {
                    add(issues, "INVALID_SHIFT", new Slot(null, shiftId), null, label + "不可用",
                            "班次已停用、删除或时间配置无效。请到业务配置修正，或重新生成时选择其他班次。");
                }
                continue;
            }
            for (int day = 1; day <= month.lengthOfMonth(); day++) {
                Slot key = new Slot(month.atDay(day), shiftId);
                boolean past = isPast(key.date(), today);
                DutyScheduleCell cell = bySlot.get(key);
                String title = key.date() + " " + shift.getShiftName();
                if (cell == null) {
                    if (!past) {
                        add(issues, "MISSING_GROUP", key, null, title + "未安排班组", "为该班次安排一个启用班组。");
                    }
                    continue;
                }
                DutyGroup group = groups.get(cell.getGroupId());
                if (group == null || !Integer.valueOf(1).equals(group.getStatus())) {
                    if (!past) {
                        add(issues, "INVALID_GROUP", key, null, title + "的班组不可用", "请替换为本级启用班组。");
                    }
                    continue;
                }
                TreeSet<Long> people = people(group);
                if (group.getLeaderId() == null && !past) {
                    add(issues, "INVALID_MEMBERS", key, null, title + "未配置组长", "补齐组长，或替换值班班组。");
                }
                var invalid = people.stream().filter(id -> !eligible(users.get(id), group.getOrgId())).toList();
                if (!invalid.isEmpty() && !past) {
                    add(issues, "INVALID_MEMBERS", key, null, title + "含不可用人员",
                            names(invalid, users) + "：账号已停用、不存在或已离开本机构。请修正班组或调整排班。");
                }
                people.removeAll(invalid);
                Assignment assignment = assignment(key, shift, group, people, false);
                List<Long> away = away(people, assignment, leaveByUser);
                cellLeaves.put(cellKey(key), cellInfo(people, away, users, leaveByUser, assignment));
                if (!past) {
                    addLeaveIssue(issues, key, title, group, people, away, users, leaveByUser, assignment);
                }
                assignments.add(assignment);
            }
        }
        for (DutyScheduleCell cell : adjacentCells) {
            DutyShift shift = shifts.get(cell.getShiftId());
            Map<Long, DutyGroup> neighborGroups = (adjacentGroupsBySchedule != null && cell.getScheduleId() != null)
                    ? adjacentGroupsBySchedule.getOrDefault(cell.getScheduleId(), groups)
                    : groups;
            DutyGroup group = neighborGroups.get(cell.getGroupId());
            if (shift != null && validTime(shift) && group != null) {
                // 已发布邻月仍有排班义务；班组或班次后来停用不自动解除义务。
                assignments.add(assignment(slot(cell), shift, group, people(group), true));
            }
        }
        checkDuplicates(issues, assignments, today);
        issues.sort(Comparator.comparing(DutyScheduleIssueVO::getDutyDate,
                        Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(DutyScheduleIssueVO::getShiftId, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(DutyScheduleIssueVO::getCode).thenComparing(DutyScheduleIssueVO::getDetail));
        return new Result(issues, cellLeaves);
    }

    /**
     * 请假三级风险：
     * 全组无人值守为阻断，组长请假为提醒，普通组员请假只写单元格角标。
     */
    private static void addLeaveIssue(List<DutyScheduleIssueVO> issues, Slot key, String title, DutyGroup group,
            TreeSet<Long> people, List<Long> away, Map<Long, SysUser> users,
            Map<Long, List<DutyAttendanceApplication>> leaveByUser, Assignment assignment) {
        if (away.isEmpty() || people.isEmpty()) {
            return;
        }
        int remain = people.size() - away.size();
        String periods = periods(away, leaveByUser, assignment);
        if (remain == 0) {
            add(issues, "LEAVE_EMPTY_GROUP", key, null, title + "全组请假无人值守",
                    names(away, users) + "，请假时段 " + periods
                            + "；当前班组无人可值守，请更换班组。此处不展示请假事由。");
            return;
        }
        if (group.getLeaderId() != null && away.contains(group.getLeaderId())) {
            String leaderName = name(group.getLeaderId(), users);
            String leaderPeriods = periods(List.of(group.getLeaderId()), leaveByUser, assignment);
            String extra = away.size() > 1 ? "；另有 " + (away.size() - 1) + " 名组员请假" : "";
            addWarning(issues, "LEADER_ON_LEAVE", key, null, title + "班组长请假",
                    "组长 " + leaderName + "（" + leaderPeriods + "）请假；组内剩余 " + remain
                            + " 人在岗，当天交接班请在交接页指定代班接班人" + extra
                            + "。此处不展示请假事由。");
        }
    }

    private static List<Long> away(TreeSet<Long> people, Assignment assignment,
            Map<Long, List<DutyAttendanceApplication>> leaveByUser) {
        return people.stream().filter(id -> leaveByUser.getOrDefault(id, List.of()).stream()
                .anyMatch(row -> overlaps(assignment.start(), assignment.end(), row.getStartTime(), row.getEndTime())))
                .toList();
    }

    private static CellLeaveInfo cellInfo(TreeSet<Long> people, List<Long> away, Map<Long, SysUser> users,
            Map<Long, List<DutyAttendanceApplication>> leaveByUser, Assignment assignment) {
        List<String> memberNames = people.stream().map(id -> name(id, users)).toList();
        List<String> leaveNotes = away.stream()
                .flatMap(id -> leaveByUser.getOrDefault(id, List.of()).stream()
                        .filter(row -> overlaps(assignment.start(), assignment.end(), row.getStartTime(), row.getEndTime()))
                        .map(row -> name(id, users) + " " + shortPeriod(row.getStartTime(), row.getEndTime())))
                .distinct().toList();
        return new CellLeaveInfo(away.size(), leaveNotes, people.size(), memberNames);
    }

    private static void checkDuplicates(List<DutyScheduleIssueVO> issues, List<Assignment> assignments,
            LocalDate today) {
        Map<LocalDate, List<Assignment>> dayGroups = new HashMap<>();
        List<Assignment> active = new ArrayList<>();
        assignments.sort(Comparator.comparing(Assignment::start).thenComparing(a -> a.slot().shiftId()));
        for (Assignment a : assignments) {
            if (!a.adjacent()) {
                var peers = dayGroups.computeIfAbsent(a.slot().date(), key -> new ArrayList<>());
                for (Assignment b : peers) {
                    if (Objects.equals(a.group().getGroupId(), b.group().getGroupId()) && !isPast(a.slot().date(), today)) {
                        add(issues, "GROUP_DUPLICATE", a.slot(), b.slot(), a.slot().date() + " "
                                        + a.group().getGroupName() + "重复排班",
                                "同一班组不能在同一天承担多个班次：" + label(b) + "、" + label(a) + "。");
                    }
                }
                peers.add(a);
            }
            for (Assignment b : active) {
                if (a.adjacent() && b.adjacent()) {
                    continue;
                }
                boolean sameGroup = Objects.equals(a.group().getGroupId(), b.group().getGroupId());
                if (sameGroup && a.slot().date().equals(b.slot().date())) {
                    // 同日同班组已经由 GROUP_DUPLICATE 报过，不重复报连轴转。
                    continue;
                }
                var shared = new TreeSet<>(a.people());
                shared.retainAll(b.people());
                if (!sameGroup && shared.isEmpty()) {
                    continue;
                }
                Assignment local = a.adjacent() ? b : a;
                Assignment other = local == a ? b : a;
                if (isPast(local.slot().date(), today)) {
                    continue;
                }
                if (b.end().equals(a.start())) {
                    addWarning(issues, "CONSECUTIVE_SHIFT", local.slot(), other.slot(),
                            local.slot().date() + " " + local.shift().getShiftName() + "存在连轴转值守",
                            (sameGroup ? local.group().getGroupName()
                                    : "共同值班人员（" + shared.size() + "人）")
                                    + "连续值守 " + label(b) + " 与 " + label(a)
                                    + "，中间无休整间隔，建议调整避免疲劳值守。");
                    continue;
                }
                if (!b.end().isAfter(a.start())) {
                    long restMinutes = Duration.between(b.end(), a.start()).toMinutes();
                    if (restMinutes > 0 && restMinutes < SHORT_REST_MINUTES) {
                        String restHours = String.format("%.1f", restMinutes / 60d);
                        addWarning(issues, "SHORT_REST", local.slot(), other.slot(),
                                local.slot().date() + " " + local.shift().getShiftName() + "换班休整不足",
                                (sameGroup ? local.group().getGroupName()
                                        : "共同值班人员（" + shared.size() + "人）")
                                        + "在 " + label(b) + " 与 " + label(a)
                                        + " 之间仅休整 " + restHours + " 小时（不足 8 小时），建议调整。");
                    }
                    continue;
                }
                add(issues, "TIME_OVERLAP", local.slot(), other.slot(),
                        local.slot().date() + " " + local.shift().getShiftName() + "存在时段冲突",
                        (sameGroup ? a.group().getGroupName() + "重复值守"
                                : "两班组有共同值班人员（" + shared.size() + "人）")
                                + "：" + label(local) + "与" + label(other)
                                + (other.adjacent() ? "（相邻月已发布）" : "")
                                + "。请调整本月值班班组。");
            }
            active.removeIf(b -> !b.end().isAfter(a.start())
                    && Duration.between(b.end(), a.start()).toMinutes() >= SHORT_REST_MINUTES);
            active.add(a);
        }
    }

    private static Assignment assignment(Slot slot, DutyShift shift, DutyGroup group, TreeSet<Long> people,
                                         boolean adjacent) {
        return new Assignment(slot, shift, group, slot.date().atTime(shift.getStartTime()),
                DutyTime.shiftEndDateTime(slot.date(), shift), people, adjacent);
    }

    private static boolean validTime(DutyShift shift) {
        if (shift.getStartTime() == null || shift.getEndTime() == null) return false;
        return Integer.valueOf(1).equals(shift.getCrossDay()) ? !shift.getEndTime().isAfter(shift.getStartTime())
                : shift.getEndTime().isAfter(shift.getStartTime());
    }

    private static boolean overlaps(LocalDateTime start, LocalDateTime end, LocalDateTime otherStart,
                                    LocalDateTime otherEnd) {
        return otherStart != null && otherEnd != null && start.isBefore(otherEnd) && otherStart.isBefore(end);
    }

    private static boolean eligible(SysUser user, Long orgId) {
        return user != null && Integer.valueOf(1).equals(user.getStatus()) && Objects.equals(orgId, user.getOrgId());
    }

    private static TreeSet<Long> people(DutyGroup group) {
        var result = new TreeSet<Long>();
        if (group.getMemberIds() != null) result.addAll(group.getMemberIds());
        if (group.getLeaderId() != null) result.add(group.getLeaderId());
        return result;
    }

    private static Slot slot(DutyScheduleCell cell) { return new Slot(cell.getDutyDate(), cell.getShiftId()); }

    private static String cellKey(Slot slot) { return slot.date() + ":" + slot.shiftId(); }

    private static boolean isPast(LocalDate date, LocalDate today) {
        return today != null && date != null && date.isBefore(today);
    }

    private static String names(List<Long> ids, Map<Long, SysUser> users) {
        return ids.stream().map(id -> name(id, users)).collect(Collectors.joining("、"));
    }

    private static String name(Long id, Map<Long, SysUser> users) {
        SysUser user = users.get(id);
        return user == null ? "人员 #" + id : Objects.toString(user.getNickName(), "人员 #" + id);
    }

    private static String periods(List<Long> ids, Map<Long, List<DutyAttendanceApplication>> leaveByUser,
            Assignment assignment) {
        return ids.stream()
                .flatMap(id -> leaveByUser.getOrDefault(id, List.of()).stream()
                        .filter(row -> overlaps(assignment.start(), assignment.end(), row.getStartTime(), row.getEndTime()))
                        .map(row -> timeText(row.getStartTime()) + "~" + timeText(row.getEndTime())))
                .distinct().collect(Collectors.joining("、"));
    }

    private static String label(Assignment a) { return a.slot().date() + " " + a.shift().getShiftName(); }

    private static String timeText(LocalDateTime time) {
        return time == null ? "—" : time.toLocalDate() + " " + time.toLocalTime().withNano(0);
    }

    private static String shortPeriod(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) return "—";
        if (start.toLocalDate().equals(end.toLocalDate())) {
            return start.toLocalTime().format(TIME) + "~" + end.toLocalTime().format(TIME);
        }
        return start.toLocalDate() + " " + start.toLocalTime().format(TIME)
                + "~" + end.toLocalDate() + " " + end.toLocalTime().format(TIME);
    }

    private static void add(List<DutyScheduleIssueVO> issues, String code, Slot slot, Slot related,
                            String title, String detail) {
        add(issues, "BLOCKER", code, slot, related, title, detail);
    }

    /** 预警级问题：展示给用户但不阻塞发布。 */
    private static void addWarning(List<DutyScheduleIssueVO> issues, String code, Slot slot, Slot related,
                                   String title, String detail) {
        add(issues, "WARNING", code, slot, related, title, detail);
    }

    private static void add(List<DutyScheduleIssueVO> issues, String level, String code, Slot slot, Slot related,
                            String title, String detail) {
        DutyScheduleIssueVO issue = new DutyScheduleIssueVO();
        issue.setCode(code);
        issue.setLevel(level);
        if (slot != null) {
            issue.setDutyDate(slot.date());
            issue.setShiftId(slot.shiftId());
        }
        if (related != null) {
            issue.setRelatedDutyDate(related.date());
            issue.setRelatedShiftId(related.shiftId());
        }
        issue.setTitle(title);
        issue.setDetail(detail);
        issues.add(issue);
    }
}
