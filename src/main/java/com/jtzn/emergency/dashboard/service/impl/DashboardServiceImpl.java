package com.jtzn.emergency.dashboard.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.dashboard.pojo.response.DashboardSummaryVO;
import com.jtzn.emergency.dashboard.pojo.response.WorkbenchVO;
import com.jtzn.emergency.dashboard.service.DashboardService;
import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.entity.DutyAssuranceTask;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.entity.DutyGroupMember;
import com.jtzn.emergency.duty.entity.DutyHandover;
import com.jtzn.emergency.duty.entity.DutyPatrolTask;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.entity.DutySchedule;
import com.jtzn.emergency.duty.entity.DutyScheduleCell;
import com.jtzn.emergency.duty.entity.DutyScheduleShift;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.mapper.DutyAttendanceApplicationMapper;
import com.jtzn.emergency.duty.mapper.DutyAssuranceTaskMapper;
import com.jtzn.emergency.duty.mapper.DutyCallMapper;
import com.jtzn.emergency.duty.mapper.DutyComplaintMapper;
import com.jtzn.emergency.duty.mapper.DutyGroupMapper;
import com.jtzn.emergency.duty.mapper.DutyGroupMemberMapper;
import com.jtzn.emergency.duty.mapper.DutyHandoverMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolTaskMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleCellMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleShiftMapper;
import com.jtzn.emergency.duty.mapper.DutyShiftMapper;
import com.jtzn.emergency.duty.mapper.DutyTransferTaskMapper;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.common.notice.NoticeVO;
import com.jtzn.emergency.duty.service.DutyDocumentService;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.resource.entity.EmergencyExpert;
import com.jtzn.emergency.resource.entity.EmergencyOrg;
import com.jtzn.emergency.resource.entity.RescueStaff;
import com.jtzn.emergency.resource.entity.RescueTeam;
import com.jtzn.emergency.resource.entity.ResourceStockCheck;
import com.jtzn.emergency.resource.entity.ResourceStockMove;
import com.jtzn.emergency.resource.entity.ResourceTransfer;
import com.jtzn.emergency.resource.entity.TransportCompany;
import com.jtzn.emergency.resource.entity.TransportDriver;
import com.jtzn.emergency.resource.entity.TransportVehicle;
import com.jtzn.emergency.resource.mapper.EmergencyExpertMapper;
import com.jtzn.emergency.resource.mapper.EmergencyOrgMapper;
import com.jtzn.emergency.resource.mapper.RescueStaffMapper;
import com.jtzn.emergency.resource.mapper.RescueTeamMapper;
import com.jtzn.emergency.resource.mapper.ResourceStockCheckMapper;
import com.jtzn.emergency.resource.mapper.ResourceStockMoveMapper;
import com.jtzn.emergency.resource.mapper.ResourceTransferMapper;
import com.jtzn.emergency.resource.mapper.TransportCompanyMapper;
import com.jtzn.emergency.resource.mapper.TransportDriverMapper;
import com.jtzn.emergency.resource.mapper.TransportVehicleMapper;
import com.jtzn.emergency.visualization.entity.Report;
import com.jtzn.emergency.visualization.mapper.ReportMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import com.jtzn.emergency.system.service.OrgScopeService;
import com.jtzn.emergency.system.service.UserDataScope;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 工作台服务实现。
 */
@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final List<String> CLOSED_STATUSES =
            List.of("COMPLETED", "CLOSED", "ARCHIVED", "已办结", "已归档");
    private static final List<String> OPEN_STATUSES =
            List.of("PENDING", "PROCESSING", "PENDING_REVIEW");
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String STATUS_REVIEW = "REVIEW";
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_RETURNED = "RETURNED";
    private static final int ITEM_LIMIT = 6;
    /** 通知中心上限，站内信最多占 3 条，其余留给实时预警 */
    private static final int NOTICE_LIMIT = 8;
    private static final DateTimeFormatter ITEM_TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    /** 评估模块任一操作权：具备其中之一即需生成评估待办（不再强依赖 eval:task:view 菜单权） */
    private static final Set<String> EVAL_OPERATION_PERMISSIONS = Set.of(
            "eval:replay:edit", "eval:task:score", "eval:task:confirm",
            "eval:cost:edit", "eval:cost:confirm", "eval:loss:edit", "eval:loss:confirm");

    private static final Map<String, String> TYPE_LABELS = Map.ofEntries(
            Map.entry("PHONE", "业务电话"),
            Map.entry("VISITOR", "来访人员"),
            Map.entry("VISIT", "来访人员"),
            Map.entry("POWER", "电力记录"),
            Map.entry("ROAD", "路段养护"),
            Map.entry("EQUIPMENT", "机电维护"),
            Map.entry("ZERO", "基层零报告"),
            Map.entry("WEATHER", "天气预警"),
            Map.entry("SHIFT_LOG", "值班日志"),
            Map.entry("PATROL", "巡查发现"),
            Map.entry("DOCUMENT", "收发文"),
            Map.entry("ASSURANCE_TASK", "保障任务"));
    private static final Map<String, String> STATUS_LABELS = Map.of(
            "PENDING", "待处理",
            "PROCESSING", "处理中",
            "PENDING_REVIEW", "待复核",
            "COMPLETED", "已办结",
            "CLOSED", "已闭环",
            "ARCHIVED", "已归档");
    private static final Map<String, String> SOURCE_LABELS = Map.ofEntries(
            Map.entry("SYSTEM", "系统推送"),
            Map.entry("VOICE", "语音来电"),
            Map.entry("PHONE", "电话来电"),
            Map.entry("CUSTOMER", "客服工单"),
            Map.entry("PATROL", "巡查发现"),
            Map.entry("MANUAL", "手工登记"),
            Map.entry("ASSURANCE", "保障任务"),
            Map.entry("TRANSFER", "转接咨诉"),
            Map.entry("DOCUMENT", "收发文"),
            Map.entry("CALL", "来电接入"),
            Map.entry("COMPLAINT", "投诉工单"));

    private final DutyRecordMapper dutyRecordMapper;
    private final SysOrgMapper orgMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final OrgScopeService orgScopeService;
    private final UserDataScope userDataScope;
    private final SysUserMapper userMapper;
    private final DutyScheduleMapper scheduleMapper;
    private final DutyScheduleShiftMapper scheduleShiftMapper;
    private final DutyScheduleCellMapper scheduleCellMapper;
    private final DutyShiftMapper shiftMapper;
    private final DutyGroupMapper groupMapper;
    private final DutyGroupMemberMapper groupMemberMapper;
    private final DutyHandoverMapper handoverMapper;
    private final DutyAttendanceApplicationMapper applicationMapper;
    private final DutyAssuranceTaskMapper assuranceTaskMapper;
    private final DutyPatrolTaskMapper patrolTaskMapper;
    private final DutyTransferTaskMapper transferTaskMapper;
    private final DutyCallMapper callMapper;
    private final DutyComplaintMapper complaintMapper;
    private final DutyDocumentService documentService;
    private final NoticeService noticeService;
    private final EvalTaskMapper evalTaskMapper;
    private final ObjectMapper objectMapper;
    private final EmergencyOrgMapper emergencyOrgMapper;
    private final RescueTeamMapper rescueTeamMapper;
    private final RescueStaffMapper rescueStaffMapper;
    private final EmergencyExpertMapper emergencyExpertMapper;
    private final TransportCompanyMapper transportCompanyMapper;
    private final TransportVehicleMapper transportVehicleMapper;
    private final TransportDriverMapper transportDriverMapper;
    private final ResourceStockMoveMapper stockMoveMapper;
    private final ResourceTransferMapper transferMapper;
    private final ResourceStockCheckMapper stockCheckMapper;
    private final PlanDocMapper planDocMapper;
    private final ReportMapper reportMapper;

    @Override
    public DashboardSummaryVO summary() {
        Long userId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("登录已失效"));
        Long currentOrgId = SecurityUtils.getCurrentOrgId()
                .orElseThrow(() -> new AccessDeniedException("当前机构信息缺失"));
        Set<Long> orgIds = SecurityUtils.getCurrentIncludeChildren().orElse(false)
                ? orgScopeService.getOrgAndDescendantIds(currentOrgId)
                : Set.of(currentOrgId);
        boolean operatorOnly = userDataScope.onlySelf();
        SysOrg org = orgMapper.selectById(currentOrgId);
        if (org == null) {
            throw new ServiceException("当前机构不存在或已被删除");
        }

        DashboardSummaryVO vo = new DashboardSummaryVO();
        vo.setOrgName(org.getOrgName());
        vo.setRecordTotal(dutyRecordMapper.selectCount(visibleWrapper(orgIds, userId, operatorOnly)));
        vo.setUnclosedTotal(dutyRecordMapper.selectCount(visibleWrapper(orgIds, userId, operatorOnly).and(wrapper ->
                wrapper.notIn(DutyRecord::getRecordStatus, CLOSED_STATUSES)
                        .or().isNull(DutyRecord::getRecordStatus))));
        vo.setMyTotal(dutyRecordMapper.selectCount(visibleWrapper(orgIds, userId, operatorOnly)
                .and(wrapper -> wrapper.eq(DutyRecord::getOwnerId, userId)
                        .or().eq(DutyRecord::getAssigneeId, userId))));

        LocalDateTime todayStart = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).atStartOfDay();
        vo.setTodayTotal(dutyRecordMapper.selectCount(visibleWrapper(orgIds, userId, operatorOnly)
                .ge(DutyRecord::getCreateTime, todayStart).lt(DutyRecord::getCreateTime, todayStart.plusDays(1))));
        List<DutyRecord> recent = dutyRecordMapper.selectList(visibleWrapper(orgIds, userId, operatorOnly)
                .orderByDesc(DutyRecord::getCreateTime)
                .orderByDesc(DutyRecord::getRecordId)
                .last("LIMIT 5"));
        vo.setRecentRecords(recent.stream().map(this::toVO).collect(Collectors.toList()));
        return vo;
    }

    @Override
    public WorkbenchVO workbench() {
        Long userId = requireUserId();
        Long orgId = requireOrgId();
        boolean includeChildren = SecurityUtils.getCurrentIncludeChildren().orElse(false);
        Set<Long> orgIds = includeChildren
                ? orgScopeService.getOrgAndDescendantIds(orgId) : Set.of(orgId);
        List<String> authorities = SecurityUtils.getCurrentAuthorities();
        boolean operatorOnly = userDataScope.onlySelf();
        SysOrg org = orgMapper.selectById(orgId);
        if (org == null) {
            throw new ServiceException("当前机构不存在或已被删除");
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        LocalDateTime todayStart = now.toLocalDate().atStartOfDay();
        LocalDateTime tomorrowStart = todayStart.plusDays(1);
        DutySchedule schedule = currentSchedule(orgId, now);

        WorkbenchVO vo = new WorkbenchVO();
        vo.setOrgName(org.getOrgName());
        vo.setDate(now.toLocalDate().toString());
        vo.setWeekday(now.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.CHINA));
        vo.setRoleLabel(roleLabel(authorities));
        vo.setMonthPlan(monthPlan(schedule));
        fillShift(vo, orgId, schedule, now);
        fillMetrics(vo, orgIds, userId, operatorOnly, todayStart, tomorrowStart);
        fillItems(vo, orgIds, userId, operatorOnly);
        SysUser currentUser = userMapper.selectById(userId);
        boolean viewingHomeOrg = !includeChildren
                && (currentUser == null || currentUser.getOrgId() == null || Objects.equals(currentUser.getOrgId(), orgId));
        if (viewingHomeOrg) {
            fillTodos(vo, orgId, userId, authorities);
        }
        fillNotices(vo, orgId, orgIds, userId, operatorOnly, authorities, now, todayStart, tomorrowStart);
        return vo;
    }

    /**
     * 查询当前机构当月排班。
     *
     * @param orgId 机构ID
     * @param now   当前时间
     * @return 排班，未生成时为 null
     */
    private DutySchedule currentSchedule(Long orgId, LocalDateTime now) {
        return scheduleMapper.selectOne(new LambdaQueryWrapper<DutySchedule>()
                .eq(DutySchedule::getOrgId, orgId)
                .eq(DutySchedule::getScheduleMonth, YearMonth.from(now).toString())
                .last("LIMIT 1"));
    }

    /**
     * 填充当前班次。
     *
     * @param vo       工作台响应
     * @param schedule 当月排班
     * @param now      当前时间
     */
    private void fillShift(WorkbenchVO vo, Long orgId, DutySchedule schedule, LocalDateTime now) {
        if (schedule == null) {
            // 当月未生成排班时，凌晨时段仍可能处于上月已发布的跨天夜班内
            WorkbenchVO.ShiftVO overnight = previousMonthOvernight(orgId, now);
            if (overnight != null) {
                vo.setShift(overnight);
                return;
            }
            vo.setShiftHint("本月排班尚未生成，生成并发布后显示当班信息");
            return;
        }
        if (!STATUS_PUBLISHED.equals(schedule.getStatus())) {
            vo.setShiftHint("本月排班仍是草稿，发布后显示当班信息");
            return;
        }
        WorkbenchVO.ShiftVO shift = resolveShift(schedule, now);
        vo.setShift(shift);
        if (shift == null) {
            vo.setShiftHint("当前时刻不在已发布班次内");
        }
    }

    /**
     * 跨月 1 日凌晨：回看上月已发布排班的跨天夜班。
     *
     * @param orgId 机构ID
     * @param now   当前时间
     * @return 班次信息，未命中返回 null
     */
    private WorkbenchVO.ShiftVO previousMonthOvernight(Long orgId, LocalDateTime now) {
        if (orgId == null) {
            return null;
        }
        DutySchedule previous = scheduleMapper.selectOne(new LambdaQueryWrapper<DutySchedule>()
                .eq(DutySchedule::getOrgId, orgId)
                .eq(DutySchedule::getScheduleMonth, YearMonth.from(now).minusMonths(1).toString())
                .eq(DutySchedule::getStatus, STATUS_PUBLISHED)
                .last("LIMIT 1"));
        if (previous == null) {
            return null;
        }
        return resolveShift(previous, now);
    }

    /**
     * 解析当前时刻对应的班次、班组与人员。
     *
     * @param schedule 已发布排班
     * @param now      当前时间
     * @return 班次信息，未匹配时为 null
     */
    private WorkbenchVO.ShiftVO resolveShift(DutySchedule schedule, LocalDateTime now) {
        List<Long> shiftIds = scheduleShiftMapper.selectList(new LambdaQueryWrapper<DutyScheduleShift>()
                        .eq(DutyScheduleShift::getScheduleId, schedule.getScheduleId())
                        .orderByAsc(DutyScheduleShift::getSortOrder))
                .stream().map(DutyScheduleShift::getShiftId).toList();
        if (shiftIds.isEmpty()) {
            return null;
        }
        Map<Long, DutyShift> shiftMap = shiftMapper.selectBatchIds(shiftIds).stream()
                .collect(Collectors.toMap(DutyShift::getShiftId, Function.identity()));
        List<DutyShift> shifts = shiftIds.stream().map(shiftMap::get).filter(Objects::nonNull).toList();
        LocalTime time = now.toLocalTime();
        DutyShift shift = shifts.stream().filter(item -> covers(item, time)).findFirst().orElse(null);
        if (shift == null) {
            return null;
        }
        LocalDate dutyDate = now.toLocalDate();
        if (Integer.valueOf(1).equals(shift.getCrossDay()) && time.isBefore(shift.getEndTime())) {
            dutyDate = dutyDate.minusDays(1);
        }
        // 跨月 1 日凌晨的夜班，考勤单元格挂在上一月的已发布排班上，必须换 schedule 查，否则班组会归零
        Long cellScheduleId = schedule.getScheduleId();
        if (!YearMonth.from(dutyDate).equals(YearMonth.from(now.toLocalDate()))) {
            DutySchedule previous = scheduleMapper.selectOne(new LambdaQueryWrapper<DutySchedule>()
                    .eq(DutySchedule::getOrgId, schedule.getOrgId())
                    .eq(DutySchedule::getScheduleMonth, YearMonth.from(dutyDate).toString())
                    .eq(DutySchedule::getStatus, STATUS_PUBLISHED)
                    .last("LIMIT 1"));
            if (previous != null) {
                cellScheduleId = previous.getScheduleId();
            }
        }
        DutyScheduleCell cell = scheduleCellMapper.selectOne(new LambdaQueryWrapper<DutyScheduleCell>()
                .eq(DutyScheduleCell::getScheduleId, cellScheduleId)
                .eq(DutyScheduleCell::getDutyDate, dutyDate)
                .eq(DutyScheduleCell::getShiftId, shift.getShiftId())
                .last("LIMIT 1"));
        DutyGroup group = cell == null ? null : groupMapper.selectById(cell.getGroupId());
        WorkbenchVO.ShiftVO vo = new WorkbenchVO.ShiftVO();
        vo.setName(shift.getShiftName());
        vo.setGroupName(group == null ? "未安排班组" : group.getGroupName());
        vo.setStart(shift.getStartTime().toString());
        vo.setEnd(shift.getEndTime().toString());
        LocalDateTime startAt = dutyDate.atTime(shift.getStartTime());
        LocalDateTime endAt = (Integer.valueOf(1).equals(shift.getCrossDay())
                ? dutyDate.plusDays(1) : dutyDate).atTime(shift.getEndTime());
        long total = Math.max(1, Duration.between(startAt, endAt).toMinutes());
        long elapsed = Math.max(0, Duration.between(startAt, now).toMinutes());
        long remain = Math.max(0, Duration.between(now, endAt).toMinutes());
        vo.setElapsedText(durationText(elapsed));
        vo.setRemainText(String.format("%02d:%02d", remain / 60, remain % 60));
        vo.setProgress((int) Math.min(100, elapsed * 100 / total));
        fillStaff(vo, group);
        return vo;
    }

    /**
     * 填充班组人员。
     *
     * @param vo    班次信息
     * @param group 班组
     */
    private void fillStaff(WorkbenchVO.ShiftVO vo, DutyGroup group) {
        if (group == null) {
            return;
        }
        List<Long> userIds = new ArrayList<>();
        if (group.getLeaderId() != null) {
            userIds.add(group.getLeaderId());
        }
        List<DutyGroupMember> members = groupMemberMapper.selectList(new LambdaQueryWrapper<DutyGroupMember>()
                .eq(DutyGroupMember::getGroupId, group.getGroupId())
                .orderByAsc(DutyGroupMember::getSortOrder));
        members.stream().map(DutyGroupMember::getUserId).filter(Objects::nonNull)
                .filter(id -> !userIds.contains(id)).forEach(userIds::add);
        if (userIds.isEmpty()) {
            return;
        }
        Map<Long, SysUser> users = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getUserId, Function.identity()));
        for (Long id : userIds) {
            SysUser user = users.get(id);
            if (user == null) {
                continue;
            }
            WorkbenchVO.StaffVO staff = new WorkbenchVO.StaffVO();
            staff.setName(user.getNickName());
            staff.setRole(Objects.equals(id, group.getLeaderId()) ? "值班长" : "值班员");
            vo.getStaff().add(staff);
            if (Objects.equals(id, group.getLeaderId())) {
                vo.setLeaderName(user.getNickName());
            }
        }
    }

    /**
     * 填充顶部指标。
     *
     * @param vo            工作台响应
     * @param orgIds        可见机构
     * @param userId        当前用户
     * @param operatorOnly  是否仅本人
     * @param todayStart    今日开始
     * @param tomorrowStart 明日开始
     */
    private void fillMetrics(WorkbenchVO vo, Set<Long> orgIds, Long userId, boolean operatorOnly,
                             LocalDateTime todayStart, LocalDateTime tomorrowStart) {
        long myOpen = dutyRecordMapper.selectCount(visibleWrapper(orgIds, userId, operatorOnly)
                .in(DutyRecord::getRecordStatus, OPEN_STATUSES)
                .and(wrapper -> wrapper.eq(DutyRecord::getOwnerId, userId)
                        .or().eq(DutyRecord::getAssigneeId, userId)));
        long unclosed = dutyRecordMapper.selectCount(visibleWrapper(orgIds, userId, operatorOnly)
                .in(DutyRecord::getRecordStatus, OPEN_STATUSES));
        long calls = callMapper.selectCount(new LambdaQueryWrapper<DutyCall>()
                .in(DutyCall::getOrgId, orgIds)
                .ge(DutyCall::getCallTime, todayStart)
                .lt(DutyCall::getCallTime, tomorrowStart));
        long todayNew = dutyRecordMapper.selectCount(visibleWrapper(orgIds, userId, operatorOnly)
                .ge(DutyRecord::getCreateTime, todayStart)
                .lt(DutyRecord::getCreateTime, tomorrowStart));
        vo.getMetrics().add(metric("我的事项", myOpen, "项", "normal"));
        vo.getMetrics().add(metric("未闭环", unclosed, "项", unclosed > 0 ? "warn" : "normal"));
        vo.getMetrics().add(metric("今日话务", calls, "通", "normal"));
        vo.getMetrics().add(metric("今日新增", todayNew, "项", "normal"));
    }

    /**
     * 填充我的事项与全范围未闭环事项。
     *
     * @param vo           工作台响应
     * @param orgIds       可见机构
     * @param userId       当前用户
     * @param operatorOnly 是否仅本人
     */
    private void fillItems(WorkbenchVO vo, Set<Long> orgIds, Long userId, boolean operatorOnly) {
        List<DutyRecord> mine = dutyRecordMapper.selectList(visibleWrapper(orgIds, userId, operatorOnly)
                .in(DutyRecord::getRecordStatus, OPEN_STATUSES)
                .and(wrapper -> wrapper.eq(DutyRecord::getOwnerId, userId)
                        .or().eq(DutyRecord::getAssigneeId, userId))
                .orderByDesc(DutyRecord::getFocusFlag)
                .orderByDesc(DutyRecord::getHappenTime)
                .last("LIMIT " + ITEM_LIMIT));
        List<DutyRecord> unclosed = dutyRecordMapper.selectList(visibleWrapper(orgIds, userId, operatorOnly)
                .in(DutyRecord::getRecordStatus, OPEN_STATUSES)
                .orderByDesc(DutyRecord::getFocusFlag)
                .orderByDesc(DutyRecord::getHappenTime)
                .last("LIMIT " + ITEM_LIMIT));
        vo.setMyItems(mine.stream().map(this::toItem).collect(Collectors.toList()));
        vo.setUnclosedItems(unclosed.stream().map(this::toItem).collect(Collectors.toList()));
    }

    /**
     * 填充我的待办。
     *
     * @param vo          工作台响应
     * @param orgId       当前机构
     * @param userId      当前用户
     * @param authorities 当前权限
     */
    private void fillTodos(WorkbenchVO vo, Long orgId, Long userId, List<String> authorities) {
        if (authorities.contains("emg:duty:record:review")) {
            long count = dutyRecordMapper.selectCount(new LambdaQueryWrapper<DutyRecord>()
                    .eq(DutyRecord::getOrgId, orgId)
                    .eq(DutyRecord::getRecordStatus, "PENDING_REVIEW")
                    .eq(DutyRecord::getReviewStatus, "PENDING"));
            // 允许自审后，自己提交的事项也计入待复核
            addTodo(vo, "record-review", "待复核事项", "处理完毕待你验收", count, "/duty/records?scope=review");
        }
        if (authorities.contains("emg:duty:handover:review")
                && authorities.contains("emg:duty:handover:list")) {
            long count = handoverMapper.selectCount(new LambdaQueryWrapper<DutyHandover>()
                    .eq(DutyHandover::getOrgId, orgId)
                    .eq(DutyHandover::getHandoverStatus, STATUS_REVIEW));
            addTodo(vo, "handover-review", "交接待审核", "交班已提交，等待主管审核", count,
                    "/duty/handovers");
        }
        if (authorities.contains("emg:duty:handover:sign")
                && authorities.contains("emg:duty:handover:list")) {
            long incomingReview = handoverMapper.selectCount(new LambdaQueryWrapper<DutyHandover>()
                    .eq(DutyHandover::getOrgId, orgId)
                    .eq(DutyHandover::getHandoverStatus, STATUS_REVIEW)
                    .eq(DutyHandover::getIncomingLeaderId, userId));
            addTodo(vo, "handover-incoming", "待我接班（审核中）", "主管审核通过后由你核对确认", incomingReview,
                    "/duty/handovers");
            long count = handoverMapper.selectCount(new LambdaQueryWrapper<DutyHandover>()
                    .eq(DutyHandover::getOrgId, orgId)
                    .eq(DutyHandover::getHandoverStatus, STATUS_PENDING)
                    .eq(DutyHandover::getIncomingLeaderId, userId));
            addTodo(vo, "handover-sign", "交接待签字", "逐项核对后签字归档", count, "/duty/handovers");
        }
        if (authorities.contains("emg:duty:handover:create")
                && authorities.contains("emg:duty:handover:list")) {
            long count = handoverMapper.selectCount(new LambdaQueryWrapper<DutyHandover>()
                    .eq(DutyHandover::getOrgId, orgId)
                    .eq(DutyHandover::getHandoverStatus, STATUS_RETURNED)
                    .eq(DutyHandover::getOutgoingLeaderId, userId));
            addTodo(vo, "handover-revise", "交接退回补正", "按退回意见补充后重新提交", count,
                    "/duty/handovers");
        }
        if (authorities.contains("emg:duty:attendance:approve")
                && authorities.contains("emg:duty:attendance:list")) {
            long count = applicationMapper.selectCount(new LambdaQueryWrapper<DutyAttendanceApplication>()
                    .eq(DutyAttendanceApplication::getOrgId, orgId)
                    .eq(DutyAttendanceApplication::getStatus, STATUS_PENDING));
            addTodo(vo, "attendance-approve", "考勤申请待审批", "请假、加班与异常申诉", count,
                    "/duty/attendance?applications=1&team=1");
        }
        if (authorities.contains("emg:duty:patrol:review")
                && authorities.contains("emg:duty:patrol:list")) {
            long count = patrolTaskMapper.selectCount(new LambdaQueryWrapper<DutyPatrolTask>()
                    .eq(DutyPatrolTask::getOrgId, orgId)
                    .eq(DutyPatrolTask::getPlanReviewStatus, STATUS_PENDING));
            addTodo(vo, "patrol-review", "巡查任务待审批", "计划审核通过后才可执行", count,
                    "/duty/patrols?review=1");
        }
        // 今日巡查只统计今天计划、且已审批（或无需审批）的待执行任务；含待认领（ownerId 为空）且当前用户有巡查上报权的任务
        if (authorities.contains("emg:duty:patrol:list")) {
            LocalDate today = LocalDate.now(BUSINESS_ZONE);
            LocalDateTime todayStart = today.atStartOfDay();
            boolean canReportPatrol = authorities.contains("emg:duty:patrol:report");
            long patrolTodo = patrolTaskMapper.selectCount(new LambdaQueryWrapper<DutyPatrolTask>()
                    .eq(DutyPatrolTask::getOrgId, orgId)
                    .eq(DutyPatrolTask::getTaskStatus, "TODO")
                    .and(w -> {
                        w.eq(DutyPatrolTask::getOwnerId, userId);
                        if (canReportPatrol) {
                            w.or().isNull(DutyPatrolTask::getOwnerId);
                        }
                    })
                    .ge(DutyPatrolTask::getPlanTime, todayStart)
                    .lt(DutyPatrolTask::getPlanTime, todayStart.plusDays(1))
                    .and(wrapper -> wrapper.isNull(DutyPatrolTask::getPlanReviewStatus)
                            .or().eq(DutyPatrolTask::getPlanReviewStatus, "APPROVED")));
            addTodo(vo, "patrol-todo", "今日巡查待执行", "按检查标准逐项确认", patrolTodo, "/duty/patrols");
        }
        if (authorities.contains("emg:duty:transfer:approve")) {
            long count = transferTaskMapper.selectCount(new LambdaQueryWrapper<DutyTransferTask>()
                    .eq(DutyTransferTask::getOrgId, orgId)
                    .eq(DutyTransferTask::getStatus, "PENDING_APPROVAL"));
            addTodo(vo, "transfer-approve", "转接咨诉待审批", "咨询转办、工作协调与事项转接", count,
                    "/duty/communications?tab=TRANSFER&transferStatus=PENDING_APPROVAL");
        }
        if (authorities.contains("emg:duty:transfer:work")) {
            long count = transferTaskMapper.selectCount(new LambdaQueryWrapper<DutyTransferTask>()
                    .eq(DutyTransferTask::getOrgId, orgId)
                    .in(DutyTransferTask::getStatus, List.of("ASSIGNED", "IN_PROGRESS"))
                    .eq(DutyTransferTask::getAssigneeId, userId));
            addTodo(vo, "transfer-work", "转接咨诉待办理", "按办理要求反馈承办结果", count,
                    "/duty/communications?tab=TRANSFER&transferMine=1");
        }
        if (authorities.contains("emg:duty:complaint:dispatch")
                && authorities.contains("emg:duty:comm:list")) {
            long count = complaintMapper.selectCount(new LambdaQueryWrapper<DutyComplaint>()
                    .eq(DutyComplaint::getOrgId, orgId)
                    .eq(DutyComplaint::getStatus, "ACCEPTED"));
            addTodo(vo, "complaint-dispatch", "投诉工单待分派", "受理后指派承办人并跟踪办理", count,
                    "/duty/communications?tab=COMPLAINTS");
        }
        if (authorities.contains("emg:duty:complaint:work")
                && authorities.contains("emg:duty:comm:list")) {
            long count = complaintMapper.selectCount(new LambdaQueryWrapper<DutyComplaint>()
                    .eq(DutyComplaint::getOrgId, orgId)
                    .eq(DutyComplaint::getAssigneeId, userId)
                    // 待对外反馈（RESOLVED）也算待办，否则办结后没人回访
                    .in(DutyComplaint::getStatus, List.of("ASSIGNED", "INVESTIGATING", "RESOLVED")));
            addTodo(vo, "complaint-work", "投诉工单待办理", "调查核实并反馈处理结果", count,
                    "/duty/communications?tab=COMPLAINTS");
        }
        if (authorities.contains("emg:duty:assurance:work")
                && authorities.contains("emg:duty:assurance:list")) {
            long count = assuranceTaskMapper.selectCount(new LambdaQueryWrapper<DutyAssuranceTask>()
                    .eq(DutyAssuranceTask::getOrgId, orgId)
                    .eq(DutyAssuranceTask::getOwnerId, userId)
                    .in(DutyAssuranceTask::getStatus, List.of("ASSIGNED", "IN_PROGRESS", "RETURNED")));
            addTodo(vo, "assurance-work", "保障任务待办理", "按任务要求推进并提交验收", count,
                    "/duty/assurance?scope=todo");
        }
        if (authorities.contains("emg:duty:assurance:accept")
                && authorities.contains("emg:duty:assurance:list")) {
            long count = assuranceTaskMapper.selectCount(new LambdaQueryWrapper<DutyAssuranceTask>()
                    .eq(DutyAssuranceTask::getOrgId, orgId)
                    .eq(DutyAssuranceTask::getStatus, "PENDING_ACCEPT"));
            addTodo(vo, "assurance-accept", "保障任务待验收", "承办人已提交，等待验收", count,
                    "/duty/assurance?scope=accept");
        }
        if (authorities.contains("emg:duty:document:approve")) {
            long count = documentService.pendingApprovalCount();
            addTodo(vo, "document-approve", "收发文待审批", "登记人提交后等待审批", count,
                    "/duty/records?documents=1&documentStatus=PENDING_APPROVAL");
        }
        if (authorities.contains("emg:duty:document:list")) {
            long count = documentService.pendingAcknowledgeCount();
            addTodo(vo, "document-ack", "收发文待签收", "传阅文件等待你确认签收", count,
                    "/duty/records?documents=1&documentScope=ack");
        }
        if (authorities.stream().anyMatch(EVAL_OPERATION_PERMISSIONS::contains)) {
            rebuildEvalTodos(vo, orgId, authorities);
        }
        appendCrossModuleTodos(vo, orgId, authorities);
    }

    /**
     * 跨模块待办：资源台账、物资出入库/调拨/盘点、应急预案、评估报告。
     * <p>
     * 每项都严格校验当前用户对应权限，无权限不生成，避免点进 /403。
     *
     * @param vo          工作台响应
     * @param orgId       当前机构
     * @param authorities 当前权限
     */
    private void appendCrossModuleTodos(WorkbenchVO vo, Long orgId, List<String> authorities) {
        // 资源台账待审核：7 类台账合计，需同时具备台账查看与任一审核权
        boolean ledgerAudit = authorities.contains("resource:org:audit") || authorities.contains("resource:team:audit")
                || authorities.contains("resource:staff:audit") || authorities.contains("resource:expert:audit")
                || authorities.contains("resource:transport:audit");
        if (ledgerAudit && (authorities.contains("resource:ledger:view") || authorities.contains("resource:ledger:list"))) {
            long count = 0;
            if (authorities.contains("resource:org:audit")) {
                count += emergencyOrgMapper.selectCount(new LambdaQueryWrapper<EmergencyOrg>()
                        .eq(EmergencyOrg::getOrgId, orgId).eq(EmergencyOrg::getAuditStatus, STATUS_PENDING));
            }
            if (authorities.contains("resource:team:audit")) {
                count += rescueTeamMapper.selectCount(new LambdaQueryWrapper<RescueTeam>()
                        .eq(RescueTeam::getOrgId, orgId).eq(RescueTeam::getAuditStatus, STATUS_PENDING));
            }
            if (authorities.contains("resource:staff:audit")) {
                count += rescueStaffMapper.selectCount(new LambdaQueryWrapper<RescueStaff>()
                        .eq(RescueStaff::getOrgId, orgId).eq(RescueStaff::getAuditStatus, STATUS_PENDING));
            }
            if (authorities.contains("resource:expert:audit")) {
                count += emergencyExpertMapper.selectCount(new LambdaQueryWrapper<EmergencyExpert>()
                        .eq(EmergencyExpert::getOrgId, orgId).eq(EmergencyExpert::getAuditStatus, STATUS_PENDING));
            }
            if (authorities.contains("resource:transport:audit")) {
                count += transportCompanyMapper.selectCount(new LambdaQueryWrapper<TransportCompany>()
                        .eq(TransportCompany::getOrgId, orgId).eq(TransportCompany::getAuditStatus, STATUS_PENDING))
                        + transportVehicleMapper.selectCount(new LambdaQueryWrapper<TransportVehicle>()
                        .eq(TransportVehicle::getOrgId, orgId).eq(TransportVehicle::getAuditStatus, STATUS_PENDING))
                        + transportDriverMapper.selectCount(new LambdaQueryWrapper<TransportDriver>()
                        .eq(TransportDriver::getOrgId, orgId).eq(TransportDriver::getAuditStatus, STATUS_PENDING));
            }
            addTodo(vo, "resource-ledger-audit", "资源台账待审核", "机构、队伍、人员、专家、运输企业、车辆与驾驶员",
                    count, "/resource/ledger");
        }
        // 物资出入库 / 调拨 / 盘点待审
        if (authorities.contains("resource:material:list")) {
            long count = 0;
            if (authorities.contains("resource:stock:approve")) {
                count += stockMoveMapper.selectCount(new LambdaQueryWrapper<ResourceStockMove>()
                        .eq(ResourceStockMove::getOrgId, orgId).eq(ResourceStockMove::getStatus, STATUS_PENDING));
            }
            if (authorities.contains("resource:transfer:approve")) {
                count += transferMapper.selectCount(new LambdaQueryWrapper<ResourceTransfer>()
                        .eq(ResourceTransfer::getOrgId, orgId).eq(ResourceTransfer::getStatus, STATUS_PENDING));
            }
            if (authorities.contains("resource:check:approve")) {
                count += stockCheckMapper.selectCount(new LambdaQueryWrapper<ResourceStockCheck>()
                        .eq(ResourceStockCheck::getOrgId, orgId).eq(ResourceStockCheck::getStatus, "DIFF_PENDING"));
            }
            addTodo(vo, "resource-stock-audit", "物资出入库/调拨/盘点待审", "审批通过后才会真正变动库存",
                    count, "/resource/materials");
            if (authorities.contains("resource:transfer:sign")) {
                long signCount = transferMapper.selectCount(new LambdaQueryWrapper<ResourceTransfer>()
                        .eq(ResourceTransfer::getToOrgId, orgId).eq(ResourceTransfer::getStatus, "OUTBOUND"));
                addTodo(vo, "resource-transfer-sign", "物资调拨待签收", "跨机构或跨仓调拨已出库，请及时确认签收",
                        signCount, "/resource/materials?tab=transfer");
            }
            if (authorities.contains("resource:check:create")) {
                long draftCount = stockCheckMapper.selectCount(new LambdaQueryWrapper<ResourceStockCheck>()
                        .eq(ResourceStockCheck::getOrgId, orgId).eq(ResourceStockCheck::getStatus, "DRAFT"));
                addTodo(vo, "resource-check-draft", "周期盘点待填报", "已生成周期盘点草稿，请核对实盘数量并提交",
                        draftCount, "/resource/materials?tab=check");
            }
        }
        // 应急预案待审核 / 待发布
        if (authorities.contains("plan:doc:list")) {
            long pending = planDocMapper.selectCount(new LambdaQueryWrapper<PlanDoc>()
                    .eq(PlanDoc::getOrgId, orgId).eq(PlanDoc::getStatus, STATUS_PENDING));
            if (authorities.contains("plan:doc:approve")) {
                addTodo(vo, "plan-doc-audit", "应急预案待审核", "审核通过后进入待发布", pending, "/plan/library");
            }
            long toPublish = planDocMapper.selectCount(new LambdaQueryWrapper<PlanDoc>()
                    .eq(PlanDoc::getOrgId, orgId).eq(PlanDoc::getStatus, "TO_PUBLISH"));
            if (authorities.contains("plan:doc:publish")) {
                addTodo(vo, "plan-doc-publish", "应急预案待发布", "审核已通过，等待发布生效", toPublish, "/plan/library");
            }
        }
        // 评估报告待确认（含草稿与待审批）
        if (authorities.contains("visual:report:confirm")
                && (authorities.contains("visual:report:list") || authorities.contains("emg:visual:report:list"))) {
            long count = reportMapper.selectCount(new LambdaQueryWrapper<Report>()
                    .eq(Report::getOrgId, orgId).in(Report::getStatus, List.of("DRAFT", "PENDING")));
            addTodo(vo, "report-confirm", "评估报告待确认", "草稿及待审批报告确认后才可作为正式成果",
                    count, "/visualization/reports?tab=report");
        }
    }

    /**
     * 评估待办严格互斥：每条草稿只归入唯一阶段桶（逾期 > 再现 > 核定 > 确认 > 评分），
     * 已确认任务不判逾期；阶段与跳转均按当前用户操作权 + 目标页菜单权过滤。
     *
     * @param vo          工作台数据
     * @param orgId       当前机构
     * @param authorities 当前权限
     */
    private void rebuildEvalTodos(WorkbenchVO vo, Long orgId, List<String> authorities) {
        List<EvalTask> drafts = evalTaskMapper.selectList(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getOrgId, orgId)
                .eq(EvalTask::getStatus, "DRAFT")
                .eq(EvalTask::getIsHistory, 0));
        LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"));

        // 目标页菜单权限与真实路径（带 ?taskId=）
        java.util.function.Function<EvalTask, String> menuPerm = task -> switch (task.getEvalType()) {
            case "SYSTEM" -> "emg:evaluation:system:list";
            case "CAPABILITY" -> "emg:evaluation:capability:list";
            case "PLAN" -> "emg:evaluation:plan:list";
            case "LOSS" -> "emg:evaluation:loss:list";
            default -> "emg:evaluation:effect:list";
        };
        java.util.function.Function<EvalTask, String> page = task -> switch (task.getEvalType()) {
            case "SYSTEM" -> "/evaluation/system";
            case "CAPABILITY" -> "/evaluation/capability";
            case "PLAN" -> "/evaluation/plan";
            case "LOSS" -> "/evaluation/loss";
            default -> "/evaluation/effect";
        };
        java.util.function.Function<EvalTask, String> link = task ->
                page.apply(task) + "?taskId=" + task.getTaskId();
        java.util.function.Predicate<EvalTask> menuAllowed = task ->
                menuPerm.apply(task) == null || authorities.contains(menuPerm.apply(task));

        List<EvalTask> overdue = new java.util.ArrayList<>();
        List<EvalTask> replay = new java.util.ArrayList<>();
        List<EvalTask> verify = new java.util.ArrayList<>();
        List<EvalTask> confirm = new java.util.ArrayList<>();
        List<EvalTask> score = new java.util.ArrayList<>();
        for (EvalTask task : drafts) {
            if (task.getDeadline() != null && task.getDeadline().isBefore(now)) {
                // 逾期桶只收当前用户有实际操作权办理的草稿，只读用户不应收到提醒
                if (canOperateTask(task, authorities)) {
                    overdue.add(task);
                }
            } else if ("EFFECT".equals(task.getEvalType()) || "LOSS".equals(task.getEvalType())) {
                if ("NONE".equals(task.getReplayStatus())
                        && authorities.contains("eval:replay:edit") && menuAllowed.test(task)) {
                    replay.add(task);
                } else if ("LOSS".equals(task.getEvalType())
                        && (("PENDING".equals(task.getCostStatus()) && authorities.contains("eval:cost:confirm"))
                        || ("PENDING".equals(task.getLossStatus()) && authorities.contains("eval:loss:confirm")))
                        && menuAllowed.test(task)) {
                    verify.add(task);
                } else if (hasReadyConclusion(task)
                        && authorities.contains("eval:task:confirm") && menuAllowed.test(task)) {
                    confirm.add(task);
                } else if (canScoreTask(task, authorities) && menuAllowed.test(task)) {
                    score.add(task);
                }
            } else if (hasReadyConclusion(task)
                    && authorities.contains("eval:task:confirm") && menuAllowed.test(task)) {
                confirm.add(task);
            } else if (canScoreTask(task, authorities) && menuAllowed.test(task)) {
                score.add(task);
            }
        }

        // 逾期跳转降级：有总览菜单走总览筛选页，否则退到首条可办理任务的详情页，二者皆无则不推
        if (!overdue.isEmpty()) {
            if (authorities.contains("emg:evaluation:overview:list")) {
                addTodo(vo, "eval-overdue", "评估任务已逾期", overdue.size() + " 条草稿任务超过截止时间",
                        overdue.size(), "/evaluation/overview?overdue=1");
            } else {
                List<EvalTask> reachable = overdue.stream().filter(menuAllowed).toList();
                if (!reachable.isEmpty()) {
                    addTodo(vo, "eval-overdue", "评估任务已逾期",
                            reachable.size() + " 条草稿任务超过截止时间", reachable.size(),
                            link.apply(reachable.get(0)));
                }
            }
        }
        replay.stream().findFirst().ifPresent(task ->
                addTodo(vo, "eval-replay", "评估待再现", "事件类评估需先完成过程再现", replay.size(), link.apply(task)));
        verify.stream().findFirst().ifPresent(task ->
                addTodo(vo, "eval-verify", "成本或损失待核定", "核定后作为评估和报告的依据",
                        verify.size(), link.apply(task)));
        confirm.stream().findFirst().ifPresent(task ->
                addTodo(vo, "eval-confirm", "评估待确认", "结论已填写，等待确认结果", confirm.size(), link.apply(task)));
        score.stream().findFirst().ifPresent(task ->
                addTodo(vo, "eval-score", "评估待评分", "草稿任务等待评分与保存", score.size(), link.apply(task)));
    }

    /** 评估结论已就绪：非空结论，LOSS 还要求成本与损失均已核定。 */
    private boolean hasReadyConclusion(EvalTask task) {
        if (task.getConclusion() == null || task.getConclusion().isBlank()) {
            return false;
        }
        if ("LOSS".equals(task.getEvalType())) {
            return "CONFIRMED".equals(task.getCostStatus()) && "CONFIRMED".equals(task.getLossStatus());
        }
        return true;
    }

    /** 当前用户是否具备该任务的评分权：LOSS 可用成本/损失编辑权替代。 */
    private boolean canScoreTask(EvalTask task, List<String> authorities) {
        if ("LOSS".equals(task.getEvalType())) {
            return authorities.contains("eval:task:score")
                    || authorities.contains("eval:cost:edit") || authorities.contains("eval:loss:edit");
        }
        return authorities.contains("eval:task:score");
    }

    /**
     * 当前用户对该任务是否具备任一可办理的操作权（逾期提醒只推给能真正办事的人）。
     */
    private boolean canOperateTask(EvalTask task, List<String> authorities) {
        if (canScoreTask(task, authorities) || authorities.contains("eval:task:confirm")) {
            return true;
        }
        if (!"EFFECT".equals(task.getEvalType()) && !"LOSS".equals(task.getEvalType())) {
            return false;
        }
        // 事件类评估还可由再现编辑、成本/损失核定岗办理
        return authorities.contains("eval:replay:edit")
                || authorities.contains("eval:cost:edit") || authorities.contains("eval:cost:confirm")
                || authorities.contains("eval:loss:edit") || authorities.contains("eval:loss:confirm");
    }

    /**
     * 填充通知。
     *
     * @param vo            工作台响应
     * @param orgId         当前机构
     * @param orgIds        可见机构
     * @param userId        当前用户
     * @param operatorOnly  是否仅本人
     * @param authorities   当前权限
     * @param now           当前时间
     * @param todayStart    今日开始
     * @param tomorrowStart 明日开始
     */
    private void fillNotices(WorkbenchVO vo, Long orgId, Set<Long> orgIds, Long userId,
                             boolean operatorOnly, List<String> authorities, LocalDateTime now,
                             LocalDateTime todayStart, LocalDateTime tomorrowStart) {
        // 站内信只取未读 3 条，避免刷屏挤掉下面的实时预警
        List<NoticeVO> notices = noticeService.list(true, 3);
        vo.setUnreadTotal(noticeService.unreadCount());
        for (NoticeVO item : notices) {
            if (vo.getNotices().size() >= NOTICE_LIMIT) {
                break;
            }
            WorkbenchVO.NoticeVO notice = new WorkbenchVO.NoticeVO();
            notice.setNoticeId(item.getNoticeId());
            notice.setTone(levelTone(item.getLevel()));
            notice.setTitle(item.getTitle());
            notice.setSub(item.getContent());
            notice.setPath(item.getBizPath());
            notice.setRead(item.isRead());
            notice.setTime(item.getCreateTime() == null ? null : item.getCreateTime().format(ITEM_TIME));
            vo.getNotices().add(notice);
        }
        long waitingCalls = authorities.contains("emg:duty:comm:list")
                ? callMapper.selectCount(new LambdaQueryWrapper<DutyCall>()
                        .in(DutyCall::getOrgId, orgIds)
                        .eq(DutyCall::getCallStatus, "WAITING")
                        .ge(DutyCall::getCallTime, todayStart)
                        .lt(DutyCall::getCallTime, tomorrowStart))
                : 0;
        if (waitingCalls > 0) {
            addNotice(vo, "warn", waitingCalls + " 通来电待登记", "来电登记后自动进入信息台账",
                    "/duty/communications");
        }
        long unclosed = authorities.contains("emg:duty:record:list")
                ? dutyRecordMapper.selectCount(visibleWrapper(orgIds, userId, operatorOnly)
                        .in(DutyRecord::getRecordStatus, OPEN_STATUSES))
                : 0;
        if (unclosed > 0) {
            addNotice(vo, "warn", unclosed + " 项未闭环事项", "办不完的事项将随交接单自动结转下一班",
                    "/duty/records");
        }
        if (vo.getShift() == null && authorities.contains("emg:duty:schedule:list")) {
            addNotice(vo, "info", "本月排班未就绪", vo.getShiftHint(), "/duty/schedule");
        }
        DutyHandover due = authorities.contains("emg:duty:handover:list")
                ? myDueHandover(orgId, userId, authorities) : null;
        if (due != null && due.getDueAt() != null) {
            boolean overdue = !due.getDueAt().isAfter(now);
            addNotice(vo, overdue ? "danger" : "warn",
                    "交接单 " + due.getHandoverNo() + (overdue ? " 已逾期" : " 即将到期"),
                    "确认截止 " + due.getDueAt().toLocalTime().withNano(0), "/duty/handovers");
        }
    }

    /**
     * 通知级别转前端语气。
     *
     * @param level INFO/WARN/DANGER
     * @return info/warn/danger
     */
    private String levelTone(String level) {
        if ("DANGER".equals(level)) {
            return "danger";
        }
        if ("WARN".equals(level)) {
            return "warn";
        }
        return "info";
    }

    /**
     * 查询当前用户需要办理且最接近截止的交接单。
     * <p>不排除本人发起/本人接班的单子，与顶部待办口径一致（已放开自审）。</p>
     *
     * @param orgId       当前机构
     * @param userId      当前用户
     * @param authorities 当前权限
     * @return 交接单，无待办时为 null
     */
    private DutyHandover myDueHandover(Long orgId, Long userId, List<String> authorities) {
        List<DutyHandover> candidates = new ArrayList<>();
        if (authorities.contains("emg:duty:handover:review")) {
            DutyHandover review = handoverMapper.selectOne(new LambdaQueryWrapper<DutyHandover>()
                    .eq(DutyHandover::getOrgId, orgId)
                    .eq(DutyHandover::getHandoverStatus, STATUS_REVIEW)
                    .isNotNull(DutyHandover::getDueAt)
                    .orderByAsc(DutyHandover::getDueAt)
                    .last("LIMIT 1"));
            if (review != null) {
                candidates.add(review);
            }
        }
        if (authorities.contains("emg:duty:handover:sign")) {
            DutyHandover sign = handoverMapper.selectOne(new LambdaQueryWrapper<DutyHandover>()
                    .eq(DutyHandover::getOrgId, orgId)
                    .eq(DutyHandover::getHandoverStatus, STATUS_PENDING)
                    .eq(DutyHandover::getIncomingLeaderId, userId)
                    .isNotNull(DutyHandover::getDueAt)
                    .orderByAsc(DutyHandover::getDueAt)
                    .last("LIMIT 1"));
            if (sign != null) {
                candidates.add(sign);
            }
        }
        return candidates.stream()
                .min(Comparator.comparing(DutyHandover::getDueAt))
                .orElse(null);
    }

    /**
     * 组装本月排班概况。
     *
     * @param schedule 当月排班
     * @return 排班概况
     */
    private WorkbenchVO.MonthPlanVO monthPlan(DutySchedule schedule) {
        WorkbenchVO.MonthPlanVO vo = new WorkbenchVO.MonthPlanVO();
        if (schedule == null) {
            vo.setStatus("NONE");
            vo.setStatusLabel("未生成");
            vo.setText("本月排班尚未生成");
            return vo;
        }
        vo.setStatus(schedule.getStatus());
        vo.setStatusLabel(STATUS_PUBLISHED.equals(schedule.getStatus()) ? "已发布" : "草稿");
        vo.setDays(YearMonth.parse(schedule.getScheduleMonth()).lengthOfMonth());
        List<DutyScheduleCell> cells = scheduleCellMapper.selectList(new LambdaQueryWrapper<DutyScheduleCell>()
                .eq(DutyScheduleCell::getScheduleId, schedule.getScheduleId()));
        vo.setGroups((int) cells.stream().map(DutyScheduleCell::getGroupId).distinct().count());
        vo.setShifts(scheduleShiftMapper.selectCount(new LambdaQueryWrapper<DutyScheduleShift>()
                .eq(DutyScheduleShift::getScheduleId, schedule.getScheduleId())).intValue());
        vo.setText(schedule.getScheduleMonth() + " · " + vo.getShifts() + " 个班次 · "
                + vo.getGroups() + " 个班组");
        return vo;
    }

    /**
     * 实体转工作台事项。
     *
     * @param entity 记录
     * @return 事项条目
     */
    private WorkbenchVO.RecordItemVO toItem(DutyRecord entity) {
        WorkbenchVO.RecordItemVO vo = new WorkbenchVO.RecordItemVO();
        vo.setRecordId(entity.getRecordId());
        vo.setRecordNo(entity.getRecordNo());
        vo.setTitle(entity.getRecordTitle());
        vo.setType(entity.getRecordType());
        vo.setTypeLabel(TYPE_LABELS.getOrDefault(entity.getRecordType(), entity.getRecordType()));
        vo.setSource(entity.getSource());
        vo.setSourceLabel(SOURCE_LABELS.getOrDefault(entity.getSource(), entity.getSource()));
        vo.setStatus(entity.getRecordStatus());
        vo.setStatusLabel(STATUS_LABELS.getOrDefault(entity.getRecordStatus(), entity.getRecordStatus()));
        vo.setOwnerName(entity.getOwnerName());
        vo.setAssigneeName(entity.getAssigneeName());
        vo.setHappenAt(entity.getHappenTime() == null ? null : entity.getHappenTime().format(ITEM_TIME));
        vo.setFocus(Boolean.TRUE.equals(entity.getFocusFlag()));
        vo.setOverdue(isOverdue(entity));
        return vo;
    }

    /**
     * 判断保障任务是否逾期。
     *
     * @param entity 记录
     * @return 是否逾期
     */
    private boolean isOverdue(DutyRecord entity) {
        if (!"ASSURANCE_TASK".equals(entity.getRecordType())
                || !OPEN_STATUSES.contains(entity.getRecordStatus())) {
            return false;
        }
        String extra = entity.getExtraFields();
        if (extra == null || extra.isBlank()) {
            return false;
        }
        try {
            Map<String, Object> fields = objectMapper.readValue(extra, new TypeReference<>() { });
            Object deadline = fields.get("taskDeadline");
            if (deadline == null) {
                return false;
            }
            LocalDateTime due = LocalDateTime.parse(deadline.toString().replace(' ', 'T'));
            return due.isBefore(LocalDateTime.now(BUSINESS_ZONE));
        } catch (Exception ex) {
            return false;
        }
    }

    /**
     * 判断班次是否覆盖当前时刻。
     *
     * @param shift 班次
     * @param time  时刻
     * @return 是否覆盖
     */
    private boolean covers(DutyShift shift, LocalTime time) {
        if (shift.getStartTime() == null || shift.getEndTime() == null) {
            return false;
        }
        if (Integer.valueOf(1).equals(shift.getCrossDay())) {
            return !time.isBefore(shift.getStartTime()) || time.isBefore(shift.getEndTime());
        }
        return !time.isBefore(shift.getStartTime()) && time.isBefore(shift.getEndTime());
    }

    /**
     * 时长文本。
     *
     * @param minutes 分钟
     * @return 文本
     */
    private String durationText(long minutes) {
        if (minutes < 60) {
            return minutes + " 分";
        }
        return (minutes / 60) + " 小时 " + (minutes % 60) + " 分";
    }

    /**
     * 当前角色描述。
     *
     * @param roles 角色
     * @return 描述
     */
    private String roleLabel(List<String> authorities) {
        if (authorities.contains("emg:duty:handover:review")) {
            return "管理员";
        }
        if (authorities.contains("emg:duty:handover:sign")) {
            return "值班长";
        }
        return "值班员";
    }

    /**
     * 组装指标。
     *
     * @param label 名称
     * @param value 数值
     * @param unit  单位
     * @param tone  语气
     * @return 指标
     */
    private WorkbenchVO.MetricVO metric(String label, long value, String unit, String tone) {
        WorkbenchVO.MetricVO vo = new WorkbenchVO.MetricVO();
        vo.setLabel(label);
        vo.setValue(value);
        vo.setUnit(unit);
        vo.setTone(tone);
        return vo;
    }

    /**
     * 追加待办，数量为 0 时跳过。
     *
     * @param vo    工作台响应
     * @param key   类型键
     * @param title 标题
     * @param sub   说明
     * @param count 数量
     * @param path  跳转路径
     */
    private void addTodo(WorkbenchVO vo, String key, String title, String sub, long count, String path) {
        if (count <= 0) {
            return;
        }
        WorkbenchVO.TodoVO todo = new WorkbenchVO.TodoVO();
        todo.setKey(key);
        todo.setTitle(title);
        todo.setSub(sub);
        todo.setCount(count);
        todo.setPath(path);
        vo.getTodos().add(todo);
    }

    /**
     * 追加通知。
     *
     * @param vo    工作台响应
     * @param tone  语气
     * @param title 标题
     * @param sub   说明
     * @param path  跳转路径
     */
    private void addNotice(WorkbenchVO vo, String tone, String title, String sub, String path) {
        if (vo.getNotices().size() >= NOTICE_LIMIT) {
            return;
        }
        WorkbenchVO.NoticeVO notice = new WorkbenchVO.NoticeVO();
        notice.setTone(tone);
        notice.setTitle(title);
        notice.setSub(sub);
        notice.setPath(path);
        vo.getNotices().add(notice);
    }

    /**
     * 构建机构范围条件。
     *
     * @param orgIds       机构ID集合
     * @param userId       当前用户
     * @param operatorOnly 是否仅本人
     * @return 查询条件
     */
    private LambdaQueryWrapper<DutyRecord> visibleWrapper(Set<Long> orgIds, Long userId, boolean operatorOnly) {
        // D-24：与信息记录页口径一致，按可见机构全量统计；「我的事项」由调用方显式按 ownerId/assigneeId 过滤
        return new LambdaQueryWrapper<DutyRecord>().in(DutyRecord::getOrgId, orgIds);
    }

    /**
     * 实体转响应。
     *
     * @param entity 实体
     * @return 响应
     */
    private DutyRecordVO toVO(DutyRecord entity) {
        DutyRecordVO vo = new DutyRecordVO();
        BeanUtil.copyProperties(entity, vo, CopyOptions.create().setIgnoreProperties("extraFields"));
        return vo;
    }

    /**
     * 获取当前用户ID。
     *
     * @return 用户ID
     */
    private Long requireUserId() {
        return SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("登录已失效"));
    }

    /**
     * 获取当前机构ID。
     *
     * @return 机构ID
     */
    private Long requireOrgId() {
        return SecurityUtils.getCurrentOrgId()
                .orElseThrow(() -> new AccessDeniedException("当前机构信息缺失"));
    }
}
