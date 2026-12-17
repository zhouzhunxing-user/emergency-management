package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.entity.DutyGroupMember;
import com.jtzn.emergency.duty.entity.DutySchedule;
import com.jtzn.emergency.duty.entity.DutyScheduleCell;
import com.jtzn.emergency.duty.entity.DutyScheduleLog;
import com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot;
import com.jtzn.emergency.duty.entity.DutyScheduleShift;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.entity.DutySpecialDate;
import com.jtzn.emergency.duty.mapper.DutyAttendanceApplicationMapper;
import com.jtzn.emergency.duty.mapper.DutyGroupMapper;
import com.jtzn.emergency.duty.mapper.DutyGroupMemberMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleCellMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleLogMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleMemberSnapshotMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleShiftMapper;
import com.jtzn.emergency.duty.mapper.DutyShiftMapper;
import com.jtzn.emergency.duty.mapper.DutySpecialDateMapper;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyGroupLeaderRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyGroupRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleAdjustRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleCellRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleGenerateRequest;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyLeaderCandidateVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyMyScheduleVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleCellVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleIssueVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleLedgerVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleLogVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleMetaVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutySchedulePreviewVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleSuggestVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyShiftContextVO;
import com.jtzn.emergency.duty.service.DutyConfigService;
import com.jtzn.emergency.duty.service.DutyNoticeService;
import com.jtzn.emergency.duty.service.DutyScheduleService;
import com.jtzn.emergency.duty.support.DutyGenerateConfig;
import com.jtzn.emergency.duty.support.DutyTime;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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

    private final BizScope bizScope;
    private final DutyGroupMapper groupMapper;
    private final DutyGroupMemberMapper groupMemberMapper;
    private final DutyScheduleMapper scheduleMapper;
    private final DutyScheduleCellMapper scheduleCellMapper;
    private final DutyScheduleShiftMapper scheduleShiftMapper;
    private final DutyShiftMapper shiftMapper;
    private final DutyScheduleMemberSnapshotMapper snapshotMapper;
    private final DutyScheduleLogMapper scheduleLogMapper;
    private final DutySpecialDateMapper specialDateMapper;
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;
    private final DutyAttendanceApplicationMapper applicationMapper;
    private final DutyConfigService dutyConfigService;
    private final DutyNoticeService noticeService;
    private final NamedParameterJdbcTemplate jdbc;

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
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        YearMonth yearMonth = YearMonth.parse(month);
        if (yearMonth.isBefore(YearMonth.from(today))) {
            throw new ServiceException("历史月份排班已归档，不能重新生成");
        }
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
        Set<Long> preservedShiftIds = new HashSet<>();
        Map<LocalDate, List<DutyScheduleGenerator.GeneratedCell>> preserved = new LinkedHashMap<>();
        boolean currentMonth = yearMonth.equals(YearMonth.from(today));
        if (schedule == null) {
            jdbc.update("DELETE FROM emg_duty_schedule WHERE org_id = :orgId AND schedule_month = :month AND deleted = 1",
                    new MapSqlParameterSource("orgId", orgId).addValue("month", month));
            schedule = new DutySchedule();
            schedule.setOrgId(orgId);
            schedule.setScheduleMonth(month);
            schedule.setStatus(STATUS_DRAFT);
            schedule.setVersion(1);
            schedule.setChangeCount(0);
            scheduleMapper.insert(schedule);
        } else {
            // 当月重生成保留已过去日期的排班，只覆写今天及未来。
            List<DutyScheduleCell> existing = scheduleCellMapper.selectList(
                    new LambdaQueryWrapper<DutyScheduleCell>()
                            .eq(DutyScheduleCell::getScheduleId, schedule.getScheduleId()));
            existing.stream().filter(cell -> currentMonth && cell.getDutyDate().isBefore(today))
                    .forEach(cell -> {
                        preservedShiftIds.add(cell.getShiftId());
                        preserved.computeIfAbsent(cell.getDutyDate(), key -> new ArrayList<>())
                                .add(new DutyScheduleGenerator.GeneratedCell(cell.getDutyDate(),
                                        cell.getShiftId(), cell.getGroupId()));
                    });
            if (currentMonth) {
                scheduleCellMapper.delete(new LambdaQueryWrapper<DutyScheduleCell>()
                        .eq(DutyScheduleCell::getScheduleId, schedule.getScheduleId())
                        .ge(DutyScheduleCell::getDutyDate, today));
            } else {
                scheduleCellMapper.delete(new LambdaQueryWrapper<DutyScheduleCell>()
                        .eq(DutyScheduleCell::getScheduleId, schedule.getScheduleId()));
            }
            scheduleShiftMapper.delete(new LambdaQueryWrapper<DutyScheduleShift>()
                    .eq(DutyScheduleShift::getScheduleId, schedule.getScheduleId()));
        }

        Set<Long> newShiftIds = shifts.stream().map(DutyShift::getShiftId).collect(Collectors.toCollection(LinkedHashSet::new));
        if (!newShiftIds.containsAll(preservedShiftIds)) {
            throw new ServiceException("本月已有历史排班，重新生成不能减少已使用的班次");
        }

        for (int i = 0; i < shifts.size(); i++) {
            DutyScheduleShift scheduleShift = new DutyScheduleShift();
            scheduleShift.setScheduleId(schedule.getScheduleId());
            scheduleShift.setShiftId(shifts.get(i).getShiftId());
            scheduleShift.setSortOrder(i);
            scheduleShiftMapper.insert(scheduleShift);
        }
        // 保留历史班次并集（正常情况下已被新班次包含，这里防止历史列丢失）。
        int order = shifts.size();
        for (Long shiftId : preservedShiftIds) {
            if (newShiftIds.contains(shiftId)) continue;
            DutyScheduleShift scheduleShift = new DutyScheduleShift();
            scheduleShift.setScheduleId(schedule.getScheduleId());
            scheduleShift.setShiftId(shiftId);
            scheduleShift.setSortOrder(order++);
            scheduleShiftMapper.insert(scheduleShift);
        }

        int daysPerTurn = request.getDaysPerTurn() == null ? 1 : request.getDaysPerTurn();
        String direction = request.getDirection() == null ? "FORWARD" : request.getDirection();
        int initialTurnOffset = request.getInitialTurnOffset() == null ? 0 : request.getInitialTurnOffset();
        // 轮转相位按班次物理起止时间计算，展示顺序不参与运算。
        List<DutyScheduleGenerator.GeneratedCell> generated = DutyScheduleGenerator.generateCells(
                yearMonth, shifts, selectedGroups, daysPerTurn, direction,
                startGroup.getGroupId(), startShift.getShiftId(), initialTurnOffset, preserved);
        for (DutyScheduleGenerator.GeneratedCell item : generated) {
            if (preserved.containsKey(item.dutyDate())) {
                continue;
            }
            DutyScheduleCell cell = new DutyScheduleCell();
            cell.setScheduleId(schedule.getScheduleId());
            cell.setDutyDate(item.dutyDate());
            cell.setShiftId(item.shiftId());
            cell.setGroupId(item.groupId());
            scheduleCellMapper.insert(cell);
        }
        DutyGenerateConfig config = new DutyGenerateConfig();
        config.setTemplate(request.getTemplate());
        config.setShiftIds(shifts.stream().map(DutyShift::getShiftId).collect(Collectors.toList()));
        config.setGroupIds(selectedGroups.stream().map(DutyGroup::getGroupId).collect(Collectors.toList()));
        config.setDaysPerTurn(daysPerTurn);
        config.setDirection(direction);
        config.setInitialTurnOffset(initialTurnOffset);
        config.setStartGroupId(startGroup.getGroupId());
        config.setStartShiftId(startShift.getShiftId());
        config.setStartDay(DutyScheduleGenerator.resolveBaseDay(yearMonth, preserved));
        schedule.setGenerateConfig(config.toJson());
        scheduleMapper.updateById(schedule);
        recordLog(schedule, "GENERATE", null, null, null, null, null, null, null, null, null,
                "生成月度排班草稿");
        log.info("生成月度排班：orgId={}，month={}，groups={}，daysPerTurn={}，direction={}，offset={}",
                orgId, month, selectedGroups.size(), daysPerTurn, direction, initialTurnOffset);
        return buildVO(schedule);
    }

    @Override
    public DutyScheduleSuggestVO suggestGenerate(String month) {
        validateMonth(month);
        Long orgId = currentOrgId();
        YearMonth target = YearMonth.parse(month);
        YearMonth previousMonth = target.minusMonths(1);
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        DutyScheduleSuggestVO vo = new DutyScheduleSuggestVO();
        vo.setPreviousMonth(previousMonth.toString());
        DutySchedule targetSchedule = monthSchedule(orgId, target);
        vo.setExistingDraft(targetSchedule != null && STATUS_DRAFT.equals(targetSchedule.getStatus()));
        vo.setLockedPastDays(lockedPastDays(targetSchedule, target, today));
        List<DutyShift> active = activeShifts(orgId);
        List<DutyGroup> activeGroups = groups(orgId, true);
        // 当月已有草稿且存在已锁定历史日期时，优先从昨日（最后锁定日）平滑续接今日及以后，避免接缝处连轴转。
        if (vo.isExistingDraft() && vo.getLockedPastDays() > 0 && target.equals(YearMonth.from(today))) {
            if (applyMidMonthContinuation(vo, targetSchedule, target, today, activeGroups)) {
                return vo;
            }
        }
        DutySchedule previous = monthSchedule(orgId, previousMonth);
        if (previous == null) {
            applyRecommendedTemplate(vo, active, activeGroups);
            return vo;
        }
        List<DutyShift> previousShifts = monthShifts(previous).stream()
                .filter(shift -> Integer.valueOf(1).equals(shift.getStatus()) && shift.getStartTime() != null
                        && shift.getEndTime() != null)
                .collect(Collectors.toList());
        List<DutyScheduleCell> previousCells = loadCells(previous);
        Set<Long> usedGroupIds = previousCells.stream().map(DutyScheduleCell::getGroupId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        DutyGenerateConfig config = DutyGenerateConfig.fromJson(previous.getGenerateConfig());
        List<DutyGroup> orderedGroups = orderedPreviousGroups(activeGroups, config, usedGroupIds);
        if (previousShifts.isEmpty() || orderedGroups.size() < previousShifts.size()) {
            applyRecommendedTemplate(vo, active, activeGroups);
            return vo;
        }
        // 优先按上月保存的完整生成参数按理论相位推算次月 1 日，避免上月末临时调班带偏下月整月轮转。
        if (config != null && config.getStartGroupId() != null && config.getStartShiftId() != null
                && config.getDaysPerTurn() != null
                && previousShifts.stream().anyMatch(s -> Objects.equals(s.getShiftId(), config.getStartShiftId()))
                && orderedGroups.stream().anyMatch(g -> Objects.equals(g.getGroupId(), config.getStartGroupId()))) {
            int daysPerTurn = config.getDaysPerTurn();
            String direction = resolveInheritedDirection(config, orderedGroups.size(), previousShifts.size());
            int prevOffset = config.getInitialTurnOffset() == null ? 0 : Math.max(0, config.getInitialTurnOffset());
            int offset = 0;
            Long startGroupId = config.getStartGroupId();
            if (daysPerTurn > 0) {
                int anchorDay = config.getStartDay() == null ? 1
                        : Math.min(previousMonth.lengthOfMonth(), Math.max(1, config.getStartDay()));
                int totalDays = (previousMonth.lengthOfMonth() - anchorDay + 1) + (prevOffset % daysPerTurn);
                int turns = totalDays / daysPerTurn;
                offset = totalDays % daysPerTurn;
                int step = "BACKWARD".equals(direction) ? 1 : -1;
                int index = indexOfGroup(orderedGroups, config.getStartGroupId());
                startGroupId = orderedGroups.get(Math.floorMod(index + step * turns, orderedGroups.size())).getGroupId();
            }
            final Long resolvedStartGroupId = startGroupId;
            vo.setInheritedFromPrevious(true);
            vo.setTemplate(config.getTemplate() != null
                    ? config.getTemplate() : templateOf(orderedGroups.size(), previousShifts.size(), daysPerTurn));
            vo.setShiftIds(previousShifts.stream().map(DutyShift::getShiftId).collect(Collectors.toList()));
            vo.setGroupIds(orderedGroups.stream().map(DutyGroup::getGroupId).collect(Collectors.toList()));
            vo.setDaysPerTurn(daysPerTurn);
            vo.setDirection(direction);
            vo.setStartGroupId(resolvedStartGroupId);
            vo.setStartShiftId(config.getStartShiftId());
            vo.setInitialTurnOffset(offset);
            vo.setNote(noteOf(daysPerTurn, orderedGroups.size(), previousShifts.size()));
            String nextGroupName = orderedGroups.stream()
                    .filter(group -> Objects.equals(group.getGroupId(), resolvedStartGroupId))
                    .map(DutyGroup::getGroupName).findFirst().orElse("起始班组");
            String shiftName = previousShifts.stream()
                    .filter(s -> Objects.equals(s.getShiftId(), config.getStartShiftId()))
                    .map(DutyShift::getShiftName).findFirst().orElse("起始班次");
            if (daysPerTurn == 0) {
                vo.setPreviousSummary("已按 " + previousMonth + " 的固定班组延续（" + shiftName + " 仍由" + nextGroupName + "值守）");
            } else if (offset == 0) {
                vo.setPreviousSummary("已按 " + previousMonth + " 理论轮转自动承接（" + target.atDay(1) + " 起由"
                        + nextGroupName + "开启新一轮 " + shiftName + "，不受月末临时调班干扰）");
            } else {
                vo.setPreviousSummary("已按 " + previousMonth + " 理论轮转自动承接（" + target.atDay(1) + " " + shiftName
                        + " 继续由" + nextGroupName + "值守第 " + (offset + 1) + " 天后再换班）");
            }
            return vo;
        }
        Map<LocalDate, Map<Long, Long>> pattern = new LinkedHashMap<>();
        for (DutyScheduleCell cell : previousCells) {
            pattern.computeIfAbsent(cell.getDutyDate(), key -> new LinkedHashMap<>())
                    .put(cell.getShiftId(), cell.getGroupId());
        }
        LocalDate previousEnd = previousMonth.atEndOfMonth();
        Map<Long, Long> endPattern = pattern.getOrDefault(previousEnd, Map.of());
        List<DutyShift> chronoShifts = DutyScheduleGenerator.chronologicalShifts(previousShifts);
        DutyShift anchorShift = chronoShifts.get(0);
        Long anchorGroupId = endPattern.get(anchorShift.getShiftId());
        if (anchorGroupId == null || orderedGroups.stream().noneMatch(group -> Objects.equals(group.getGroupId(), anchorGroupId))) {
            applyRecommendedTemplate(vo, active, activeGroups);
            return vo;
        }
        int tailRun = tailRun(pattern, previousMonth);
        int daysPerTurn = config != null && config.getDaysPerTurn() != null
                ? config.getDaysPerTurn() : inferDaysPerTurn(pattern, previousMonth);
        String direction = resolveInheritedDirection(config, orderedGroups.size(), previousShifts.size());
        int offset = 0;
        Long startGroupId = anchorGroupId;
        if (daysPerTurn > 0 && tailRun >= daysPerTurn) {
            int step = "BACKWARD".equals(direction) ? 1 : -1;
            int index = indexOfGroup(orderedGroups, anchorGroupId);
            startGroupId = orderedGroups.get(Math.floorMod(index + step, orderedGroups.size())).getGroupId();
        } else if (daysPerTurn > 0) {
            offset = tailRun;
        }
        vo.setInheritedFromPrevious(true);
        vo.setTemplate(config != null && config.getTemplate() != null
                ? config.getTemplate() : templateOf(orderedGroups.size(), previousShifts.size(), daysPerTurn));
        vo.setShiftIds(previousShifts.stream().map(DutyShift::getShiftId).collect(Collectors.toList()));
        vo.setGroupIds(orderedGroups.stream().map(DutyGroup::getGroupId).collect(Collectors.toList()));
        vo.setDaysPerTurn(daysPerTurn);
        vo.setDirection(direction);
        vo.setStartGroupId(startGroupId);
        vo.setStartShiftId(anchorShift.getShiftId());
        vo.setInitialTurnOffset(offset);
        vo.setNote(noteOf(daysPerTurn, orderedGroups.size(), previousShifts.size()));
        String anchorGroupName = orderedGroups.stream()
                .filter(group -> Objects.equals(group.getGroupId(), anchorGroupId))
                .map(DutyGroup::getGroupName).findFirst().orElse("原班组");
        String shiftName = anchorShift.getShiftName();
        if (daysPerTurn == 0) {
            vo.setPreviousSummary("已按 " + previousMonth + " 的固定班组延续（" + shiftName + " 仍由" + anchorGroupName + "值守）");
        } else if (tailRun >= daysPerTurn) {
            vo.setPreviousSummary("已自动承接 " + previousMonth + " 月末轮转（" + previousEnd + " " + shiftName
                    + " 已由" + anchorGroupName + "值满 " + tailRun + " 天，" + target.atDay(1) + " 起换下一轮）");
        } else {
            vo.setPreviousSummary("已自动承接 " + previousMonth + " 月末轮转（" + previousEnd + " " + shiftName
                    + " 为" + anchorGroupName + "第 " + tailRun + " 天，" + target.atDay(1)
                    + " 将继续第 " + (tailRun + 1) + " 天后再换班）");
        }
        return vo;
    }

    /** 当月已有锁定历史日期时，按最后锁定日（昨日）推算今日起的无缝衔接参数。 */
    private boolean applyMidMonthContinuation(DutyScheduleSuggestVO vo, DutySchedule targetSchedule,
            YearMonth target, LocalDate today, List<DutyGroup> activeGroups) {
        List<DutyShift> currentShifts = monthShifts(targetSchedule).stream()
                .filter(shift -> Integer.valueOf(1).equals(shift.getStatus()) && shift.getStartTime() != null
                        && shift.getEndTime() != null)
                .collect(Collectors.toList());
        List<DutyScheduleCell> pastCells = loadCells(targetSchedule).stream()
                .filter(cell -> cell.getDutyDate().isBefore(today))
                .collect(Collectors.toList());
        if (currentShifts.isEmpty() || pastCells.isEmpty()) {
            return false;
        }
        Set<Long> usedGroupIds = pastCells.stream().map(DutyScheduleCell::getGroupId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        DutyGenerateConfig config = DutyGenerateConfig.fromJson(targetSchedule.getGenerateConfig());
        List<DutyGroup> orderedGroups = orderedPreviousGroups(activeGroups, config, usedGroupIds);
        if (orderedGroups.size() < currentShifts.size()) {
            return false;
        }
        Map<LocalDate, Map<Long, Long>> pattern = new LinkedHashMap<>();
        for (DutyScheduleCell cell : pastCells) {
            pattern.computeIfAbsent(cell.getDutyDate(), key -> new LinkedHashMap<>())
                    .put(cell.getShiftId(), cell.getGroupId());
        }
        LocalDate lastLocked = today.minusDays(1);
        Map<Long, Long> lastPattern = pattern.getOrDefault(lastLocked, Map.of());
        List<DutyShift> chronoShifts = DutyScheduleGenerator.chronologicalShifts(currentShifts);
        DutyShift anchorShift = chronoShifts.get(0);
        Long anchorGroupId = lastPattern.get(anchorShift.getShiftId());
        if (anchorGroupId == null || orderedGroups.stream().noneMatch(g -> Objects.equals(g.getGroupId(), anchorGroupId))) {
            return false;
        }
        int run = 0;
        for (LocalDate d = lastLocked; !d.isBefore(target.atDay(1)); d = d.minusDays(1)) {
            Map<Long, Long> day = pattern.get(d);
            if (day == null || !day.equals(lastPattern)) break;
            run++;
        }
        int daysPerTurn = config != null && config.getDaysPerTurn() != null
                ? config.getDaysPerTurn() : inferDaysPerTurn(pattern, target);
        String direction = resolveInheritedDirection(config, orderedGroups.size(), currentShifts.size());
        int offset = 0;
        Long startGroupId = anchorGroupId;
        if (daysPerTurn > 0 && run >= daysPerTurn) {
            int step = "BACKWARD".equals(direction) ? 1 : -1;
            int index = indexOfGroup(orderedGroups, anchorGroupId);
            startGroupId = orderedGroups.get(Math.floorMod(index + step, orderedGroups.size())).getGroupId();
        } else if (daysPerTurn > 0) {
            offset = run;
        }
        vo.setInheritedFromPrevious(true);
        vo.setTemplate(config != null && config.getTemplate() != null
                ? config.getTemplate() : templateOf(orderedGroups.size(), currentShifts.size(), daysPerTurn));
        vo.setShiftIds(currentShifts.stream().map(DutyShift::getShiftId).collect(Collectors.toList()));
        vo.setGroupIds(orderedGroups.stream().map(DutyGroup::getGroupId).collect(Collectors.toList()));
        vo.setDaysPerTurn(daysPerTurn);
        vo.setDirection(direction);
        vo.setStartGroupId(startGroupId);
        vo.setStartShiftId(anchorShift.getShiftId());
        vo.setInitialTurnOffset(offset);
        vo.setNote(noteOf(daysPerTurn, orderedGroups.size(), currentShifts.size()));
        vo.setPreviousSummary("已自动衔接至 " + lastLocked + " 排班，仅重新生成 " + today + " 及以后日期");
        return true;
    }

    @Override
    public DutySchedulePreviewVO preview(DutyScheduleGenerateRequest request) {
        String month = request.getScheduleMonth();
        validateMonth(month);
        Long orgId = currentOrgId();
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        YearMonth yearMonth = YearMonth.parse(month);
        if (yearMonth.isBefore(YearMonth.from(today))) {
            throw new ServiceException("历史月份排班已归档，不能重新生成");
        }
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
        DutyShift startShift = shifts.stream()
                .filter(shift -> Objects.equals(shift.getShiftId(), request.getStartShiftId()))
                .findFirst()
                .orElseThrow(() -> new ServiceException("起始班次不存在或已停用"));
        DutySchedule existing = monthSchedule(orgId, yearMonth);
        Map<LocalDate, List<DutyScheduleGenerator.GeneratedCell>> preserved = new LinkedHashMap<>();
        if (existing != null && yearMonth.equals(YearMonth.from(today))) {
            loadCells(existing).stream().filter(cell -> cell.getDutyDate().isBefore(today))
                    .forEach(cell -> preserved.computeIfAbsent(cell.getDutyDate(), key -> new ArrayList<>())
                            .add(new DutyScheduleGenerator.GeneratedCell(cell.getDutyDate(),
                                    cell.getShiftId(), cell.getGroupId())));
        }
        int daysPerTurn = request.getDaysPerTurn() == null ? 1 : request.getDaysPerTurn();
        String direction = request.getDirection() == null ? "FORWARD" : request.getDirection();
        int offset = request.getInitialTurnOffset() == null ? 0 : request.getInitialTurnOffset();
        List<DutyScheduleGenerator.GeneratedCell> generated = DutyScheduleGenerator.generateCells(
                yearMonth, shifts, selectedGroups, daysPerTurn, direction,
                startGroup.getGroupId(), startShift.getShiftId(), offset, preserved);
        Map<Long, DutyGroup> groupMap = groups(orgId, false).stream()
                .collect(Collectors.toMap(DutyGroup::getGroupId, Function.identity(), (a, b) -> a));
        List<DutyScheduleCell> cells = generated.stream().map(item -> {
            DutyScheduleCell cell = new DutyScheduleCell();
            cell.setDutyDate(item.dutyDate());
            cell.setShiftId(item.shiftId());
            cell.setGroupId(item.groupId());
            return cell;
        }).collect(Collectors.toList());
        List<Long> shiftIds = shifts.stream().map(DutyShift::getShiftId).collect(Collectors.toList());
        Set<Long> shiftIdSet = new LinkedHashSet<>(shiftIds);
        List<DutyScheduleCell> adjacent = adjacentPublishedCells(orgId, yearMonth);
        adjacent.forEach(cell -> shiftIdSet.add(cell.getShiftId()));
        Map<Long, DutyShift> shiftMap = shiftIdSet.isEmpty() ? Collections.emptyMap()
                : shiftMapper.selectBatchIds(shiftIdSet).stream()
                .filter(row -> Objects.equals(orgId, row.getOrgId()))
                .collect(Collectors.toMap(DutyShift::getShiftId, Function.identity()));
        List<DutyScheduleGenerator.GeneratedCell> adjacentGenerated = adjacent.stream()
                .map(cell -> new DutyScheduleGenerator.GeneratedCell(cell.getDutyDate(),
                        cell.getShiftId(), cell.getGroupId()))
                .collect(Collectors.toList());
        DutyScheduleGenerator.RestEvaluation rest = DutyScheduleGenerator.evaluateRest(
                generated, adjacentGenerated, shiftMap, groupMap);
        DutyScheduleChecks.Result check = checkResult(orgId, yearMonth, shiftIds, cells, groupMap, today);
        Map<LocalDate, String> specialDates = specialDateList(orgId, yearMonth).stream()
                .collect(Collectors.toMap(DutySpecialDate::getSpecialDate, DutySpecialDate::getDateName,
                        (a, b) -> a));
        DutySchedulePreviewVO vo = new DutySchedulePreviewVO();
        vo.setScheduleMonth(month);
        vo.setTotalDays(yearMonth.lengthOfMonth());
        vo.setLockedPastDays(preserved.size());
        vo.setShifts(shifts.stream().map(shift -> {
            DutySchedulePreviewVO.ShiftInfo info = new DutySchedulePreviewVO.ShiftInfo();
            info.setShiftId(shift.getShiftId());
            info.setShiftName(shift.getShiftName());
            info.setShiftTime(shiftTimeSafe(shift));
            info.setSortOrder(shift.getSortOrder());
            return info;
        }).collect(Collectors.toList()));
        Map<LocalDate, List<DutyScheduleGenerator.GeneratedCell>> byDate = generated.stream()
                .collect(Collectors.groupingBy(DutyScheduleGenerator.GeneratedCell::dutyDate,
                        LinkedHashMap::new, Collectors.toList()));
        Map<Long, Map<String, Integer>> groupShiftCounts = new LinkedHashMap<>();
        Map<Long, Integer> groupTotal = new LinkedHashMap<>();
        Map<Long, Integer> groupSpecial = new LinkedHashMap<>();
        List<DutySchedulePreviewVO.DayRow> days = new ArrayList<>();
        for (int day = 1; day <= yearMonth.lengthOfMonth(); day++) {
            LocalDate date = yearMonth.atDay(day);
            DutySchedulePreviewVO.DayRow row = new DutySchedulePreviewVO.DayRow();
            row.setDutyDate(date);
            row.setWeekday(weekday(date));
            row.setSpecialDateName(specialDates.get(date));
            row.setLocked(preserved.containsKey(date));
            List<DutyScheduleGenerator.GeneratedCell> dayCells = byDate.getOrDefault(date, List.of());
            Set<Long> assigned = new HashSet<>();
            for (DutyScheduleGenerator.GeneratedCell item : dayCells) {
                DutyGroup group = groupMap.get(item.groupId());
                DutySchedulePreviewVO.CellRow cell = new DutySchedulePreviewVO.CellRow();
                cell.setShiftId(item.shiftId());
                cell.setGroupId(item.groupId());
                cell.setGroupName(group == null ? null : group.getGroupName());
                cell.setLeaderName(group == null ? null : group.getLeaderName());
                cell.setMemberCount(group == null || group.getMemberIds() == null ? 0 : group.getMemberIds().size());
                row.getCells().add(cell);
                assigned.add(item.groupId());
                groupTotal.merge(item.groupId(), 1, Integer::sum);
                DutyShift shift = shiftMap.get(item.shiftId());
                String shiftName = shift == null ? "未知班次" : shift.getShiftName();
                groupShiftCounts.computeIfAbsent(item.groupId(), key -> new LinkedHashMap<>())
                        .merge(shiftName, 1, Integer::sum);
                if (specialDates.containsKey(date)) {
                    groupSpecial.merge(item.groupId(), 1, Integer::sum);
                }
            }
            row.setRestGroupNames(selectedGroups.stream()
                    .filter(group -> !assigned.contains(group.getGroupId()))
                    .map(DutyGroup::getGroupName).collect(Collectors.toList()));
            days.add(row);
        }
        vo.setDays(days);
        vo.setGroupStats(selectedGroups.stream().map(group -> {
            DutySchedulePreviewVO.GroupStatRow stat = new DutySchedulePreviewVO.GroupStatRow();
            stat.setGroupId(group.getGroupId());
            stat.setGroupName(group.getGroupName());
            stat.setLeaderName(group.getLeaderName());
            int total = groupTotal.getOrDefault(group.getGroupId(), 0);
            stat.setTotalShifts(total);
            stat.setShiftCounts(new LinkedHashMap<>(
                    groupShiftCounts.getOrDefault(group.getGroupId(), new LinkedHashMap<>())));
            stat.setRestDays(Math.max(0, vo.getTotalDays() - total));
            stat.setSpecialDateDays(groupSpecial.getOrDefault(group.getGroupId(), 0));
            return stat;
        }).collect(Collectors.toList()));
        vo.setMinRestHours(rest.minRestHours());
        vo.setZeroRestCount(rest.zeroRestCount());
        vo.setShortRestCount(rest.shortRestCount());
        long blockers = check.issues().stream().filter(issue -> "BLOCKER".equals(issue.getLevel())).count();
        vo.setBlockerCount((int) blockers);
        vo.setWarningCount(check.issues().size() - (int) blockers);
        vo.setIssues(check.issues().stream().limit(10).collect(Collectors.toList()));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyScheduleVO updateCell(DutyScheduleCellRequest request) {
        Long orgId = writableOrgLock();
        DutySchedule schedule = getSchedule(orgId, request.getScheduleId());
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        if (request.getDutyDate() != null && request.getDutyDate().isBefore(today)) {
            throw new ServiceException("已过去的日期排班已锁定，不能修改");
        }
        if (STATUS_PUBLISHED.equals(schedule.getStatus())) {
            throw new ServiceException("已发布排班不能直接调整，请先撤回草稿");
        }
        DutyGroup group = getGroup(request.getGroupId(), schedule.getOrgId());
        DutyShift shift = getShift(request.getShiftId(), schedule.getOrgId());
        if (request.getDutyDate() != null && request.getDutyDate().equals(today)
                && !shiftEndDateTime(today, shift).isAfter(LocalDateTime.now(BUSINESS_ZONE))) {
            throw new ServiceException("该班次已结束，不能再修改或调班");
        }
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
            DutyShift duplicateShift = getShift(duplicateCell.getShiftId(), schedule.getOrgId());
            if (!shiftEndDateTime(request.getDutyDate(), duplicateShift).isAfter(LocalDateTime.now(BUSINESS_ZONE))) {
                throw new ServiceException("被互换班次已结束，不能通过互换改写历史排班");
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
    public DutyScheduleVO adjust(Long scheduleId, DutyScheduleAdjustRequest request) {
        Long orgId = writableOrgLock();
        DutySchedule schedule = getSchedule(orgId, scheduleId);
        if (!STATUS_PUBLISHED.equals(schedule.getStatus())) {
            throw new ServiceException("草稿排班请直接编辑单元格，无需临时调班");
        }
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        if (request.getDutyDate().isBefore(today)) {
            throw new ServiceException("已过去的日期排班已锁定，不能调班");
        }
        YearMonth month = YearMonth.parse(schedule.getScheduleMonth());
        if (!YearMonth.from(request.getDutyDate()).equals(month)) {
            throw new ServiceException("调班日期不在当前排班月份");
        }
        DutyShift shift = getShift(request.getShiftId(), orgId);
        if (!Integer.valueOf(1).equals(shift.getStatus())) {
            throw new ServiceException("仅可调整启用的班次");
        }
        if (request.getDutyDate().equals(today)
                && !shiftEndDateTime(today, shift).isAfter(LocalDateTime.now(BUSINESS_ZONE))) {
            throw new ServiceException("该班次已结束，不能再修改或调班");
        }
        List<Long> shiftIds = scheduleShiftIds(schedule);
        if (!shiftIds.contains(shift.getShiftId())) {
            throw new ServiceException("该班次不在本月排班范围内");
        }
        DutyGroup group = getGroup(request.getGroupId(), orgId);
        if (!Integer.valueOf(1).equals(group.getStatus()) || group.getLeaderId() == null) {
            throw new ServiceException("目标班组必须是启用且已设置组长的班组");
        }
        List<DutyScheduleCell> cells = loadCells(schedule);
        DutyScheduleCell cell = cells.stream()
                .filter(item -> item.getDutyDate().equals(request.getDutyDate())
                        && Objects.equals(item.getShiftId(), shift.getShiftId()))
                .findFirst().orElse(null);
        if (cell != null && Objects.equals(cell.getGroupId(), group.getGroupId())) {
            throw new ServiceException("新班组与当前班组相同，无需调班");
        }
        DutyScheduleCell duplicateCell = cells.stream()
                .filter(item -> item.getDutyDate().equals(request.getDutyDate())
                        && !Objects.equals(item.getShiftId(), shift.getShiftId())
                        && Objects.equals(item.getGroupId(), group.getGroupId()))
                .findFirst().orElse(null);
        Long beforeGroupId = cell == null ? null : cell.getGroupId();
        DutyGroup beforeGroup = beforeGroupId == null ? null : groups(orgId, false).stream()
                .filter(item -> Objects.equals(item.getGroupId(), beforeGroupId)).findFirst().orElse(null);
        Long swappedShiftId = null;
        String swappedShiftName = null;
        if (duplicateCell != null) {
            if (cell == null) {
                throw new ServiceException("目标班组当日已在其他班次，当前班次为空，无法调班");
            }
            DutyShift duplicateShift = getShift(duplicateCell.getShiftId(), orgId);
            if (!shiftEndDateTime(request.getDutyDate(), duplicateShift).isAfter(LocalDateTime.now(BUSINESS_ZONE))) {
                throw new ServiceException("被互换班次已结束，不能通过互换改写历史排班");
            }
            swappedShiftId = duplicateCell.getShiftId();
            swappedShiftName = duplicateShift.getShiftName();
            duplicateCell.setGroupId(beforeGroupId);
        }
        if (cell == null) {
            cell = new DutyScheduleCell();
            cell.setScheduleId(schedule.getScheduleId());
            cell.setDutyDate(request.getDutyDate());
            cell.setShiftId(shift.getShiftId());
            cell.setGroupId(group.getGroupId());
            cells.add(cell);
        } else {
            cell.setGroupId(group.getGroupId());
        }

        Map<Long, DutyGroup> groupMap = groups(orgId, false).stream()
                .collect(Collectors.toMap(DutyGroup::getGroupId, Function.identity()));
        Map<Long, DutyGroup> checkGroupMap = overlaySnapshots(groupMap, snapshots(schedule));
        DutyScheduleChecks.Result check = checkResult(orgId, month, shiftIds, cells, checkGroupMap, today);
        // 只拦截本次调班影响范围内、与当天直接相关的阻塞项，避免其他日期已有问题导致无法逐天修复
        LocalDate adjustDate = request.getDutyDate();
        Set<LocalDate> affectedDates = Set.of(adjustDate, adjustDate.minusDays(1), adjustDate.plusDays(1));
        List<DutyScheduleIssueVO> blockers = check.issues().stream()
                .filter(issue -> "BLOCKER".equals(issue.getLevel()))
                .filter(issue -> issue.getDutyDate() == null
                        || affectedDates.contains(issue.getDutyDate())
                        || (issue.getRelatedDutyDate() != null && affectedDates.contains(issue.getRelatedDutyDate())))
                .filter(issue -> issue.getDutyDate() == null
                        || adjustDate.equals(issue.getDutyDate())
                        || adjustDate.equals(issue.getRelatedDutyDate()))
                .toList();
        if (!blockers.isEmpty()) {
            DutyScheduleIssueVO first = blockers.get(0);
            throw new ServiceException(first.getTitle() + "：" + first.getDetail());
        }

        if (cell.getCellId() == null) {
            scheduleCellMapper.insert(cell);
        } else {
            scheduleCellMapper.updateById(cell);
        }
        if (duplicateCell != null) {
            scheduleCellMapper.updateById(duplicateCell);
        }
        ensureSnapshotForGroup(schedule, group.getGroupId(), groupMap.get(group.getGroupId()));
        if (beforeGroupId != null) {
            ensureSnapshotForGroup(schedule, beforeGroupId, groupMap.get(beforeGroupId));
        }
        schedule.setVersion((schedule.getVersion() == null ? 0 : schedule.getVersion()) + 1);
        schedule.setChangeCount((schedule.getChangeCount() == null ? 0 : schedule.getChangeCount()) + 1);
        scheduleMapper.updateById(schedule);
        recordLog(schedule, "ADJUST", request.getDutyDate(), shift.getShiftId(), shift.getShiftName(),
                beforeGroupId, beforeGroup == null ? null : beforeGroup.getGroupName(),
                group.getGroupId(), group.getGroupName(), swappedShiftId, swappedShiftName,
                request.getReason());
        notifyAdjusted(schedule, request, shift, beforeGroup, group, swappedShiftName);
        log.info("临时调班：orgId={}，scheduleId={}，date={}，shift={}，{} -> {}",
                orgId, scheduleId, request.getDutyDate(), shift.getShiftName(),
                beforeGroup == null ? "空" : beforeGroup.getGroupName(), group.getGroupName());
        return buildVO(schedule);
    }

    @Override
    public List<DutyScheduleLogVO> logs(Long scheduleId) {
        DutySchedule schedule = getSchedule(currentOrgId(), scheduleId);
        return scheduleLogMapper.selectList(new LambdaQueryWrapper<DutyScheduleLog>()
                        .eq(DutyScheduleLog::getScheduleId, schedule.getScheduleId())
                        .orderByDesc(DutyScheduleLog::getLogId))
                .stream().map(this::toLogVO).toList();
    }

    @Override
    public DutyScheduleLedgerVO ledger(Integer year, String status, Long groupId, Long userId) {
        Long orgId = currentOrgId();
        int queryYear = year == null ? LocalDate.now(BUSINESS_ZONE).getYear() : year;
        List<DutySchedule> schedules = scheduleMapper.selectList(new LambdaQueryWrapper<DutySchedule>()
                .eq(DutySchedule::getOrgId, orgId)
                .likeRight(DutySchedule::getScheduleMonth, queryYear + "-")
                .eq(status != null && !status.isBlank(), DutySchedule::getStatus, status)
                .orderByDesc(DutySchedule::getScheduleMonth));
        DutyScheduleLedgerVO result = new DutyScheduleLedgerVO();
        result.setYear(queryYear);
        DutyScheduleLedgerVO.Summary summary = new DutyScheduleLedgerVO.Summary();
        List<DutyScheduleLedgerVO.MonthRow> months = new ArrayList<>();
        Map<Long, DutyScheduleLedgerVO.GroupStatRow> groupStats = new LinkedHashMap<>();
        Map<Long, DutyGroup> allGroups = groups(orgId, false).stream()
                .collect(Collectors.toMap(DutyGroup::getGroupId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        int totalChanges = 0;
        int totalSlots = 0;
        // F-04：只保留通过筛选的已发布月份，供班组公平性与特殊日期统计复用，避免 N×M 次查库
        List<LedgerMonth> counted = new ArrayList<>();
        for (DutySchedule schedule : schedules) {
            List<DutyScheduleCell> cells = loadCells(schedule);
            List<DutyShift> shifts = monthShifts(schedule);
            Map<Long, String> shiftNames = shifts.stream()
                    .collect(Collectors.toMap(DutyShift::getShiftId, DutyShift::getShiftName, (a, b) -> a));
            Map<Long, List<DutyScheduleMemberSnapshot>> snapshots = snapshots(schedule);
            int assigned = cells.size();
            int required = YearMonth.parse(schedule.getScheduleMonth()).lengthOfMonth() * shifts.size();
            int filteredSlots = (int) cells.stream()
                    .filter(cell -> matchesLedgerFilter(cell.getGroupId(), groupId, userId, snapshots, allGroups))
                    .count();
            if ((groupId != null || userId != null) && filteredSlots == 0) {
                continue;
            }
            DutyScheduleLedgerVO.MonthRow row = new DutyScheduleLedgerVO.MonthRow();
            row.setScheduleId(schedule.getScheduleId());
            row.setScheduleMonth(schedule.getScheduleMonth());
            row.setStatus(schedule.getStatus());
            row.setVersion(schedule.getVersion());
            row.setPublishByName(userName(schedule.getPublishBy()));
            row.setPublishTime(schedule.getPublishTime());
            row.setChangeCount(schedule.getChangeCount() == null ? 0 : schedule.getChangeCount());
            row.setRequiredSlots(required);
            row.setAssignedSlots(assigned);
            row.setCoveragePercent(required == 0 ? 0 : Math.round(assigned * 100f / required));
            row.setShiftNames(shifts.stream().map(DutyShift::getShiftName).toList());
            row.setGroupCount(cells.stream().map(DutyScheduleCell::getGroupId).distinct().toList().size());
            row.setMyOrFilteredSlots(filteredSlots);
            row.setHandoverConfirmedCount(handoverConfirmedCount(orgId, schedule.getScheduleMonth()));
            row.setAttendanceNormalRate(attendanceNormalRate(orgId, schedule.getScheduleMonth()));
            months.add(row);
            totalChanges += row.getChangeCount();
            totalSlots += (groupId != null || userId != null) ? filteredSlots : assigned;
            if (STATUS_PUBLISHED.equals(schedule.getStatus())) {
                counted.add(new LedgerMonth(schedule, cells, shiftNames, snapshots));
            }
        }
        summary.setTotalMonths(months.size());
        summary.setPublishedMonths((int) months.stream().filter(row -> STATUS_PUBLISHED.equals(row.getStatus())).count());
        summary.setDraftMonths((int) months.stream().filter(row -> STATUS_DRAFT.equals(row.getStatus())).count());
        summary.setTotalChanges(totalChanges);
        summary.setTotalDutySlots(totalSlots);
        result.setSummary(summary);
        result.setMonths(months);
        // 特殊日期值班天数与轮休天数仅按通过筛选的已发布月份计算。
        Set<LocalDate> specialDates = new HashSet<>();
        for (LedgerMonth month : counted) {
            specialDates.addAll(specialDateList(orgId, YearMonth.parse(month.schedule().getScheduleMonth())).stream()
                    .map(DutySpecialDate::getSpecialDate).toList());
        }
        int publishedDays = counted.stream()
                .mapToInt(month -> YearMonth.parse(month.schedule().getScheduleMonth()).lengthOfMonth()).sum();
        for (LedgerMonth month : counted) {
            for (DutyScheduleCell cell : month.cells()) {
                if (!matchesLedgerFilter(cell.getGroupId(), groupId, userId, month.snapshots(), allGroups)) continue;
                DutyGroup group = allGroups.get(cell.getGroupId());
                if (group == null) continue;
                DutyScheduleLedgerVO.GroupStatRow stat = groupStats.computeIfAbsent(group.getGroupId(), id -> {
                    DutyScheduleLedgerVO.GroupStatRow item = new DutyScheduleLedgerVO.GroupStatRow();
                    item.setGroupId(id);
                    item.setGroupName(group.getGroupName());
                    item.setLeaderName(group.getLeaderName());
                    item.setShiftCounts(new LinkedHashMap<>());
                    return item;
                });
                stat.setTotalDays(stat.getTotalDays() + 1);
                String shiftName = month.shiftNames().getOrDefault(cell.getShiftId(), "未知班次");
                stat.getShiftCounts().merge(shiftName, 1, Integer::sum);
                if (specialDates.contains(cell.getDutyDate())) {
                    stat.setSpecialDateDays(stat.getSpecialDateDays() + 1);
                }
            }
        }
        for (DutyScheduleLedgerVO.GroupStatRow stat : groupStats.values()) {
            stat.setRestDays(Math.max(0, publishedDays - stat.getTotalDays()));
        }
        result.setGroupStats(new ArrayList<>(groupStats.values()));
        return result;
    }

    /**
     * F-04：台账筛选判定——传 {@code groupId} 时只命中该班组，
     * 传 {@code userId} 时优先按发布快照中的历史名单匹配，快照缺失再回退当前班组配置。
     */
    private boolean matchesLedgerFilter(Long cellGroupId, Long groupId, Long userId,
            Map<Long, List<DutyScheduleMemberSnapshot>> snapshots, Map<Long, DutyGroup> groupMap) {
        if (groupId != null && !Objects.equals(cellGroupId, groupId)) return false;
        if (userId == null) return true;
        List<DutyScheduleMemberSnapshot> members = snapshots.get(cellGroupId);
        if (members != null && !members.isEmpty()) {
            return members.stream().anyMatch(member -> Objects.equals(member.getUserId(), userId));
        }
        DutyGroup group = groupMap.get(cellGroupId);
        return group != null && (Objects.equals(group.getLeaderId(), userId)
                || (group.getMemberIds() != null && group.getMemberIds().contains(userId)));
    }

    /** 台账统计上下文：已发布且通过筛选的月份，复用单元格与快照避免重复查库。 */
    private record LedgerMonth(DutySchedule schedule, List<DutyScheduleCell> cells,
                               Map<Long, String> shiftNames,
                               Map<Long, List<DutyScheduleMemberSnapshot>> snapshots) { }

    @Override
    public DutyMyScheduleVO my(String month) {
        Long orgId = currentOrgId();
        Long userId = SecurityUtils.getCurrentUserId().orElseThrow(() -> new AccessDeniedException("未获取到当前用户"));
        String queryMonth = month == null || month.isBlank() ? YearMonth.now(BUSINESS_ZONE).toString() : month;
        validateMonth(queryMonth);
        DutyMyScheduleVO result = new DutyMyScheduleVO();
        result.setScheduleMonth(queryMonth);
        DutySchedule schedule = monthSchedule(orgId, YearMonth.parse(queryMonth));
        if (schedule == null || !STATUS_PUBLISHED.equals(schedule.getStatus())) {
            result.setPublished(false);
            result.setItems(List.of());
            result.setShiftCounts(Map.of());
            return result;
        }
        result.setPublished(true);
        result.setVersion(schedule.getVersion());
        result.setPublishTime(schedule.getPublishTime());
        Map<Long, List<DutyScheduleMemberSnapshot>> snapshots = snapshots(schedule);
        Set<Long> groupIds = new HashSet<>();
        Map<Long, Boolean> leaderMap = new HashMap<>();
        snapshots.forEach((groupId, members) -> members.stream()
                .filter(member -> Objects.equals(member.getUserId(), userId))
                .findFirst().ifPresent(member -> {
                    groupIds.add(groupId);
                    leaderMap.put(groupId, Integer.valueOf(1).equals(member.getIsLeader()));
                }));
        if (snapshots.isEmpty()) {
            for (DutyGroup group : groups(orgId, false)) {
                if (Objects.equals(group.getLeaderId(), userId)
                        || (group.getMemberIds() != null && group.getMemberIds().contains(userId))) {
                    groupIds.add(group.getGroupId());
                    leaderMap.put(group.getGroupId(), Objects.equals(group.getLeaderId(), userId));
                }
            }
        }
        Map<Long, DutyGroup> orgGroupMap = groupMap(orgId);
        List<DutyShift> shifts = monthShifts(schedule);
        Map<Long, DutyShift> shiftMap = shifts.stream()
                .collect(Collectors.toMap(DutyShift::getShiftId, Function.identity()));
        Map<LocalDate, String> specialDates = specialDateList(orgId, YearMonth.parse(queryMonth)).stream()
                .collect(Collectors.toMap(DutySpecialDate::getSpecialDate, DutySpecialDate::getDateName, (a, b) -> a));
        List<DutyAttendanceApplication> leaves = applicationMapper.selectList(
                new LambdaQueryWrapper<DutyAttendanceApplication>()
                        .eq(DutyAttendanceApplication::getOrgId, orgId)
                        .eq(DutyAttendanceApplication::getApplicantId, userId)
                        .eq(DutyAttendanceApplication::getApplicationType, "LEAVE")
                        .eq(DutyAttendanceApplication::getStatus, "APPROVED"));
        List<DutyMyScheduleVO.MyShiftItem> items = new ArrayList<>();
        Map<String, Integer> shiftCounts = new LinkedHashMap<>();
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        for (DutyScheduleCell cell : loadCells(schedule)) {
            if (!groupIds.contains(cell.getGroupId())) continue;
            DutyShift shift = shiftMap.get(cell.getShiftId());
            if (shift == null) continue;
            DutyGroup group = orgGroupMap.get(cell.getGroupId());
            List<DutyScheduleMemberSnapshot> members = snapshots.get(cell.getGroupId());
            List<String> teammates = new ArrayList<>();
            if (members != null && !members.isEmpty()) {
                teammates.addAll(members.stream()
                        .filter(member -> !Objects.equals(member.getUserId(), userId))
                        .map(DutyScheduleMemberSnapshot::getNickName).toList());
            } else if (group != null) {
                teammates.addAll(group.getMemberNames().stream()
                        .filter(name -> !Objects.equals(name, userName(userId))).toList());
            }
            DutyMyScheduleVO.MyShiftItem item = new DutyMyScheduleVO.MyShiftItem();
            item.setDutyDate(cell.getDutyDate());
            item.setWeekday(weekday(cell.getDutyDate()));
            item.setShiftId(shift.getShiftId());
            item.setShiftName(shift.getShiftName());
            item.setShiftTime(shiftTime(shift));
            item.setGroupId(cell.getGroupId());
            item.setGroupName(members != null && !members.isEmpty() ? members.get(0).getGroupName()
                    : group == null ? null : group.getGroupName());
            item.setLeader(Boolean.TRUE.equals(leaderMap.get(cell.getGroupId())));
            item.setTeammates(teammates);
            item.setSpecialDateName(specialDates.get(cell.getDutyDate()));
            DutyAttendanceApplication leave = leaves.stream().filter(row ->
                            overlaps(cell.getDutyDate(), shift, row)).findFirst().orElse(null);
            item.setOnLeave(leave != null);
            item.setLeavePeriod(leave == null ? null : timeText(leave.getStartTime()) + "~" + timeText(leave.getEndTime()));
            items.add(item);
            shiftCounts.merge(shift.getShiftName(), 1, Integer::sum);
        }
        items.sort(Comparator.comparing(DutyMyScheduleVO.MyShiftItem::getDutyDate)
                .thenComparing(item -> shiftMap.get(item.getShiftId()).getStartTime()));
        result.setItems(items);
        result.setTotalShifts(items.size());
        result.setShiftCounts(shiftCounts);
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        result.setUpcomingCount((int) items.stream()
                .filter(item -> !item.isOnLeave())
                .filter(item -> !item.getDutyDate().isBefore(today))
                .filter(item -> {
                    if (item.getDutyDate().isAfter(today)) {
                        return true;
                    }
                    DutyShift shift = shiftMap.get(item.getShiftId());
                    return shift == null || shiftEndDateTime(item.getDutyDate(), shift).isAfter(now);
                })
                .count());
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publish(Long scheduleId) {
        Long orgId = writableOrgLock();
        DutySchedule schedule = getSchedule(orgId, scheduleId);
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        if (YearMonth.parse(schedule.getScheduleMonth()).isBefore(YearMonth.from(today))) {
            throw new ServiceException("历史月份排班已归档，不能发布");
        }
        if (STATUS_PUBLISHED.equals(schedule.getStatus())) return;
        DutyScheduleVO vo = buildVO(schedule);
        // 历史日期已经过去，重发时不再用它拦发布
        long blockers = vo.getIssues().stream()
                .filter(issue -> "BLOCKER".equals(issue.getLevel()))
                .filter(issue -> issue.getDutyDate() == null || !issue.getDutyDate().isBefore(today))
                .count();
        if (blockers > 0) {
            throw new ServiceException("排班仍有 " + blockers + " 个阻塞问题，不能发布");
        }
        schedule.setStatus(STATUS_PUBLISHED);
        // F-03：首次发布固定为 v1，撤回后重发才在既有版本上递增
        boolean firstPublish = schedule.getPublishTime() == null;
        schedule.setVersion(firstPublish ? 1 : (schedule.getVersion() == null ? 1 : schedule.getVersion()) + 1);
        schedule.setPublishBy(currentUserId());
        schedule.setPublishTime(LocalDateTime.now(BUSINESS_ZONE));
        scheduleMapper.updateById(schedule);
        List<DutyScheduleCell> cells = loadCells(schedule);
        Map<Long, DutyGroup> groupMap = groups(orgId, false).stream()
                .collect(Collectors.toMap(DutyGroup::getGroupId, Function.identity()));
        refreshMemberSnapshot(schedule, cells, groupMap);
        recordLog(schedule, "PUBLISH", null, null, null, null, null, null, null, null, null, "发布月度排班");
        notifyPublished(schedule);
        log.info("发布排班：orgId={}，scheduleId={}，version={}", schedule.getOrgId(), scheduleId, schedule.getVersion());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdraw(Long scheduleId) {
        Long orgId = writableOrgLock();
        DutySchedule schedule = getSchedule(orgId, scheduleId);
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        YearMonth scheduleMonth = YearMonth.parse(schedule.getScheduleMonth());
        YearMonth currentMonth = YearMonth.from(today);
        if (!scheduleMonth.isAfter(currentMonth)) {
            if (scheduleMonth.isBefore(currentMonth)) {
                throw new ServiceException("历史月份排班已归档锁定，不能撤回");
            }
            throw new ServiceException("本月排班已进入执行期，不可撤回草稿；如需调整后续班次请使用临时调班");
        }
        schedule.setStatus(STATUS_DRAFT);
        scheduleMapper.updateById(schedule);
        recordLog(schedule, "WITHDRAW", null, null, null, null, null, null, null, null, null, "撤回月度排班");
        log.info("撤回排班：orgId={}，scheduleId={}", schedule.getOrgId(), scheduleId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long scheduleId) {
        Long orgId = writableOrgLock();
        DutySchedule schedule = getSchedule(orgId, scheduleId);
        if (STATUS_PUBLISHED.equals(schedule.getStatus())) {
            throw new ServiceException("已发布排班不能删除，请先撤回草稿");
        }
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        YearMonth scheduleMonth = YearMonth.parse(schedule.getScheduleMonth());
        if (scheduleMonth.isBefore(YearMonth.from(today))) {
            throw new ServiceException("历史月份排班已归档，不能删除");
        }
        if (lockedPastDays(schedule, scheduleMonth, today) > 0) {
            throw new ServiceException("本月已含历史锁定排班，不能整月删除");
        }
        scheduleCellMapper.delete(new LambdaQueryWrapper<DutyScheduleCell>()
                .eq(DutyScheduleCell::getScheduleId, schedule.getScheduleId()));
        scheduleShiftMapper.delete(new LambdaQueryWrapper<DutyScheduleShift>()
                .eq(DutyScheduleShift::getScheduleId, schedule.getScheduleId()));
        snapshotMapper.delete(new LambdaQueryWrapper<DutyScheduleMemberSnapshot>()
                .eq(DutyScheduleMemberSnapshot::getScheduleId, schedule.getScheduleId()));
        recordLog(schedule, "DELETE", null, null, null, null, null, null, null, null, null, "删除月度排班草稿");
        jdbc.update("DELETE FROM emg_duty_schedule WHERE schedule_id = :id",
                new MapSqlParameterSource("id", schedule.getScheduleId()));
        log.info("删除排班草稿：orgId={}，scheduleId={}，month={}", orgId, scheduleId, schedule.getScheduleMonth());
    }

    private DutyScheduleVO buildVO(DutySchedule schedule) {
        Long orgId = schedule.getOrgId();
        List<Long> requiredShiftIds = scheduleShiftIds(schedule);
        List<DutyGroup> groups = groups(orgId, false);
        Map<Long, DutyGroup> groupMap = groups.stream()
                .collect(Collectors.toMap(DutyGroup::getGroupId, Function.identity()));
        List<DutyScheduleCell> cells = loadCells(schedule);
        Map<Long, List<DutyScheduleMemberSnapshot>> snapshots = snapshots(schedule);

        DutyScheduleVO vo = new DutyScheduleVO();
        vo.setScheduleId(schedule.getScheduleId());
        vo.setScheduleMonth(schedule.getScheduleMonth());
        vo.setStatus(schedule.getStatus());
        vo.setPublished(STATUS_PUBLISHED.equals(schedule.getStatus()));
        vo.setVersion(schedule.getVersion());
        vo.setPublishBy(schedule.getPublishBy());
        vo.setPublishByName(userName(schedule.getPublishBy()));
        vo.setPublishTime(schedule.getPublishTime());
        vo.setChangeCount(schedule.getChangeCount());
        vo.setShiftIds(requiredShiftIds);
        // 直接下发扬班次快照：停用备勤后，历史已发布排班仍能按快照渲染完整列
        vo.setShifts(monthShifts(schedule));
        YearMonth month = YearMonth.parse(schedule.getScheduleMonth());
        vo.setSpecialDates(specialDateList(orgId, month));
        int required = month.lengthOfMonth() * requiredShiftIds.size();
        var requiredIds = new HashSet<>(requiredShiftIds);
        int assigned = (int) cells.stream().filter(cell -> requiredIds.contains(cell.getShiftId())
                && month.equals(YearMonth.from(cell.getDutyDate()))).count();
        vo.setRequiredSlots(required);
        vo.setAssignedSlots(assigned);
        vo.setCoveragePercent(required == 0 ? 0 : Math.round(assigned * 100f / required));
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Map<Long, DutyGroup> checkGroupMap = vo.isPublished() && !snapshots.isEmpty()
                ? overlaySnapshots(groupMap, snapshots) : groupMap;
        DutyScheduleChecks.Result check = checkResult(orgId, month, requiredShiftIds, cells, checkGroupMap, today);
        vo.setCells(cells.stream().map(cell -> {
            DutyScheduleCellVO cellVO = new DutyScheduleCellVO();
            cellVO.setDutyDate(cell.getDutyDate());
            cellVO.setShiftId(cell.getShiftId());
            cellVO.setGroupId(cell.getGroupId());
            DutyGroup group = groupMap.get(cell.getGroupId());
            List<DutyScheduleMemberSnapshot> members = snapshots.get(cell.getGroupId());
            if (members != null && !members.isEmpty()) {
                cellVO.setGroupName(members.get(0).getGroupName());
                cellVO.setLeaderName(members.stream().filter(member -> Integer.valueOf(1).equals(member.getIsLeader()))
                        .map(DutyScheduleMemberSnapshot::getNickName).findFirst().orElse(null));
                cellVO.setMemberCount(members.size());
                cellVO.setMemberNames(members.stream().map(DutyScheduleMemberSnapshot::getNickName).toList());
            } else {
                cellVO.setGroupName(group == null ? null : group.getGroupName());
                cellVO.setLeaderName(group == null ? null : group.getLeaderName());
                cellVO.setMemberCount(group == null || group.getMemberIds() == null ? 0 : group.getMemberIds().size());
                cellVO.setMemberNames(group == null || group.getMemberNames() == null ? List.of() : group.getMemberNames());
            }
            DutyScheduleChecks.CellLeaveInfo leave = check.cellLeaves().get(cell.getDutyDate() + ":" + cell.getShiftId());
            if (leave != null) {
                cellVO.setLeaveCount(leave.leaveCount());
                cellVO.setLeaveNotes(leave.leaveNotes());
                if (members == null || members.isEmpty()) {
                    cellVO.setMemberCount(leave.memberCount());
                    cellVO.setMemberNames(leave.memberNames());
                }
            } else {
                cellVO.setLeaveCount(0);
                cellVO.setLeaveNotes(List.of());
            }
            return cellVO;
        }).collect(Collectors.toList()));
        List<DutyScheduleIssueVO> issues = check.issues();
        if (vo.isPublished()) {
            // 已发布排班保留今日及未来的运行期风险（请假预警与运行期阻塞），历史与草稿期阻断项不再展示
            Set<String> runtimeBlockerCodes = Set.of(
                    "LEAVE_EMPTY_GROUP", "INVALID_GROUP", "INVALID_MEMBERS", "TIME_OVERLAP", "GROUP_DUPLICATE");
            issues = issues.stream()
                    .filter(issue -> issue.getDutyDate() == null || !issue.getDutyDate().isBefore(today))
                    .filter(issue -> "WARNING".equals(issue.getLevel())
                            || runtimeBlockerCodes.contains(issue.getCode()))
                    .toList();
        }
        vo.setIssues(issues);
        return vo;
    }

    /** 读取邻月已发布的边界班次和与值守时段有关的本级请假，不暴露申请事由。 */
    private DutyScheduleChecks.Result checkResult(Long orgId, YearMonth month, List<Long> shiftIds,
            List<DutyScheduleCell> cells, Map<Long, DutyGroup> groups, LocalDate today) {
        List<DutySchedule> neighbors = scheduleMapper.selectList(new LambdaQueryWrapper<DutySchedule>()
                .eq(DutySchedule::getOrgId, orgId).eq(DutySchedule::getStatus, STATUS_PUBLISHED)
                .in(DutySchedule::getScheduleMonth, month.minusMonths(1).toString(), month.plusMonths(1).toString()));
        LocalDate start = month.atDay(1);
        LocalDate next = month.plusMonths(1).atDay(1);
        List<DutyScheduleCell> adjacent = neighbors.isEmpty() ? List.of() : scheduleCellMapper.selectList(
                new LambdaQueryWrapper<DutyScheduleCell>()
                        .in(DutyScheduleCell::getScheduleId, neighbors.stream().map(DutySchedule::getScheduleId).toList())
                        .in(DutyScheduleCell::getDutyDate, start.minusDays(1), next));
        Map<Long, Map<Long, DutyGroup>> adjacentGroupsBySchedule = new LinkedHashMap<>();
        for (DutySchedule neighbor : neighbors) {
            Map<Long, List<DutyScheduleMemberSnapshot>> neighborSnapshots = snapshots(neighbor);
            adjacentGroupsBySchedule.put(neighbor.getScheduleId(),
                    neighborSnapshots.isEmpty() ? groups : overlaySnapshots(groups, neighborSnapshots));
        }
        Set<Long> ids = new HashSet<>(shiftIds);
        adjacent.forEach(row -> ids.add(row.getShiftId()));
        Map<Long, DutyShift> shiftMap = ids.isEmpty() ? Collections.emptyMap() : shiftMapper.selectBatchIds(ids).stream()
                .filter(row -> Objects.equals(orgId, row.getOrgId()))
                .collect(Collectors.toMap(DutyShift::getShiftId, Function.identity()));
        Set<Long> personIds = new HashSet<>();
        for (DutyScheduleCell cell : cells) {
            DutyGroup group = groups.get(cell.getGroupId());
            if (group == null) continue;
            if (group.getMemberIds() != null) personIds.addAll(group.getMemberIds());
            if (group.getLeaderId() != null) personIds.add(group.getLeaderId());
        }
        Map<Long, SysUser> users = personIds.isEmpty() ? Collections.emptyMap() : userMapper.selectBatchIds(personIds).stream()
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
        return DutyScheduleChecks.analyze(month, shiftIds, shiftMap, cells, adjacent, groups,
                adjacentGroupsBySchedule, users, leave, today);
    }

    /** 用已发布排班的人员快照覆盖班组成员视图，确保展示与校验口径一致。 */
    private Map<Long, DutyGroup> overlaySnapshots(Map<Long, DutyGroup> baseGroups,
            Map<Long, List<DutyScheduleMemberSnapshot>> snapshots) {
        if (snapshots == null || snapshots.isEmpty()) {
            return baseGroups;
        }
        Map<Long, DutyGroup> result = new LinkedHashMap<>(baseGroups);
        snapshots.forEach((groupId, members) -> {
            if (members == null || members.isEmpty()) return;
            DutyGroup base = baseGroups.get(groupId);
            DutyGroup copy = new DutyGroup();
            copy.setGroupId(groupId);
            copy.setOrgId(base != null ? base.getOrgId() : members.get(0).getOrgId());
            copy.setGroupName(members.get(0).getGroupName());
            copy.setStatus(base != null ? base.getStatus() : 1);
            copy.setSortOrder(base != null ? base.getSortOrder() : 0);
            copy.setLeaderId(members.stream().filter(m -> Integer.valueOf(1).equals(m.getIsLeader()))
                    .map(DutyScheduleMemberSnapshot::getUserId).findFirst().orElse(null));
            copy.setLeaderName(members.stream().filter(m -> Integer.valueOf(1).equals(m.getIsLeader()))
                    .map(DutyScheduleMemberSnapshot::getNickName).findFirst().orElse(null));
            copy.setMemberIds(members.stream().map(DutyScheduleMemberSnapshot::getUserId).collect(Collectors.toList()));
            copy.setMemberNames(members.stream().map(DutyScheduleMemberSnapshot::getNickName).collect(Collectors.toList()));
            result.put(groupId, copy);
        });
        return result;
    }

    private List<DutyScheduleCell> loadCells(DutySchedule schedule) {
        return scheduleCellMapper.selectList(new LambdaQueryWrapper<DutyScheduleCell>()
                .eq(DutyScheduleCell::getScheduleId, schedule.getScheduleId())
                .orderByAsc(DutyScheduleCell::getDutyDate)
                .orderByAsc(DutyScheduleCell::getShiftId));
    }

    private Map<Long, List<DutyScheduleMemberSnapshot>> snapshots(DutySchedule schedule) {
        if (!STATUS_PUBLISHED.equals(schedule.getStatus())) {
            return Map.of();
        }
        List<DutyScheduleMemberSnapshot> rows = snapshotMapper.selectList(
                new LambdaQueryWrapper<DutyScheduleMemberSnapshot>()
                        .eq(DutyScheduleMemberSnapshot::getScheduleId, schedule.getScheduleId())
                        .orderByAsc(DutyScheduleMemberSnapshot::getGroupId)
                        .orderByDesc(DutyScheduleMemberSnapshot::getIsLeader)
                        .orderByAsc(DutyScheduleMemberSnapshot::getSortOrder)
                        .orderByAsc(DutyScheduleMemberSnapshot::getUserId));
        return rows.stream().collect(Collectors.groupingBy(DutyScheduleMemberSnapshot::getGroupId,
                LinkedHashMap::new, Collectors.toList()));
    }

    private List<DutySpecialDate> specialDateList(Long orgId, YearMonth month) {
        return specialDateMapper.selectList(new LambdaQueryWrapper<DutySpecialDate>()
                .eq(DutySpecialDate::getOrgId, orgId)
                .eq(DutySpecialDate::getStatus, 1)
                .between(DutySpecialDate::getSpecialDate, month.atDay(1), month.atEndOfMonth())
                .orderByAsc(DutySpecialDate::getSpecialDate));
    }

    private Map<Long, DutyGroup> groupMap(Long orgId) {
        return groups(orgId, false).stream()
                .collect(Collectors.toMap(DutyGroup::getGroupId, Function.identity(), (a, b) -> a));
    }

    private String userName(Long userId) {
        if (userId == null) return null;
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : user.getNickName();
    }

    private Long currentUserId() {
        return SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("未获取到当前用户"));
    }

    private void recordLog(DutySchedule schedule, String action, LocalDate dutyDate, Long shiftId,
            String shiftName, Long beforeGroupId, String beforeGroupName, Long afterGroupId,
            String afterGroupName, Long swappedShiftId, String swappedShiftName, String reason) {
        DutyScheduleLog row = new DutyScheduleLog();
        row.setScheduleId(schedule.getScheduleId());
        row.setOrgId(schedule.getOrgId());
        row.setScheduleMonth(schedule.getScheduleMonth());
        row.setAction(action);
        row.setVersion(schedule.getVersion() == null ? 1 : schedule.getVersion());
        row.setDutyDate(dutyDate);
        row.setShiftId(shiftId);
        row.setShiftName(shiftName);
        row.setBeforeGroupId(beforeGroupId);
        row.setBeforeGroupName(beforeGroupName);
        row.setAfterGroupId(afterGroupId);
        row.setAfterGroupName(afterGroupName);
        row.setSwappedShiftId(swappedShiftId);
        row.setSwappedShiftName(swappedShiftName);
        row.setReason(reason);
        row.setOperatorId(currentUserId());
        row.setOperatorName(userName(currentUserId()));
        row.setOccurredAt(LocalDateTime.now(BUSINESS_ZONE));
        scheduleLogMapper.insert(row);
    }

    private DutyScheduleLogVO toLogVO(DutyScheduleLog row) {
        DutyScheduleLogVO vo = new DutyScheduleLogVO();
        vo.setLogId(row.getLogId());
        vo.setScheduleId(row.getScheduleId());
        vo.setScheduleMonth(row.getScheduleMonth());
        vo.setAction(row.getAction());
        vo.setVersion(row.getVersion());
        vo.setDutyDate(row.getDutyDate());
        vo.setShiftId(row.getShiftId());
        vo.setShiftName(row.getShiftName());
        vo.setBeforeGroupId(row.getBeforeGroupId());
        vo.setBeforeGroupName(row.getBeforeGroupName());
        vo.setAfterGroupId(row.getAfterGroupId());
        vo.setAfterGroupName(row.getAfterGroupName());
        vo.setSwappedShiftId(row.getSwappedShiftId());
        vo.setSwappedShiftName(row.getSwappedShiftName());
        vo.setReason(row.getReason());
        vo.setOperatorId(row.getOperatorId());
        vo.setOperatorName(row.getOperatorName());
        vo.setOccurredAt(row.getOccurredAt());
        return vo;
    }

    /** 发布时固化本月所有使用班组的人员快照。 */
    private void refreshMemberSnapshot(DutySchedule schedule, List<DutyScheduleCell> cells,
            Map<Long, DutyGroup> groupMap) {
        snapshotMapper.delete(new LambdaQueryWrapper<DutyScheduleMemberSnapshot>()
                .eq(DutyScheduleMemberSnapshot::getScheduleId, schedule.getScheduleId()));
        cells.stream().map(DutyScheduleCell::getGroupId).distinct()
                .forEach(groupId -> insertSnapshotRows(schedule, groupId, groupMap.get(groupId)));
    }

    /** 临时调班只补目标班组快照，不覆盖已过去班组的历史快照。 */
    private void ensureSnapshotForGroup(DutySchedule schedule, Long groupId, DutyGroup group) {
        if (groupId == null || group == null) return;
        long count = snapshotMapper.selectCount(new LambdaQueryWrapper<DutyScheduleMemberSnapshot>()
                .eq(DutyScheduleMemberSnapshot::getScheduleId, schedule.getScheduleId())
                .eq(DutyScheduleMemberSnapshot::getGroupId, groupId));
        if (count == 0) {
            insertSnapshotRows(schedule, groupId, group);
        }
    }

    private void insertSnapshotRows(DutySchedule schedule, Long groupId, DutyGroup group) {
        if (group == null) return;
        LinkedHashMap<Long, Boolean> members = new LinkedHashMap<>();
        if (group.getMemberIds() != null) {
            group.getMemberIds().forEach(id -> members.put(id, Objects.equals(id, group.getLeaderId())));
        }
        if (group.getLeaderId() != null) {
            members.put(group.getLeaderId(), true);
        }
        int sort = 0;
        for (Map.Entry<Long, Boolean> entry : members.entrySet()) {
            SysUser user = userMapper.selectById(entry.getKey());
            if (user == null) continue;
            DutyScheduleMemberSnapshot snapshot = new DutyScheduleMemberSnapshot();
            snapshot.setScheduleId(schedule.getScheduleId());
            snapshot.setOrgId(schedule.getOrgId());
            snapshot.setGroupId(groupId);
            snapshot.setGroupName(group.getGroupName());
            snapshot.setUserId(user.getUserId());
            snapshot.setNickName(user.getNickName());
            snapshot.setIsLeader(entry.getValue() ? 1 : 0);
            snapshot.setSortOrder(sort++);
            snapshotMapper.insert(snapshot);
        }
    }

    private void notifyPublished(DutySchedule schedule) {
        try {
            List<Long> userIds = snapshotMapper.selectList(new LambdaQueryWrapper<DutyScheduleMemberSnapshot>()
                            .eq(DutyScheduleMemberSnapshot::getScheduleId, schedule.getScheduleId()))
                    .stream().map(DutyScheduleMemberSnapshot::getUserId).distinct().toList();
            if (userIds.isEmpty()) {
                return;
            }
            List<String> shiftNames = monthShifts(schedule).stream().map(DutyShift::getShiftName).toList();
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("SCHEDULE_PUBLISHED")
                    .orgId(schedule.getOrgId())
                    .bizType("DUTY_SCHEDULE")
                    .bizId(schedule.getScheduleId())
                    .bizPath("/duty/schedule?month=" + schedule.getScheduleMonth() + "&tab=my")
                    .title(schedule.getScheduleMonth() + " 值班排班已发布（v" + schedule.getVersion() + "）")
                    .content("本月排班已正式生效，共 " + String.join("、", shiftNames)
                            + "，请前往值班安排查看您的个人值班日期。")
                    .dedupKey("schedule:publish:" + schedule.getScheduleId() + ":v" + schedule.getVersion())
                    .receiverIds(new ArrayList<>(userIds))
                    .build());
        } catch (RuntimeException ex) {
            log.warn("排班发布通知发送失败：scheduleId={}", schedule.getScheduleId(), ex);
        }
    }

    private void notifyAdjusted(DutySchedule schedule, DutyScheduleAdjustRequest request, DutyShift shift,
            DutyGroup beforeGroup, DutyGroup afterGroup, String swappedShiftName) {
        try {
            Set<Long> userIds = new LinkedHashSet<>();
            for (Long groupId : Stream.of(beforeGroup == null ? null : beforeGroup.getGroupId(),
                    afterGroup == null ? null : afterGroup.getGroupId()).filter(Objects::nonNull).toList()) {
                List<DutyScheduleMemberSnapshot> rows = snapshotMapper.selectList(
                        new LambdaQueryWrapper<DutyScheduleMemberSnapshot>()
                                .eq(DutyScheduleMemberSnapshot::getScheduleId, schedule.getScheduleId())
                                .eq(DutyScheduleMemberSnapshot::getGroupId, groupId));
                if (rows.isEmpty()) {
                    DutyGroup group = groupMap(schedule.getOrgId()).get(groupId);
                    if (group != null && group.getMemberIds() != null) userIds.addAll(group.getMemberIds());
                    if (group != null && group.getLeaderId() != null) userIds.add(group.getLeaderId());
                } else {
                    rows.forEach(row -> userIds.add(row.getUserId()));
                }
            }
            if (userIds.isEmpty()) return;
            String content = "原班组：" + (beforeGroup == null ? "空" : beforeGroup.getGroupName())
                    + " → 新班组：" + (afterGroup == null ? "空" : afterGroup.getGroupName())
                    + (swappedShiftName == null ? "" : "（与" + swappedShiftName + "互换）")
                    + "；原因：" + request.getReason();
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("SCHEDULE_ADJUSTED")
                    .orgId(schedule.getOrgId())
                    .bizType("DUTY_SCHEDULE")
                    .bizId(schedule.getScheduleId())
                    .bizPath("/duty/schedule?month=" + schedule.getScheduleMonth())
                    .title(request.getDutyDate() + " " + shift.getShiftName() + "临时调班通知")
                    .content(content)
                    .dedupKey("schedule:adjust:" + schedule.getScheduleId() + ":v" + schedule.getVersion())
                    .receiverIds(new ArrayList<>(userIds))
                    .build());
        } catch (RuntimeException ex) {
            log.warn("排班调班通知发送失败：scheduleId={}", schedule.getScheduleId(), ex);
        }
    }

    private long handoverConfirmedCount(Long orgId, String month) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM emg_duty_handover WHERE org_id=:orgId AND deleted=0"
                        + " AND handover_status='CONFIRMED' AND DATE_FORMAT(handover_date,'%Y-%m')=:month",
                new MapSqlParameterSource("orgId", orgId).addValue("month", month), Long.class);
        return count == null ? 0 : count;
    }

    /**
     * F-04：与 {@code DutyAttendanceServiceImpl.assessment()} 100% 同口径——
     * 分母排除请假（LEAVE），已补签或申诉通过均视为正常。
     */
    private BigDecimal attendanceNormalRate(Long orgId, String month) {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT COUNT(*) total,"
                        + " SUM(CASE WHEN attendance_status='NORMAL' OR makeup_flag=1 OR appeal_passed=1"
                        + " THEN 1 ELSE 0 END) normal"
                        + " FROM emg_duty_attendance WHERE org_id=:orgId AND deleted=0"
                        + " AND attendance_status IN ('NORMAL','LATE','EARLY','ABSENT')"
                        + " AND DATE_FORMAT(attendance_date,'%Y-%m')=:month",
                new MapSqlParameterSource("orgId", orgId).addValue("month", month));
        long total = row.get("total") == null ? 0 : ((Number) row.get("total")).longValue();
        if (total == 0) return null;
        long normal = row.get("normal") == null ? 0 : ((Number) row.get("normal")).longValue();
        return BigDecimal.valueOf(normal * 100.0 / total).setScale(1, RoundingMode.HALF_UP);
    }

    private String weekday(LocalDate date) {
        return switch (date.getDayOfWeek()) {
            case MONDAY -> "周一";
            case TUESDAY -> "周二";
            case WEDNESDAY -> "周三";
            case THURSDAY -> "周四";
            case FRIDAY -> "周五";
            case SATURDAY -> "周六";
            case SUNDAY -> "周日";
        };
    }

    /** 班次结束时刻统一委托 DutyTime 计算。 */
    private LocalDateTime shiftEndDateTime(LocalDate dutyDate, DutyShift shift) {
        return DutyTime.shiftEndDateTime(dutyDate, shift);
    }

    private boolean overlaps(LocalDate date, DutyShift shift, DutyAttendanceApplication leave) {
        if (leave.getStartTime() == null || leave.getEndTime() == null || shift == null || shift.getStartTime() == null) {
            return false;
        }
        LocalDateTime start = date.atTime(shift.getStartTime());
        LocalDateTime end = DutyTime.shiftEndDateTime(date, shift);
        return start.isBefore(leave.getEndTime()) && leave.getStartTime().isBefore(end);
    }

    private String timeText(LocalDateTime time) {
        return time == null ? "—" : time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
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
            if (!YearMonth.from(dutyDate).equals(YearMonth.from(today))) {
                // 跨月 1 日凌晨：交出班次属于上月已发布排班，绝不能用当月 schedule 计算
                DutyShiftContextVO overnight = previousMonthOvernight(orgId, today, time);
                if (overnight != null) {
                    return overnight;
                }
                vo.setHint("上月排班未发布，无法按排班带出交接双方");
                return vo;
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
        List<DutyShift> shifts = DutyScheduleGenerator.chronologicalShifts(monthShifts(schedule));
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
        DutySchedule nextSchedule = cellSchedule(schedule, nextDutyDate);
        Long nextGroupId = cellGroupId(schedule, nextDutyDate, next.getShiftId());
        vo.setNextGroupId(nextGroupId);
        vo.setNextScheduleId(nextGroupId == null || nextSchedule == null ? null : nextSchedule.getScheduleId());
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

    /** 排班单元格所属的已发布排班；跨月时要求目标月份排班已发布。 */
    private DutySchedule cellSchedule(DutySchedule schedule, LocalDate dutyDate) {
        if (YearMonth.from(dutyDate).toString().equals(schedule.getScheduleMonth())) {
            return schedule;
        }
        DutySchedule target = monthSchedule(schedule.getOrgId(), YearMonth.from(dutyDate));
        return target != null && STATUS_PUBLISHED.equals(target.getStatus()) ? target : null;
    }

    /** 排班单元格对应的班组ID；跨月时要求目标月份排班已发布。 */
    private Long cellGroupId(DutySchedule schedule, LocalDate dutyDate, Long shiftId) {
        DutySchedule target = cellSchedule(schedule, dutyDate);
        if (target == null) {
            return null;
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

    /** 上月无可用数据时按班次/班组数量推荐模板。 */
    private void applyRecommendedTemplate(DutyScheduleSuggestVO vo, List<DutyShift> active,
            List<DutyGroup> activeGroups) {
        int shiftCount = active.size();
        int groupCount = activeGroups.size();
        String template;
        int daysPerTurn;
        String direction;
        if (shiftCount >= 3 && groupCount >= 4) {
            template = "FOUR_THREE";
            daysPerTurn = 2;
            direction = "FORWARD";
        } else if (shiftCount >= 2 && groupCount >= 4) {
            template = "FOUR_TWO";
            daysPerTurn = 1;
            direction = "FORWARD";
        } else if (shiftCount >= 3 && groupCount >= 3) {
            template = "THREE_THREE";
            daysPerTurn = 7;
            direction = "BACKWARD";
        } else if (shiftCount >= 2 && groupCount >= 3) {
            template = "THREE_TWO";
            daysPerTurn = 1;
            direction = "FORWARD";
        } else {
            template = "CUSTOM";
            daysPerTurn = 1;
            direction = "FORWARD";
        }
        vo.setInheritedFromPrevious(false);
        vo.setTemplate(template);
        vo.setShiftIds(active.stream().map(DutyShift::getShiftId).collect(Collectors.toList()));
        vo.setGroupIds(activeGroups.stream().map(DutyGroup::getGroupId).collect(Collectors.toList()));
        vo.setDaysPerTurn(daysPerTurn);
        vo.setDirection(direction);
        vo.setStartGroupId(activeGroups.isEmpty() ? null : activeGroups.get(0).getGroupId());
        vo.setStartShiftId(active.isEmpty() ? null : active.get(0).getShiftId());
        vo.setInitialTurnOffset(0);
        vo.setNote(noteOf(daysPerTurn, groupCount, shiftCount));
        vo.setPreviousSummary("未找到上月排班，已按本机构班次与班组数量推荐模板");
    }

    /**
     * F-02：承接上月轮转时优先还原上月生成参数中保存的班组顺序，
     * 缺失时才退回「上月实际使用顺序」，避免自定义班组顺序被打乱导致换班错位。
     *
     * @param activeGroups 当前启用的班组（已按配置顺序）
     * @param config       上月排班的生成参数快照，可为 {@code null}
     * @param usedGroupIds 上月实际排到过的班组
     * @return 本轮轮转使用的班组顺序
     */
    private List<DutyGroup> orderedPreviousGroups(List<DutyGroup> activeGroups, DutyGenerateConfig config,
            Set<Long> usedGroupIds) {
        Map<Long, DutyGroup> activeById = activeGroups.stream()
                .collect(Collectors.toMap(DutyGroup::getGroupId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        List<DutyGroup> ordered = new ArrayList<>();
        if (config != null && config.getGroupIds() != null) {
            for (Long groupId : config.getGroupIds()) {
                DutyGroup group = activeById.get(groupId);
                if (group != null && ordered.stream()
                        .noneMatch(item -> Objects.equals(item.getGroupId(), groupId))) {
                    ordered.add(group);
                }
            }
        }
        // 上月用过但不在参数快照中的启用班组追加在后，避免漏排
        for (Long groupId : usedGroupIds) {
            DutyGroup group = activeById.get(groupId);
            if (group != null && ordered.stream()
                    .noneMatch(item -> Objects.equals(item.getGroupId(), groupId))) {
                ordered.add(group);
            }
        }
        return ordered;
    }

    /**
     * F-02：无生成参数时按「班组数 <= 班次数」判定轮转方向，
     * 避免 3 班 3 组仍按正轮推进造成 0h 连轴转。
     */
    private String resolveInheritedDirection(DutyGenerateConfig config, int groupCount, int shiftCount) {
        if (config != null && config.getDirection() != null) {
            return config.getDirection();
        }
        return groupCount <= shiftCount ? "BACKWARD" : "FORWARD";
    }

    /** 上月无参数快照时，按整月连续同图案天数的众数反推每班连值天数。 */
    private int inferDaysPerTurn(Map<LocalDate, Map<Long, Long>> pattern, YearMonth month) {
        List<Integer> runs = new ArrayList<>();
        Map<Long, Long> previous = null;
        int run = 0;
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            Map<Long, Long> current = pattern.get(month.atDay(day));
            if (current == null) {
                if (run > 0) {
                    runs.add(run);
                }
                run = 0;
                previous = null;
                continue;
            }
            if (current.equals(previous)) {
                run++;
            } else {
                if (run > 0) {
                    runs.add(run);
                }
                run = 1;
            }
            previous = current;
        }
        if (run > 0) {
            runs.add(run);
        }
        if (runs.isEmpty()) {
            return 1;
        }
        Map<Integer, Integer> frequency = new HashMap<>();
        runs.forEach(length -> frequency.merge(length, 1, Integer::sum));
        return frequency.entrySet().stream()
                .max(Comparator.<Map.Entry<Integer, Integer>>comparingInt(Map.Entry::getValue)
                        .thenComparingInt(Map.Entry::getKey))
                .map(Map.Entry::getKey).orElse(1);
    }

    /** 上月月末连续保持同一排班图案的天数。 */
    private int tailRun(Map<LocalDate, Map<Long, Long>> pattern, YearMonth month) {
        Map<Long, Long> end = pattern.get(month.atEndOfMonth());
        if (end == null || end.isEmpty()) {
            return 0;
        }
        int run = 0;
        for (LocalDate date = month.atEndOfMonth(); date.getMonth() == month.getMonth(); date = date.minusDays(1)) {
            Map<Long, Long> day = pattern.get(date);
            if (day == null || !day.equals(end)) {
                break;
            }
            run++;
        }
        return run;
    }

    private int indexOfGroup(List<DutyGroup> groups, Long groupId) {
        for (int index = 0; index < groups.size(); index++) {
            if (Objects.equals(groups.get(index).getGroupId(), groupId)) {
                return index;
            }
        }
        return 0;
    }

    private String templateOf(int groupCount, int shiftCount, int daysPerTurn) {
        if (daysPerTurn == 0) {
            return "FIXED";
        }
        if (shiftCount >= 3 && groupCount >= 4) {
            return "FOUR_THREE";
        }
        if (shiftCount >= 2 && groupCount >= 4) {
            return "FOUR_TWO";
        }
        if (shiftCount >= 3 && groupCount >= 3) {
            return "THREE_THREE";
        }
        if (shiftCount >= 2 && groupCount >= 3) {
            return "THREE_TWO";
        }
        return "CUSTOM";
    }

    private String noteOf(int daysPerTurn, int groupCount, int shiftCount) {
        if (groupCount <= shiftCount) {
            return "当前班组数与班次数相同，没有轮休组；换班日可能出现 8 小时短休，建议配置 4 个班组采用四班三倒。";
        }
        return null;
    }

    /** 目标月已过去、重生成时将被保留的天数。 */
    private int lockedPastDays(DutySchedule schedule, YearMonth month, LocalDate today) {
        if (schedule == null || !month.equals(YearMonth.from(today))) {
            return 0;
        }
        return (int) loadCells(schedule).stream().map(DutyScheduleCell::getDutyDate)
                .filter(date -> date.isBefore(today)).distinct().count();
    }

    /** 相邻月份已发布排班的边界单元格，用于跨月休整评估。 */
    private List<DutyScheduleCell> adjacentPublishedCells(Long orgId, YearMonth month) {
        List<DutySchedule> neighbors = scheduleMapper.selectList(new LambdaQueryWrapper<DutySchedule>()
                .eq(DutySchedule::getOrgId, orgId).eq(DutySchedule::getStatus, STATUS_PUBLISHED)
                .in(DutySchedule::getScheduleMonth, month.minusMonths(1).toString(), month.plusMonths(1).toString()));
        if (neighbors.isEmpty()) {
            return List.of();
        }
        LocalDate start = month.atDay(1);
        LocalDate next = month.plusMonths(1).atDay(1);
        return scheduleCellMapper.selectList(new LambdaQueryWrapper<DutyScheduleCell>()
                .in(DutyScheduleCell::getScheduleId, neighbors.stream().map(DutySchedule::getScheduleId).toList())
                .in(DutyScheduleCell::getDutyDate, start.minusDays(1), next));
    }

    private String shiftTimeSafe(DutyShift shift) {
        if (shift.getStartTime() == null || shift.getEndTime() == null) {
            return "—";
        }
        return shiftTime(shift);
    }

    private DutySchedule monthSchedule(Long orgId, YearMonth month) {        return scheduleMapper.selectOne(new LambdaQueryWrapper<DutySchedule>()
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
        // F-06：按机构配置的展示顺序排序，不依赖前端传参顺序
        result.sort(Comparator.comparing(DutyShift::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(DutyShift::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(DutyShift::getShiftId));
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
        // 统一委托 BizScope
        return bizScope.currentOrgId();
    }
}
