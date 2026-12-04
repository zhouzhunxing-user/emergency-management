package com.jtzn.emergency.duty.service.impl;

import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.entity.DutyScheduleCell;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleIssueVO;
import com.jtzn.emergency.system.entity.SysUser;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DutyScheduleChecksTest {
    private static final YearMonth MONTH = YearMonth.of(2028, 2);

    @Test
    void reportsCoverageEvenWhenReferencedShiftIsGone() {
        List<DutyScheduleIssueVO> issues = DutyScheduleChecks.check(MONTH, List.of(1L, 9L),
                Map.of(1L, shift(1, "08:00", "16:00", false)), List.of(), List.of(), Map.of(), Map.of(), List.of());
        assertThat(issues.stream().filter(issue -> "MISSING_GROUP".equals(issue.getCode()))).hasSize(29);
        assertThat(issues.stream().filter(issue -> "INVALID_SHIFT".equals(issue.getCode())))
                .singleElement().satisfies(issue -> {
                    assertThat(issue.getShiftId()).isEqualTo(9L);
                    assertThat(issue.getDutyDate()).isNull();
                });
    }

    @Test
    void locatesCrossMonthConflictOnDraftAndIgnoresTouchingIntervals() {
        var morning = shift(1, "07:30", "15:30", false);
        var night = shift(2, "22:00", "08:00", true);
        var shifts = Map.of(1L, morning, 2L, night);
        var people = Map.of(7L, user(7, 4, 1), 8L, user(8, 4, 1));
        var groups = Map.of(1L, group(1, 7, List.of(7L)), 2L, group(2, 8, List.of(7L, 8L)));
        var draft = List.of(cell("2028-02-01", 1, 1));
        var published = List.of(cell("2028-01-31", 2, 2));
        assertThat(DutyScheduleChecks.check(MONTH, List.of(1L), shifts, draft, published, groups, people, List.of())
                .stream().filter(issue -> "TIME_OVERLAP".equals(issue.getCode())))
                .singleElement().satisfies(issue -> {
                    assertThat(issue.getDutyDate()).isEqualTo(LocalDate.of(2028, 2, 1));
                    assertThat(issue.getRelatedDutyDate()).isEqualTo(LocalDate.of(2028, 1, 31));
                    assertThat(issue.getRelatedShiftId()).isEqualTo(2L);
                });
        morning.setStartTime(LocalTime.of(8, 0));
        assertThat(DutyScheduleChecks.check(MONTH, List.of(1L), shifts, draft, published, groups, people, List.of())
                .stream().map(DutyScheduleIssueVO::getCode)).doesNotContain("TIME_OVERLAP");
    }

    @Test
    void preservesSameDayGroupRuleAndReportsIneligiblePeopleSeparately() {
        var shifts = Map.of(1L, shift(1, "07:30", "15:30", false), 2L, shift(2, "15:30", "22:00", false));
        var group = group(1, 7, List.of(7L, 8L));
        var cells = List.of(cell("2028-02-01", 1, 1), cell("2028-02-01", 2, 1));
        var users = Map.of(7L, user(7, 4, 1), 8L, user(8, 5, 0));
        var checks = DutyScheduleChecks.check(MONTH, List.of(1L, 2L), shifts, cells, List.of(),
                Map.of(1L, group), users, List.of());
        assertThat(checks.stream().map(DutyScheduleIssueVO::getCode))
                .contains("GROUP_DUPLICATE", "INVALID_MEMBERS").doesNotContain("TIME_OVERLAP");
        group.setStatus(0);
        assertThat(DutyScheduleChecks.check(MONTH, List.of(1L, 2L), shifts, cells, List.of(), Map.of(1L, group), users,
                List.of()).stream().filter(issue -> "INVALID_GROUP".equals(issue.getCode()))).hasSize(2);
    }

    @Test
    void checksLeaveAgainstNextDayPartAndDisclosesNoReason() {
        var leave = new DutyAttendanceApplication();
        leave.setApplicantId(7L);
        leave.setStartTime(LocalDateTime.parse("2028-03-01T02:00"));
        leave.setEndTime(LocalDateTime.parse("2028-03-01T03:00"));
        leave.setReason("sensitive text");
        var shifts = Map.of(2L, shift(2, "22:00", "08:00", true));
        var cells = List.of(cell("2028-02-29", 2, 1));
        var groups = Map.of(1L, group(1, 7, List.of(7L)));
        var users = Map.of(7L, user(7, 4, 1));
        assertThat(DutyScheduleChecks.check(MONTH, List.of(2L), shifts, cells, List.of(), groups, users, List.of(leave))
                .stream().filter(issue -> "APPROVED_LEAVE".equals(issue.getCode())))
                .singleElement().satisfies(issue -> {
                    // 单人请假不再阻塞整月排班，只做预警
                    assertThat(issue.getLevel()).isEqualTo("WARNING");
                    assertThat(issue.getDutyDate()).isEqualTo(LocalDate.of(2028, 2, 29));
                    assertThat(issue.getDetail()).contains("2028-03-01 02:00").contains("2028-03-01 03:00");
                    assertThat(issue.getDetail()).doesNotContain("sensitive text");
                });
        leave.setStartTime(LocalDateTime.parse("2028-03-01T08:00"));
        leave.setEndTime(LocalDateTime.parse("2028-03-01T09:00"));
        assertThat(DutyScheduleChecks.check(MONTH, List.of(2L), shifts, cells, List.of(), groups, users, List.of(leave))
                .stream().map(DutyScheduleIssueVO::getCode)).doesNotContain("APPROVED_LEAVE");
    }

    private static DutyShift shift(long id, String start, String end, boolean crossDay) {
        DutyShift shift = new DutyShift();
        shift.setShiftId(id);
        shift.setShiftName("班次 " + id);
        shift.setStartTime(LocalTime.parse(start));
        shift.setEndTime(LocalTime.parse(end));
        shift.setCrossDay(crossDay ? 1 : 0);
        shift.setStatus(1);
        return shift;
    }

    private static DutyGroup group(long id, long leader, List<Long> members) {
        DutyGroup group = new DutyGroup();
        group.setGroupId(id);
        group.setOrgId(4L);
        group.setGroupName("班组 " + id);
        group.setLeaderId(leader);
        group.setStatus(1);
        group.setMemberIds(members);
        return group;
    }

    private static SysUser user(long id, long org, int status) {
        SysUser user = new SysUser();
        user.setUserId(id);
        user.setOrgId(org);
        user.setStatus(status);
        user.setNickName("人员 " + id);
        return user;
    }

    private static DutyScheduleCell cell(String date, long shift, long group) {
        var cell = new DutyScheduleCell();
        cell.setDutyDate(LocalDate.parse(date));
        cell.setShiftId(shift);
        cell.setGroupId(group);
        return cell;
    }
}
