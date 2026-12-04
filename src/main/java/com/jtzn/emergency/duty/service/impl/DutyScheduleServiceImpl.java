package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.entity.DutyGroupMember;
import com.jtzn.emergency.duty.entity.DutySchedule;
import com.jtzn.emergency.duty.entity.DutyScheduleCell;
import com.jtzn.emergency.duty.entity.DutyScheduleShift;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.mapper.DutyAttendanceApplicationMapper;
import com.jtzn.emergency.duty.mapper.DutyGroupMapper;
import com.jtzn.emergency.duty.mapper.DutyGroupMemberMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleCellMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleShiftMapper;
import com.jtzn.emergency.duty.mapper.DutyShiftMapper;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyGroupLeaderRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyGroupRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleCellRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleGenerateRequest;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyLeaderCandidateVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleCellVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleIssueVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleMetaVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyShiftContextVO;
import com.jtzn.emergency.duty.service.DutyConfigService;
import com.jtzn.emergency.duty.service.DutyScheduleService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 值班安排服务实现，班组和排班均按当前机构隔离。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DutyScheduleServiceImpl implements DutyScheduleService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_PUBLISHED = "PUBLISHED";

    private final DutyGroupMapper groupMapper;
    private final DutyGroupMemberMapper groupMemberMapper;
    private final DutyScheduleMapper scheduleMapper;
    private final DutyScheduleCellMapper scheduleCellMapper;
    private final DutyScheduleShiftMapper scheduleShiftMapper;
    private final DutyShiftMapper shiftMapper;
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;
    private final DutyAttendanceApplicationMapper applicationMapper;
    private final DutyConfigService dutyConfigService;

    @Override
    public DutyScheduleMetaVO meta() {
        DutyScheduleMetaVO meta = new DutyScheduleMetaVO();
        meta.setShifts(activeShifts(currentOrgId()));
        meta.setGroups(groups(currentOrgId(), true));
        return meta;
    }

    @Override
    public List<DutyGroup> listGroups() {
        return groups(currentOrgId(), false);
    }

    @Override
    public List<DutyLeaderCandidateVO> memberCandidates() {
        return candidateUsers(currentOrgId());
    }

    @Override
    public List<DutyLeaderCandidateVO> leaderCandidates(Long groupId) {
        DutyGroup group = getGroup(groupId, currentOrgId());
        return candidateUsers(group.getOrgId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveGroup(DutyGroupRequest request) {
        Long orgId = writableOrgLock();
        String groupName = request.getGroupName().trim();
        LambdaQueryWrapper<DutyGroup> nameWrapper = new LambdaQueryWrapper<DutyGroup>()
                .eq(DutyGroup::getOrgId, orgId)
                .eq(DutyGroup::getGroupName, groupName);
        if (request.getGroupId() != null) {
            nameWrapper.ne(DutyGroup::getGroupId, request.getGroupId());
        }
        if (groupMapper.selectCount(nameWrapper) > 0) {
            throw new ServiceException("当前机构已存在同名班组");
        }
        Long leaderId = request.getLeaderId();
        List<Long> memberIds = request.getMemberIds() == null
                ? new ArrayList<>()
                : request.getMemberIds().stream().filter(Objects::nonNull).distinct()
                .collect(Collectors.toCollection(ArrayList::new));
        if (leaderId != null && !memberIds.contains(leaderId)) {
            memberIds.add(leaderId);
        }
        if (request.getStatus() != null && !Integer.valueOf(0).equals(request.getStatus())
                && !Integer.valueOf(1).equals(request.getStatus())) {
            throw new ServiceException("班组状态不正确");
        }
        validateGroupUsers(orgId, leaderId, memberIds);
        DutyGroup group;
        if (request.getGroupId() == null) {
            group = new DutyGroup();
            group.setOrgId(orgId);
            group.setGroupName(groupName);
            group.setLeaderId(leaderId);
            group.setSortOrder(request.getSortOrder() == null ? 0 : request.getSortOrder());
            group.setStatus(request.getStatus() == null ? 1 : request.getStatus());
            group.setRemark(request.getRemark());
            groupMapper.insert(group);
        } else {
            group = getGroup(request.getGroupId(), orgId);
            group.setGroupName(groupName);
            group.setLeaderId(leaderId);
            group.setSortOrder(request.getSortOrder() == null ? group.getSortOrder() : request.getSortOrder());
            group.setStatus(request.getStatus() == null ? group.getStatus() : request.getStatus());
            group.setRemark(request.getRemark());
            groupMapper.updateById(group);
            groupMemberMapper.delete(new LambdaQueryWrapper<DutyGroupMember>()
                    .eq(DutyGroupMember::getGroupId, group.getGroupId()));
        }
        for (int i = 0; i < memberIds.size(); i++) {
            DutyGroupMember member = new DutyGroupMember();
            member.setGroupId(group.getGroupId());
            member.setUserId(memberIds.get(i));
            member.setSortOrder(i);
            groupMemberMapper.insert(member);
        }
        log.info("保存班组：orgId={}，groupId={}，name={}，members={}",
                orgId, group.getGroupId(), group.getGroupName(), memberIds.size());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteGroup(Long groupId) {
        DutyGroup group = getGroup(groupId, writableOrgLock());
        if (scheduleCellMapper.selectCount(new LambdaQueryWrapper<DutyScheduleCell>()
                .eq(DutyScheduleCell::getGroupId, groupId)) > 0) {
            throw new ServiceException("该班组已被排班使用，不能删除，只能停用");
        }
        groupMemberMapper.delete(new LambdaQueryWrapper<DutyGroupMember>()
                .eq(DutyGroupMember::getGroupId, groupId));
        groupMapper.deleteById(groupId);
        log.info("删除班组：orgId={}，groupId={}", group.getOrgId(), groupId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setLeader(Long groupId, DutyGroupLeaderRequest request) {
        DutyGroup group = getGroup(groupId, writableOrgLock());
        SysUser user = userMapper.selectById(request.getUserId());
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())
                || !Objects.equals(group.getOrgId(), user.getOrgId())) {
            throw new ServiceException("组长必须是当前机构的启用用户");
        }
        DutyGroupMember member = groupMemberMapper.selectOne(new LambdaQueryWrapper<DutyGroupMember>()
                .eq(DutyGroupMember::getGroupId, groupId)
                .eq(DutyGroupMember::getUserId, request.getUserId())
                .last("LIMIT 1"));
        if (member == null) {
            member = new DutyGroupMember();
            member.setGroupId(groupId);
            member.setUserId(request.getUserId());
            member.setSortOrder(0);
            groupMemberMapper.insert(member);
        }
        group.setLeaderId(request.getUserId());
        groupMapper.updateById(group);
        log.info("设置班组长：orgId={}，groupId={}，leaderId={}", group.getOrgId(), groupId, request.getUserId());
    }

    @Override
    public DutyScheduleVO getSchedule(String month) {
        validateMonth(month);
        DutySchedule schedule = scheduleMapper.selectOne(new LambdaQueryWrapper<DutySchedule>()
                .eq(DutySchedule::getOrgId, currentOrgId())
                .eq(DutySchedule::getScheduleMonth, month)
                .last("LIMIT 1"));
        return schedule == null ? null : buildVO(schedule);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyScheduleVO generate(DutyScheduleGenerateRequest request) {
        String month = request.getScheduleMonth();
        validateMonth(month);
        Long orgId = writableOrgLock();
        List<DutyShift> shifts = resolveShifts(orgId, request.getShiftIds());
        if (shifts.isEmpty()) {
            throw new ServiceException("请选择本月参与班次");
        }
        List<DutyGroup> selectedGroups = resolveGroups(orgId, request.getGroupIds());
        if (selectedGroups.size() < shifts.size()) {
            throw new ServiceException("参与班组数量不能少于本月班次数量");
        }
        DutyGroup startGroup = selectedGroups.stream()
                .filter(group -> Objects.equals(group.getGroupId(), request.getStartGroupId()))
                .findFirst()
                .orElseThrow(() -> new ServiceException("起始班组不在参与班组中"));
        if (selectedGroups.stream().anyMatch(group -> group.getLeaderId() == null)) {
            throw new ServiceException("存在未设置组长的班组，请先设置组长");
        }
        DutyShift startShift = shifts.stream()
                .filter(shift -> Objects.equals(shift.getShiftId(), request.getStartShiftId()))
                .findFirst()
                .orElseThrow(() -> new ServiceException("起始班次不存在或已停用"));

        DutySchedule schedule = scheduleMapper.selectOne(new LambdaQueryWrapper<DutySchedule>()
                .eq(DutySchedule::getOrgId, orgId)
                .eq(DutySchedule::getScheduleMonth, month)
                .last("LIMIT 1"));
        if (schedule != null && STATUS_PUBLISHED.equals(schedule.getStatus())) {
            throw new ServiceException("已发布排班不能重新生成，请先撤回草稿");
        }
        if (schedule == null) {
            schedule = new DutySchedule();
            schedule.setOrgId(orgId);
            schedule.setScheduleMonth(month);
            schedule.setStatus(STATUS_DRAFT);
            scheduleMapper.insert(schedule);
        } else {
            scheduleCellMapper.delete(new LambdaQueryWrapper<DutyScheduleCell>()
                    .eq(DutyScheduleCell::getScheduleId, schedule.getScheduleId()));
            scheduleShiftMapper.delete(new LambdaQueryWrapper<DutyScheduleShift>()
                    .eq(DutyScheduleShift::getScheduleId, schedule.getScheduleId()));
        }

        for (int i = 0; i < shifts.size(); i++) {
            DutyScheduleShift scheduleShift = new DutyScheduleShift();
            scheduleShift.setScheduleId(schedule.getScheduleId());
            scheduleShift.setShiftId(shifts.get(i).getShiftId());
            scheduleShift.setSortOrder(i);
            scheduleShiftMapper.insert(scheduleShift);
        }

        YearMonth yearMonth = YearMonth.parse(month);
        int startGroupIndex = selectedGroups.indexOf(startGroup);
        int startShiftIndex = shifts.indexOf(startShift);
        int groupCount = selectedGroups.size();
        int daysPerTurn = request.getDaysPerTurn();
        int directionStep = "BACKWARD".equals(request.getDirection()) ? 1 : -1;
        for (int day = 1; day <= yearMonth.lengthOfMonth(); day++) {
            int turn = daysPerTurn == 0 ? 0 : (day - 1) / daysPerTurn;
            for (int shiftIndex = 0; shiftIndex < shifts.size(); shiftIndex++) {
                int groupIndex = Math.floorMod(startGroupIndex + shiftIndex - startShiftIndex
                        + directionStep * turn, groupCount);
                DutyScheduleCell cell = new DutyScheduleCell();
                cell.setScheduleId(schedule.getScheduleId());
                cell.setDutyDate(yearMonth.atDay(day));
                cell.setShiftId(shifts.get(shiftIndex).getShiftId());
                cell.setGroupId(selectedGroups.get(groupIndex).getGroupId());
                scheduleCellMapper.insert(cell);
            }
        }
        log.info("生成月度排班：orgId={}，month={}，groups={}，daysPerTurn={}，direction={}",
                orgId, month, groupCount, daysPerTurn, request.getDirection());
        return buildVO(schedule);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyScheduleVO updateCell(DutyScheduleCellRequest request) {
        Long orgId = writableOrgLock();
        DutySchedule schedule = getSchedule(orgId, request.getScheduleId());
        if (STATUS_PUBLISHED.equals(schedule.getStatus())) {
            throw new ServiceException("已发布排班不能直接调整，请先撤回草稿");
        }
        DutyGroup group = getGroup(request.getGroupId(), schedule.getOrgId());
        DutyShift shift = getShift(request.getShiftId(), schedule.getOrgId());
        if (!Integer.valueOf(1).equals(group.getStatus()) || !Integer.valueOf(1).equals(shift.getStatus())) {
            throw new ServiceException("仅可安排启用的班组和班次");
        }
        boolean shiftInSchedule = scheduleShiftIds(schedule).contains(shift.getShiftId());
        if (!shiftInSchedule) {
            throw new ServiceException("该班次不在本月排班范围内");
        }
        if (!request.getDutyDate().toString().startsWith(schedule.getScheduleMonth())) {
            throw new ServiceException("值班日期不在当前排班月份");
        }
        List<DutyScheduleCell> dayCells = scheduleCellMapper.selectList(
                new LambdaQueryWrapper<DutyScheduleCell>()
                        .eq(DutyScheduleCell::getScheduleId, schedule.getScheduleId())
                        .eq(DutyScheduleCell::getDutyDate, request.getDutyDate()));
        DutyScheduleCell cell = dayCells.stream()
                .filter(item -> Objects.equals(item.getShiftId(), shift.getShiftId()))
                .findFirst()
                .orElse(null);
        DutyScheduleCell duplicateCell = dayCells.stream()
                .filter(item -> !Objects.equals(item.getShiftId(), shift.getShiftId())
                        && Objects.equals(item.getGroupId(), group.getGroupId()))
                .findFirst()
                .orElse(null);
        if (duplicateCell != null) {
            if (cell == null) {
                throw new ServiceException("目标班组已在其他班次，当前班次为空，无法交换");
            }
            Long originalGroupId = cell.getGroupId();
            duplicateCell.setGroupId(originalGroupId);
            scheduleCellMapper.updateById(duplicateCell);
        }
        if (cell == null) {
            cell = new DutyScheduleCell();
            cell.setScheduleId(schedule.getScheduleId());
            cell.setDutyDate(request.getDutyDate());
            cell.setShiftId(shift.getShiftId());
            cell.setGroupId(group.getGroupId());
            scheduleCellMapper.insert(cell);
        } else {
            cell.setGroupId(group.getGroupId());
            scheduleCellMapper.updateById(cell);
        }
        return buildVO(schedule);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publish(Long scheduleId) {
        Long orgId = writableOrgLock();
        DutySchedule schedule = getSchedule(orgId, scheduleId);
        if (STATUS_PUBLISHED.equals(schedule.getStatus())) return;
        DutyScheduleVO vo = buildVO(schedule);
        // 历史日期已经过去，重发时不再用它拦发布
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        long blockers = vo.getIssues().stream()
                .filter(issue -> "BLOCKER".equals(issue.getLevel()))
                .filter(issue -> issue.getDutyDate() == null || !issue.getDutyDate().isBefore(today))
                .count();
        if (blockers > 0) {
            throw new ServiceException("排班仍有 " + blockers + " 个阻塞问题，不能发布");
        }
        schedule.setStatus(STATUS_PUBLISHED);
        scheduleMapper.updateById(schedule);
        log.info("发布排班：orgId={}，scheduleId={}", schedule.getOrgId(), scheduleId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdraw(Long scheduleId) {
        Long orgId = writableOrgLock();
        DutySchedule schedule = getSchedule(orgId, scheduleId);
        schedule.setStatus(STATUS_DRAFT);
        scheduleMapper.updateById(schedule);
        log.info("撤回排班：orgId={}，scheduleId={}", schedule.getOrgId(), scheduleId);
    }

    private DutyScheduleVO buildVO(DutySchedule schedule) {
        Long orgId = schedule.getOrgId();
        List<Long> requiredShiftIds = scheduleShiftIds(schedule);
        List<DutyGroup> groups = groups(orgId, false);
        Map<Long, DutyGroup> groupMap = groups.stream()
                .collect(Collectors.toMap(DutyGroup::getGroupId, Function.identity()));
        List<DutyScheduleCell> cells = scheduleCellMapper.selectList(
                new LambdaQueryWrapper<DutyScheduleCell>()
                        .eq(DutyScheduleCell::getScheduleId, schedule.getScheduleId())
                        .orderByAsc(DutyScheduleCell::getDutyDate)
                        .orderByAsc(DutyScheduleCell::getShiftId));

        DutyScheduleVO vo = new DutyScheduleVO();
        vo.setScheduleId(schedule.getScheduleId());
        vo.setScheduleMonth(schedule.getScheduleMonth());
        vo.setStatus(schedule.getStatus());
        vo.setPublished(STATUS_PUBLISHED.equals(schedule.getStatus()));
        vo.setShiftIds(requiredShiftIds);
        // 直接下发扬班次快照：停用备勤后，历史已发布排班仍能按快照渲染完整列
        vo.setShifts(monthShifts(schedule));
        YearMonth month = YearMonth.parse(schedule.getScheduleMonth());
        int required = month.lengthOfMonth() * requiredShiftIds.size();
        var requiredIds = new HashSet<>(requiredShiftIds);
        int assigned = (int) cells.stream().filter(cell -> requiredIds.contains(cell.getShiftId())
                && month.equals(YearMonth.from(cell.getDutyDate()))).count();
        vo.setRequiredSlots(required);
        vo.setAssignedSlots(assigned);
        vo.setCoveragePercent(required == 0 ? 0 : Math.round(assigned * 100f / required));
        vo.setCells(cells.stream().map(cell -> {
            DutyScheduleCellVO cellVO = new DutyScheduleCellVO();
            cellVO.setDutyDate(cell.getDutyDate());
            cellVO.setShiftId(cell.getShiftId());
            cellVO.setGroupId(cell.getGroupId());
            DutyGroup group = groupMap.get(cell.getGroupId());
            cellVO.setGroupName(group == null ? null : group.getGroupName());
            cellVO.setLeaderName(group == null ? null : group.getLeaderName());
            return cellVO;
        }).collect(Collectors.toList()));
        List<DutyScheduleIssueVO> issues = buildIssues(orgId, month, requiredShiftIds, cells, groupMap);
        if (vo.isPublished()) {
            // 已发布排班保留当天及未来的请假预警供查看，历史与草稿阻断项不再展示
            LocalDate today = LocalDate.now(BUSINESS_ZONE);
            issues = issues.stream()
                    .filter(issue -> "WARNING".equals(issue.getLevel()))
                    .filter(issue -> issue.getDutyDate() == null || !issue.getDutyDate().isBefore(today))
                    .toList();
        }
        vo.setIssues(issues);
        return vo;
    }

    /** 读取邻月已发布的边界班次和与值守时段有关的本级请假，不暴露申请事由。 */
    private List<DutyScheduleIssueVO> buildIssues(Long orgId, YearMonth month, List<Long> shiftIds,
            List<DutyScheduleCell> cells, Map<Long, DutyGroup> groups) {
        List<DutySchedule> neighbors = scheduleMapper.selectList(new LambdaQueryWrapper<DutySchedule>()
                .eq(DutySchedule::getOrgId, orgId).eq(DutySchedule::getStatus, STATUS_PUBLISHED)
                .in(DutySchedule::getScheduleMonth, month.minusMonths(1).toString(), month.plusMonths(1).toString()));
        LocalDate start = month.atDay(1);
        LocalDate next = month.plusMonths(1).atDay(1);
        List<DutyScheduleCell> adjacent = neighbors.isEmpty() ? List.of() : scheduleCellMapper.selectList(
                new LambdaQueryWrapper<DutyScheduleCell>()
                        .in(DutyScheduleCell::getScheduleId, neighbors.stream().map(DutySchedule::getScheduleId).toList())
                        .in(DutyScheduleCell::getDutyDate, start.minusDays(1), next));
        Set<Long> ids = new HashSet<>(shiftIds);
        adjacent.forEach(row -> ids.add(row.getShiftId()));
        Map<Long, DutyShift> shiftMap = ids.isEmpty() ? Map.of() : shiftMapper.selectBatchIds(ids).stream()
                .filter(row -> Objects.equals(orgId, row.getOrgId()))
                .collect(Collectors.toMap(DutyShift::getShiftId, Function.identity()));
        Set<Long> personIds = new HashSet<>();
        for (DutyScheduleCell cell : cells) {
            DutyGroup group = groups.get(cell.getGroupId());
            if (group == null) continue;
            personIds.addAll(group.getMemberIds());
            if (group.getLeaderId() != null) personIds.add(group.getLeaderId());
        }
        Map<Long, SysUser> users = personIds.isEmpty() ? Map.of() : userMapper.selectBatchIds(personIds).stream()
                .filter(row -> Objects.equals(orgId, row.getOrgId()))
                .collect(Collectors.toMap(SysUser::getUserId, Function.identity()));
        List<DutyAttendanceApplication> leave = personIds.isEmpty() ? List.of() : applicationMapper.selectList(
                new LambdaQueryWrapper<DutyAttendanceApplication>()
                        .select(DutyAttendanceApplication::getApplicantId, DutyAttendanceApplication::getStartTime,
                                DutyAttendanceApplication::getEndTime)
                        .eq(DutyAttendanceApplication::getOrgId, orgId)
                        .eq(DutyAttendanceApplication::getApplicationType, "LEAVE")
                        .eq(DutyAttendanceApplication::getStatus, "APPROVED")
                        .lt(DutyAttendanceApplication::getStartTime, next.plusDays(1).atStartOfDay())
                        .gt(DutyAttendanceApplication::getEndTime, start.atStartOfDay()));
        return DutyScheduleChecks.check(month, shiftIds, shiftMap, cells, adjacent, groups, users, leave);
    }

    @Override
    public DutyShiftContextVO shiftContext() {
        Long orgId = currentOrgId();
        // 统一按北京时间判断当前班次，避免服务器时区与业务时区不一致导致班次错位
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        LocalDate today = now.toLocalDate();
        LocalTime time = now.toLocalTime();
        DutyShiftContextVO vo = new DutyShiftContextVO();
        // 审核开关随上下文一起返回，前端据权限打开前不必再调管理员配置接口
        vo.setReviewRequired(reviewRequired(orgId));
        DutySchedule schedule = monthSchedule(orgId, YearMonth.from(today));
        List<DutyShift> shifts = schedule == null ? List.of() : monthShifts(schedule);
        DutyShift current = shifts.stream().filter(shift -> covers(shift, time)).findFirst().orElse(null);
        if (schedule != null && STATUS_PUBLISHED.equals(schedule.getStatus()) && current != null) {
            LocalDate dutyDate = today;
            if (Integer.valueOf(1).equals(current.getCrossDay()) && time.isBefore(current.getEndTime())) {
                dutyDate = dutyDate.minusDays(1);
            }
            return buildShiftContext(schedule, dutyDate, current);
        }
        // 本月尚未生成/仍是草稿/未配班次或当前不在班次内，月初凌晨都要回看上月跨天夜班
        DutyShiftContextVO carried = previousMonthOvernight(orgId, today, time);
        if (carried != null) {
            return carried;
        }
        if (schedule == null) {
            vo.setHint("本月排班尚未生成，发布后才能按排班带出交接双方");
            return vo;
        }
        if (!STATUS_PUBLISHED.equals(schedule.getStatus())) {
            vo.setHint("本月排班仍是草稿，发布后才能按排班带出交接双方");
            return vo;
        }
        if (shifts.isEmpty()) {
            vo.setHint("本月排班未配置班次，无法按排班带出交接双方");
            return vo;
        }
        vo.setHint("当前时刻不在已发布班次内，无法按排班带出交接双方");
        return vo;
    }

    /**
     * 月初凌晨回看上月：昨日夜班若跨天且仍覆盖当前时刻，按上月排班带出交接双方。
     *
     * @param orgId 机构ID
     * @param today 当前日期
     * @param time  当前时刻
     * @return 班次上下文；上月无匹配跨天夜班时返回 null
     */
    private DutyShiftContextVO previousMonthOvernight(Long orgId, LocalDate today, LocalTime time) {
        DutySchedule previous = monthSchedule(orgId, YearMonth.from(today).minusMonths(1));
        if (previous == null || !STATUS_PUBLISHED.equals(previous.getStatus())) {
            return null;
        }
        LocalDate carriedDate = today.minusDays(1);
        DutyShift carried = monthShifts(previous).stream()
                .filter(shift -> Integer.valueOf(1).equals(shift.getCrossDay()))
                .filter(shift -> shift.getEndTime() != null && time.isBefore(shift.getEndTime()))
                .filter(shift -> cellGroupId(previous, carriedDate, shift.getShiftId()) != null)
                .findFirst().orElse(null);
        return carried == null ? null : buildShiftContext(previous, carriedDate, carried);
    }

    @Override
    public DutyShiftContextVO shiftContext(LocalDate dutyDate, Long shiftId) {
        DutyShiftContextVO vo = new DutyShiftContextVO();
        vo.setReviewRequired(reviewRequired(currentOrgId()));
        DutySchedule schedule = monthSchedule(currentOrgId(), YearMonth.from(dutyDate));
        if (schedule == null) {
            vo.setHint("交接单所在月份没有排班，无法按排班带出接班人");
            return vo;
        }
        DutyShift current = monthShifts(schedule).stream()
                .filter(shift -> Objects.equals(shift.getShiftId(), shiftId)).findFirst().orElse(null);
        if (current == null) {
            vo.setHint("交接单班次不在当月排班中，无法按排班带出接班人");
            return vo;
        }
        return buildShiftContext(schedule, dutyDate, current);
    }

    /** 机构是否要求交接主管审核，默认关闭。 */
    private boolean reviewRequired(Long orgId) {
        return Integer.valueOf(1).equals(dutyConfigService.getAttendanceRule(orgId).getHandoverReviewRequired());
    }

    /**
     * 填充交出班次与下一班次的班组值班长；下一班次日历日可能落入下月，下月排班未发布时视为未排班。
     *
     * @param schedule 交出班次所在月度排班
     * @param dutyDate 交出班次值班日期
     * @param current  交出班次
     * @return 班次上下文
     */
    private DutyShiftContextVO buildShiftContext(DutySchedule schedule, LocalDate dutyDate, DutyShift current) {
        List<DutyShift> shifts = monthShifts(schedule);
        int index = 0;
        for (int i = 0; i < shifts.size(); i++) {
            if (Objects.equals(shifts.get(i).getShiftId(), current.getShiftId())) {
                index = i;
                break;
            }
        }
        DutyShift next = shifts.get(DutyShiftSequence.nextIndex(shifts.size(), index));
        LocalDate nextDutyDate = DutyShiftSequence.nextDutyDate(dutyDate, current, next);

        DutyShiftContextVO vo = new DutyShiftContextVO();
        // 审核开关由本方法统一填充，任何调用方都不会漏
        vo.setReviewRequired(reviewRequired(schedule.getOrgId()));
        vo.setReady(true);
        vo.setShiftId(current.getShiftId());
        vo.setShiftName(current.getShiftName());
        vo.setShiftTime(shiftTime(current));
        vo.setDutyDate(dutyDate);
        vo.setNextShiftId(next.getShiftId());
        vo.setNextShiftName(next.getShiftName());
        vo.setNextShiftTime(shiftTime(next));
        vo.setNextDutyDate(nextDutyDate);

        Long leaderId = groupLeaderId(cellGroupId(schedule, dutyDate, current.getShiftId()));
        vo.setLeaderId(leaderId);
        Long nextGroupId = cellGroupId(schedule, nextDutyDate, next.getShiftId());
        Long nextLeaderId = groupLeaderId(nextGroupId);
        if (nextLeaderId == null) {
            vo.setNextHint(nextGroupId == null ? "下一班次尚未安排班组" : "下一班次班组未设置组长");
        }
        vo.setNextLeaderId(nextLeaderId);

        List<Long> nameIds = Stream.of(leaderId, nextLeaderId).filter(Objects::nonNull).toList();
        if (!nameIds.isEmpty()) {
            Map<Long, String> names = userMapper.selectBatchIds(nameIds).stream()
                    .collect(HashMap::new, (map, user) -> map.put(user.getUserId(), user.getNickName()), HashMap::putAll);
            vo.setLeaderName(names.get(leaderId));
            vo.setNextLeaderName(names.get(nextLeaderId));
        }
        return vo;
    }

    /** 排班单元格对应的班组ID；跨月时要求目标月份排班已发布。 */
    private Long cellGroupId(DutySchedule schedule, LocalDate dutyDate, Long shiftId) {
        DutySchedule target = schedule;
        if (!YearMonth.from(dutyDate).toString().equals(schedule.getScheduleMonth())) {
            target = monthSchedule(schedule.getOrgId(), YearMonth.from(dutyDate));
            if (target == null || !STATUS_PUBLISHED.equals(target.getStatus())) {
                return null;
            }
        }
        DutyScheduleCell cell = scheduleCellMapper.selectOne(new LambdaQueryWrapper<DutyScheduleCell>()
                .eq(DutyScheduleCell::getScheduleId, target.getScheduleId())
                .eq(DutyScheduleCell::getDutyDate, dutyDate)
                .eq(DutyScheduleCell::getShiftId, shiftId)
                .last("LIMIT 1"));
        return cell == null ? null : cell.getGroupId();
    }

    private Long groupLeaderId(Long groupId) {
        if (groupId == null) {
            return null;
        }
        DutyGroup group = groupMapper.selectById(groupId);
        return group == null ? null : group.getLeaderId();
    }

    private DutySchedule monthSchedule(Long orgId, YearMonth month) {
        return scheduleMapper.selectOne(new LambdaQueryWrapper<DutySchedule>()
                .eq(DutySchedule::getOrgId, orgId)
                .eq(DutySchedule::getScheduleMonth, month.toString())
                .last("LIMIT 1"));
    }

    /** 月度排班中实际存在的班次，按排班顺序。 */
    private List<DutyShift> monthShifts(DutySchedule schedule) {
        List<Long> shiftIds = scheduleShiftIds(schedule);
        if (shiftIds.isEmpty()) {
            return List.of();
        }
        Map<Long, DutyShift> shiftMap = shiftMapper.selectBatchIds(shiftIds).stream()
                .collect(Collectors.toMap(DutyShift::getShiftId, Function.identity()));
        return shiftIds.stream().map(shiftMap::get).filter(Objects::nonNull).toList();
    }

    private boolean covers(DutyShift shift, LocalTime time) {
        if (shift.getStartTime() == null || shift.getEndTime() == null) {
            return false;
        }
        if (Integer.valueOf(1).equals(shift.getCrossDay())) {
            return !time.isBefore(shift.getStartTime()) || time.isBefore(shift.getEndTime());
        }
        return !time.isBefore(shift.getStartTime()) && time.isBefore(shift.getEndTime());
    }

    private String shiftTime(DutyShift shift) {
        DateTimeFormatter format = DateTimeFormatter.ofPattern("HH:mm");
        return shift.getStartTime().format(format) + "-" + shift.getEndTime().format(format);
    }

    private List<DutyShift> activeShifts(Long orgId) {
        return shiftMapper.selectList(new LambdaQueryWrapper<DutyShift>()
                .eq(DutyShift::getOrgId, orgId)
                .eq(DutyShift::getStatus, 1)
                .orderByAsc(DutyShift::getSortOrder)
                .orderByAsc(DutyShift::getStartTime)
                .orderByAsc(DutyShift::getShiftId));
    }

    /** 保留已删除班次的引用，不能把缺失班次当成已覆盖。 */
    private List<Long> scheduleShiftIds(DutySchedule schedule) {
        List<DutyScheduleShift> relations = scheduleShiftMapper.selectList(
                new LambdaQueryWrapper<DutyScheduleShift>()
                        .eq(DutyScheduleShift::getScheduleId, schedule.getScheduleId())
                        .orderByAsc(DutyScheduleShift::getSortOrder));
        if (relations.isEmpty()) {
            return activeShifts(schedule.getOrgId()).stream().map(DutyShift::getShiftId).toList();
        }
        return relations.stream().map(DutyScheduleShift::getShiftId).toList();
    }

    private List<DutyShift> resolveShifts(Long orgId, List<Long> shiftIds) {
        if (shiftIds == null || shiftIds.isEmpty()) {
            throw new ServiceException("请选择本月参与班次");
        }
        Map<Long, DutyShift> shiftMap = activeShifts(orgId).stream()
                .collect(Collectors.toMap(DutyShift::getShiftId, Function.identity()));
        List<DutyShift> result = new ArrayList<>();
        for (Long shiftId : shiftIds) {
            DutyShift shift = shiftMap.get(shiftId);
            if (shift == null) {
                throw new ServiceException("班次不存在、已停用或不属于当前机构");
            }
            if (!result.contains(shift)) {
                result.add(shift);
            }
        }
        return result;
    }

    private List<DutyLeaderCandidateVO> candidateUsers(Long orgId) {
        return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getOrgId, orgId)
                        .eq(SysUser::getStatus, 1)
                        .orderByAsc(SysUser::getUserId))
                .stream().map(user -> {
                    DutyLeaderCandidateVO vo = new DutyLeaderCandidateVO();
                    vo.setUserId(user.getUserId());
                    vo.setUsername(user.getUsername());
                    vo.setNickName(user.getNickName());
                    return vo;
                }).collect(Collectors.toList());
    }

    private void validateGroupUsers(Long orgId, Long leaderId, List<Long> memberIds) {
        Set<Long> ids = memberIds.stream().filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (leaderId != null) {
            ids.add(leaderId);
        }
        if (ids.isEmpty()) {
            return;
        }
        List<SysUser> users = userMapper.selectBatchIds(ids);
        if (users.size() != ids.size() || users.stream().anyMatch(user ->
                !Integer.valueOf(1).equals(user.getStatus())
                        || !Objects.equals(orgId, user.getOrgId()))) {
            throw new ServiceException("班组人员必须是当前机构的启用用户");
        }
    }

    private List<DutyGroup> groups(Long orgId, boolean activeOnly) {
        List<DutyGroup> groups = groupMapper.selectList(new LambdaQueryWrapper<DutyGroup>()
                .eq(DutyGroup::getOrgId, orgId)
                .eq(activeOnly, DutyGroup::getStatus, 1)
                .orderByAsc(DutyGroup::getSortOrder)
                .orderByAsc(DutyGroup::getGroupId));
        if (groups.isEmpty()) {
            return groups;
        }
        List<Long> groupIds = groups.stream().map(DutyGroup::getGroupId).collect(Collectors.toList());
        List<DutyGroupMember> members = groupMemberMapper.selectList(
                new LambdaQueryWrapper<DutyGroupMember>()
                        .in(DutyGroupMember::getGroupId, groupIds)
                        .orderByAsc(DutyGroupMember::getSortOrder)
                        .orderByAsc(DutyGroupMember::getUserId));
        Set<Long> userIds = members.stream().map(DutyGroupMember::getUserId).collect(Collectors.toSet());
        groups.stream().map(DutyGroup::getLeaderId).filter(Objects::nonNull).forEach(userIds::add);
        Map<Long, String> userNameMap = userIds.isEmpty()
                ? new HashMap<>()
                : userMapper.selectBatchIds(userIds).stream()
                .filter(user -> Objects.equals(orgId, user.getOrgId()) && user.getNickName() != null)
                .collect(Collectors.toMap(SysUser::getUserId, SysUser::getNickName));
        Map<Long, List<DutyGroupMember>> memberMap = members.stream()
                .collect(Collectors.groupingBy(DutyGroupMember::getGroupId));
        groups.forEach(group -> {
            List<DutyGroupMember> groupMembers = memberMap.getOrDefault(group.getGroupId(), List.of());
            group.setMemberIds(groupMembers.stream().map(DutyGroupMember::getUserId).collect(Collectors.toList()));
            group.setMemberNames(group.getMemberIds().stream()
                    .map(userNameMap::get).filter(Objects::nonNull).collect(Collectors.toList()));
            group.setLeaderName(group.getLeaderId() == null ? null : userNameMap.get(group.getLeaderId()));
        });
        return groups;
    }

    private List<DutyGroup> resolveGroups(Long orgId, List<Long> groupIds) {
        List<Long> ids = groupIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) {
            throw new ServiceException("参与班组不能为空");
        }
        Map<Long, DutyGroup> groupMap = groups(orgId, true).stream()
                .collect(Collectors.toMap(DutyGroup::getGroupId, Function.identity()));
        List<DutyGroup> result = new ArrayList<>();
        for (Long id : groupIds) {
            DutyGroup group = groupMap.get(id);
            if (group == null) {
                throw new ServiceException("班组不存在、已停用或不属于当前机构");
            }
            if (!result.contains(group)) {
                result.add(group);
            }
        }
        return result;
    }

    private DutyGroup getGroup(Long groupId, Long orgId) {
        DutyGroup group = groupId == null ? null : groupMapper.selectById(groupId);
        if (group == null || !Objects.equals(orgId, group.getOrgId())) {
            throw new ServiceException("班组不存在或不属于当前机构");
        }
        return group;
    }

    private DutyShift getShift(Long shiftId, Long orgId) {
        DutyShift shift = shiftId == null ? null : shiftMapper.selectById(shiftId);
        if (shift == null || !Objects.equals(orgId, shift.getOrgId())) {
            throw new ServiceException("班次不存在或不属于当前机构");
        }
        return shift;
    }

    private DutySchedule getSchedule(Long orgId, Long scheduleId) {
        DutySchedule schedule = scheduleId == null ? null : scheduleMapper.selectById(scheduleId);
        if (schedule == null || !Objects.equals(orgId, schedule.getOrgId())) {
            throw new ServiceException("排班不存在或不属于当前机构");
        }
        return schedule;
    }

    private void validateMonth(String month) {
        try {
            YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw new ServiceException("排班月份格式应为 yyyy-MM");
        }
    }

    private Long writableOrgLock() {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
        Long orgId = currentOrgId();
        if (orgMapper.lockDutyConfiguration(orgId) == null) throw new AccessDeniedException("当前机构不存在");
        return orgId;
    }

    private Long currentOrgId() {
        return SecurityUtils.getCurrentOrgId()
                .orElseThrow(() -> new AccessDeniedException("当前机构信息缺失"));
    }
}
