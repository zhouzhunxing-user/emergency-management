package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.entity.DutyScheduleCell;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleIssueVO;
import com.jtzn.emergency.system.entity.SysUser;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** 月度草稿发布校验。业务时间为北京时间，区间按左闭右开处理。 */
final class DutyScheduleChecks {

    private DutyScheduleChecks() { }

    /** 班次键；相邻月份冲突也可带上另一侧的班次和日期。 */
    private record Slot(LocalDate date, Long shiftId) { }

    /** 已分配的值守时段。 */
    private record Assignment(Slot slot, DutyShift shift, DutyGroup group, LocalDateTime start,
                              LocalDateTime end, TreeSet<Long> people, boolean adjacent) { }

    static List<DutyScheduleIssueVO> check(YearMonth month, List<Long> requiredShiftIds,
            Map<Long, DutyShift> shifts, List<DutyScheduleCell> cells, List<DutyScheduleCell> adjacentCells,
            Map<Long, DutyGroup> groups, Map<Long, SysUser> users, List<DutyAttendanceApplication> leave) {
        List<DutyScheduleIssueVO> issues = new ArrayList<>();
        if (requiredShiftIds.isEmpty()) {
            add(issues, "INVALID_SHIFT", null, null, "没有可用班次", "先在业务配置启用班次，再重新生成草稿。");
            return issues;
        }
        var bySlot = cells.stream().collect(Collectors.toMap(DutyScheduleChecks::slot, cell -> cell));
        var leaveByUser = leave.stream().collect(Collectors.groupingBy(DutyAttendanceApplication::getApplicantId));
        List<Assignment> assignments = new ArrayList<>();
        for (Long shiftId : requiredShiftIds) {
            DutyShift shift = shifts.get(shiftId);
            if (shift == null || !Integer.valueOf(1).equals(shift.getStatus()) || !validTime(shift)) {
                String label = shift == null ? "班次 #" + shiftId : shift.getShiftName();
                add(issues, "INVALID_SHIFT", new Slot(null, shiftId), null, label + "不可用",
                        "班次已停用、删除或时间配置无效。请到业务配置修正，或重新生成时选择其他班次。");
                continue;
            }
            for (int day = 1; day <= month.lengthOfMonth(); day++) {
                Slot key = new Slot(month.atDay(day), shiftId);
                DutyScheduleCell cell = bySlot.get(key);
                String title = key.date() + " " + shift.getShiftName();
                if (cell == null) {
                    add(issues, "MISSING_GROUP", key, null, title + "未安排班组", "为该班次安排一个启用班组。");
                    continue;
                }
                DutyGroup group = groups.get(cell.getGroupId());
                if (group == null || !Integer.valueOf(1).equals(group.getStatus())) {
                    add(issues, "INVALID_GROUP", key, null, title + "的班组不可用", "请替换为本级启用班组。");
                    continue;
                }
                TreeSet<Long> people = people(group);
                if (group.getLeaderId() == null) {
                    add(issues, "INVALID_MEMBERS", key, null, title + "未配置组长", "补齐组长，或替换值班班组。");
                }
                var invalid = people.stream().filter(id -> !eligible(users.get(id), group.getOrgId())).toList();
                if (!invalid.isEmpty()) {
                    add(issues, "INVALID_MEMBERS", key, null, title + "含不可用人员",
                            names(invalid, users) + "：账号已停用、不存在或已离开本机构。请修正班组或调整排班。");
                    people.removeAll(invalid);
                }
                Assignment assignment = assignment(key, shift, group, people, false);
                List<Long> away = people.stream().filter(id -> leaveByUser.getOrDefault(id, List.of()).stream()
                        .anyMatch(row -> overlaps(assignment.start(), assignment.end(), row.getStartTime(), row.getEndTime())))
                        .toList();
                if (!away.isEmpty()) {
                    // 单人请假不阻塞整月排班：降级为预警，班组按剩余人员值守，考勤自动记请假
                    String periods = away.stream()
                            .flatMap(id -> leaveByUser.get(id).stream()
                                    .filter(row -> overlaps(assignment.start(), assignment.end(),
                                            row.getStartTime(), row.getEndTime()))
                                    .map(row -> timeText(row.getStartTime()) + "~" + timeText(row.getEndTime())))
                            .distinct().collect(Collectors.joining("、"));
                    addWarning(issues, "APPROVED_LEAVE", key, null, title + "与已批准请假重叠",
                            names(away, users) + "，请假时段 " + periods + "；该班次按剩余人员正常值守。此处不展示请假事由。");
                }
                assignments.add(assignment);
            }
        }
        for (DutyScheduleCell cell : adjacentCells) {
            DutyShift shift = shifts.get(cell.getShiftId());
            DutyGroup group = groups.get(cell.getGroupId());
            if (shift != null && validTime(shift) && group != null) {
                // 已发布邻月仍有排班义务；班组或班次后来停用不自动解除义务。
                assignments.add(assignment(slot(cell), shift, group, people(group), true));
            }
        }
        checkDuplicates(issues, assignments);
        issues.sort(Comparator.comparing(DutyScheduleIssueVO::getDutyDate,
                        Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(DutyScheduleIssueVO::getShiftId, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(DutyScheduleIssueVO::getCode).thenComparing(DutyScheduleIssueVO::getDetail));
        return issues;
    }

    private static void checkDuplicates(List<DutyScheduleIssueVO> issues, List<Assignment> assignments) {
        Map<LocalDate, List<Assignment>> dayGroups = new HashMap<>();
        List<Assignment> active = new ArrayList<>();
        assignments.sort(Comparator.comparing(Assignment::start).thenComparing(a -> a.slot().shiftId()));
        for (Assignment a : assignments) {
            if (!a.adjacent()) {
                var peers = dayGroups.computeIfAbsent(a.slot().date(), key -> new ArrayList<>());
                for (Assignment b : peers) {
                    if (Objects.equals(a.group().getGroupId(), b.group().getGroupId())) {
                        add(issues, "GROUP_DUPLICATE", a.slot(), b.slot(), a.slot().date() + " " + a.group().getGroupName()
                                + "重复排班", "同一班组不能在同一天承担多个班次：" + label(b) + "、" + label(a) + "。");
                    }
                }
                peers.add(a);
            }
            active.removeIf(b -> !b.end().isAfter(a.start()));
            for (Assignment b : active) {
                if (a.adjacent() && b.adjacent()) continue;
                boolean sameGroup = Objects.equals(a.group().getGroupId(), b.group().getGroupId());
                if (sameGroup && a.slot().date().equals(b.slot().date())) continue;
                var shared = new TreeSet<>(a.people());
                shared.retainAll(b.people());
                if (!sameGroup && shared.isEmpty()) continue;
                Assignment local = a.adjacent() ? b : a;
                Assignment other = local == a ? b : a;
                add(issues, "TIME_OVERLAP", local.slot(), other.slot(), local.slot().date() + " "
                        + local.shift().getShiftName() + "存在时段冲突",
                        (sameGroup ? a.group().getGroupName() + "重复值守" : "两班组有共同值班人员（" + shared.size() + "人）")
                                + "：" + label(local) + "与" + label(other) + (other.adjacent() ? "（相邻月已发布）" : "")
                                + "。请调整本月值班班组。");
            }
            active.add(a);
        }
    }

    private static Assignment assignment(Slot slot, DutyShift shift, DutyGroup group, TreeSet<Long> people,
                                         boolean adjacent) {
        LocalDate endDate = Integer.valueOf(1).equals(shift.getCrossDay()) ? slot.date().plusDays(1) : slot.date();
        return new Assignment(slot, shift, group, slot.date().atTime(shift.getStartTime()),
                endDate.atTime(shift.getEndTime()), people, adjacent);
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

    private static String names(List<Long> ids, Map<Long, SysUser> users) {
        return ids.stream().map(id -> {
            SysUser user = users.get(id);
            return user == null ? "人员 #" + id : Objects.toString(user.getNickName(), "人员 #" + id);
        }).collect(Collectors.joining("、"));
    }

    private static String label(Assignment a) { return a.slot().date() + " " + a.shift().getShiftName(); }

    private static String timeText(LocalDateTime time) {
        return time == null ? "—" : time.toLocalDate() + " " + time.toLocalTime().withNano(0);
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
