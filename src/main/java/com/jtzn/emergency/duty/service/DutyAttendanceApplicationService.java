package com.jtzn.emergency.duty.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.common.approval.ApprovalCommand;
import com.jtzn.emergency.common.approval.ApprovalEngineService;
import com.jtzn.emergency.common.approval.ApprovalInstance;
import com.jtzn.emergency.common.approval.ApprovalPort;
import com.jtzn.emergency.common.approval.ApprovalStartCommand;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.duty.entity.DutyAttendance;
import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.entity.DutyAttendanceRule;
import com.jtzn.emergency.duty.mapper.DutyAttendanceApplicationMapper;
import com.jtzn.emergency.duty.mapper.DutyAttendanceMapper;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendanceApplicationRequest;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.AuthPrincipal;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DutyAttendanceApplicationService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private final BizScope bizScope;
    private final DutyAttendanceApplicationMapper mapper;
    private final DutyAttendanceMapper attendanceMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper roleMapper;
    private final SysOrgMapper orgMapper;
    private final OrgScopeService orgScopeService;
    private final DutyConfigService configService;
    private final ApprovalPort approvalPort;
    private final NoticeService noticeService;
    private final CommonTemplateService templateService;

    @Autowired(required = false)
    private ApprovalEngineService approvalEngineService;

    /** 申请类型中文名，用于通知文案与审批留痕标题。 */
    private static final java.util.Map<String, String> TYPE_LABELS = java.util.Map.of(
            "LEAVE", "请假", "OVERTIME", "加班", "APPEAL", "异常申诉");

    public List<DutyAttendanceApplication> list(boolean team, String month) {
        AuthPrincipal actor = principal();
        if (team) requireApprover(actor);
        YearMonth period;
        try {
            period = YearMonth.parse(month);
        } catch (DateTimeParseException ex) {
            throw new ServiceException("月份格式应为 yyyy-MM");
        }
        Set<Long> orgs = team && actor.includeChildren()
                ? orgScopeService.getOrgAndDescendantIds(actor.orgId()) : Set.of(actor.orgId());
        if (orgs.isEmpty()) return List.of();
        var rows = mapper.selectList(new LambdaQueryWrapper<DutyAttendanceApplication>()
                .in(DutyAttendanceApplication::getOrgId, orgs)
                .eq(!team, DutyAttendanceApplication::getApplicantId, actor.userId())
                .ge(DutyAttendanceApplication::getCreateTime, period.atDay(1).atStartOfDay())
                .lt(DutyAttendanceApplication::getCreateTime, period.plusMonths(1).atDay(1).atStartOfDay())
                .orderByDesc(DutyAttendanceApplication::getApplicationId));
        fillNames(rows);
        return rows;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long submit(AttendanceApplicationRequest request) {
        AuthPrincipal actor = writableActor();
        SysUser applicant = userMapper.selectById(actor.userId());
        if (applicant == null || !actor.orgId().equals(applicant.getOrgId())) {
            throw new AccessDeniedException("请在本人所属机构提交申请");
        }
        var application = new DutyAttendanceApplication();
        application.setOrgId(actor.orgId());
        application.setApplicantId(actor.userId());
        application.setApplicationType(request.type());
        application.setReason(request.reason().trim());
        application.setStatus("PENDING");
        application.setCreateTime(now());
        if ("APPEAL".equals(request.type())) {
            validateAppeal(request.attendanceId(), actor);
            application.setAttendanceId(request.attendanceId());
        } else {
            if (request.startTime() == null || request.endTime() == null
                    || !request.endTime().isAfter(request.startTime())) {
                throw new ServiceException("结束时间必须晚于开始时间");
            }
            application.setStartTime(request.startTime());
            application.setEndTime(request.endTime());
            if ("OVERTIME".equals(request.type())) {
                if (orgMapper.lockDutyConfiguration(actor.orgId()) == null) {
                    throw new AccessDeniedException("当前机构不存在");
                }
                assertOvertimeWithinLimit(actor.orgId(), actor.userId(), application, null);
            } else if ("LEAVE".equals(request.type())) {
                if (orgMapper.lockDutyConfiguration(actor.orgId()) == null) {
                    throw new AccessDeniedException("当前机构不存在");
                }
                assertNoLeaveOverlap(actor.orgId(), actor.userId(), application.getStartTime(), application.getEndTime(), null);
            }
        }
        mapper.insert(application);
        if (approvalEngineService != null) {
            String title = TYPE_LABELS.getOrDefault(application.getApplicationType(), application.getApplicationType())
                    + "申请 - " + (applicant.getNickName() != null ? applicant.getNickName() : "");
            ApprovalInstance inst = approvalEngineService.startInstance(ApprovalStartCommand.builder()
                    .orgId(application.getOrgId())
                    .bizType("ATTENDANCE_APP")
                    .bizId(application.getApplicationId())
                    .bizNo("KQ-" + application.getApplicationId())
                    .bizTitle(title)
                    .applicantId(actor.userId())
                    .applicantName(applicant.getNickName())
                    .fromStatus(null)
                    .routePath("/duty/attendance?applications=1&team=1")
                    .remark(application.getReason())
                    .build());
            if (ApprovalEngineService.STATUS_PENDING.equals(inst.getStatus())) {
                notifyReviewers(application);
            }
        } else {
            writeApproval(application, "SUBMIT", null, "PENDING", null);
            notifyReviewers(application);
        }
        return application.getApplicationId();
    }

    /** 月度加班上限为 0 表示不限制；计入待审与已批准申请，防多笔并行绕过上限。 */
    private void assertOvertimeWithinLimit(Long orgId, Long applicantId, DutyAttendanceApplication application,
                                           Long excludeId) {
        int limitHours = configService.getAttendanceRule(orgId).getOvertimeMonthlyLimit();
        if (limitHours <= 0) return;
        YearMonth month = YearMonth.from(application.getStartTime());
        long occupiedMinutes = mapper.selectList(new LambdaQueryWrapper<DutyAttendanceApplication>()
                        .select(DutyAttendanceApplication::getApplicationId,
                                DutyAttendanceApplication::getStartTime, DutyAttendanceApplication::getEndTime)
                        .eq(DutyAttendanceApplication::getOrgId, orgId)
                        .eq(DutyAttendanceApplication::getApplicantId, applicantId)
                        .eq(DutyAttendanceApplication::getApplicationType, "OVERTIME")
                        .in(DutyAttendanceApplication::getStatus, "PENDING", "APPROVED")
                        .ne(excludeId != null, DutyAttendanceApplication::getApplicationId, excludeId)
                        .ge(DutyAttendanceApplication::getStartTime, month.atDay(1).atStartOfDay())
                        .lt(DutyAttendanceApplication::getStartTime, month.plusMonths(1).atDay(1).atStartOfDay()))
                .stream()
                .mapToLong(row -> Duration.between(row.getStartTime(), row.getEndTime()).toMinutes())
                .sum();
        long requested = Duration.between(application.getStartTime(), application.getEndTime()).toMinutes();
        if (occupiedMinutes + requested > limitHours * 60L) {
            throw new ServiceException("本月加班申请累计已达上限 " + limitHours + " 小时（已占 "
                    + hoursText(occupiedMinutes) + " 小时，本次 " + hoursText(requested) + " 小时）");
        }
    }

    private String hoursText(long minutes) {
        return BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }

    /** 同人同机构请假时间段不能与已有待审或已批准请假重叠。 */
    private void assertNoLeaveOverlap(Long orgId, Long applicantId, LocalDateTime start, LocalDateTime end,
                                      Long excludeId) {
        long overlap = mapper.selectCount(new LambdaQueryWrapper<DutyAttendanceApplication>()
                .eq(DutyAttendanceApplication::getOrgId, orgId)
                .eq(DutyAttendanceApplication::getApplicantId, applicantId)
                .eq(DutyAttendanceApplication::getApplicationType, "LEAVE")
                .in(DutyAttendanceApplication::getStatus, "PENDING", "APPROVED")
                .ne(excludeId != null, DutyAttendanceApplication::getApplicationId, excludeId)
                .lt(DutyAttendanceApplication::getStartTime, end)
                .gt(DutyAttendanceApplication::getEndTime, start));
        if (overlap > 0) {
            throw new ServiceException("所选请假时间段与已有待审或已批准请假重叠，请调整时间");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void withdraw(Long id) {
        AuthPrincipal actor = writableActor();
        DutyAttendanceApplication row = lockPending(id, actor.orgId());
        if (!actor.userId().equals(row.getApplicantId())) throw new AccessDeniedException("只能撤销本人申请");
        row.setStatus("WITHDRAWN");
        row.setWithdrawnAt(now());
        mapper.updateById(row);
        if (approvalEngineService != null) {
            approvalEngineService.cancelByBiz("ATTENDANCE_APP", id, "申请人撤销");
        } else {
            writeApproval(row, "WITHDRAW", "PENDING", "WITHDRAWN", null);
        }
    }

    /** 销假：已批准的请假由本人或有审批权人员撤销，并恢复对应班次考勤。 */
    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long id) {
        AuthPrincipal actor = writableActor();
        if (orgMapper.lockDutyConfiguration(actor.orgId()) == null) {
            throw new AccessDeniedException("当前机构不存在");
        }
        DutyAttendanceApplication row = mapper.selectOne(new LambdaQueryWrapper<DutyAttendanceApplication>()
                .eq(DutyAttendanceApplication::getApplicationId, id)
                .eq(DutyAttendanceApplication::getOrgId, actor.orgId())
                .last("FOR UPDATE"));
        if (row == null || !Objects.equals(row.getOrgId(), actor.orgId())) {
            throw new ServiceException("请假申请不存在或不在当前机构");
        }
        if (!"APPROVED".equals(row.getStatus()) || !"LEAVE".equals(row.getApplicationType())) {
            throw new ServiceException("只有已批准的请假可以销假");
        }
        boolean approver = SecurityUtils.hasAuthority("emg:duty:attendance:approve");
        if (!actor.userId().equals(row.getApplicantId()) && !approver) {
            throw new AccessDeniedException("只能撤销本人请假，或由有审批权限的人员办理");
        }
        if (row.getEndTime() != null && (YearMonth.from(row.getEndTime()).isBefore(YearMonth.now(BUSINESS_ZONE))
                || row.getEndTime().isBefore(LocalDateTime.now(BUSINESS_ZONE)))) {
            throw new ServiceException("已结束或历史月份的请假不可自助销假");
        }
        row.setStatus("CANCELLED");
        row.setWithdrawnAt(now());
        row.setReviewRemark(StringUtils.hasText(row.getReviewRemark())
                ? row.getReviewRemark().trim() + "（已销假）" : "已销假");
        mapper.updateById(row);
        writeApproval(row, "CANCEL", "APPROVED", "CANCELLED", "已销假");
        revertLeaveAttendance(row);
    }

    /**
     * 销假后恢复被请假覆盖的班次：有打卡记录按规则重算真实状态，无任何打卡记录直接删行回退到排班底表，
     * 严禁把落库行写成 NOT_SYNCED（否则该班次既不算出勤也不再提示补签，成为僵尸行）。
     */
    private void revertLeaveAttendance(DutyAttendanceApplication row) {
        if (row.getStartTime() == null || row.getEndTime() == null) return;
        List<DutyAttendance> targets = attendanceMapper.selectList(new LambdaQueryWrapper<DutyAttendance>()
                .eq(DutyAttendance::getOrgId, row.getOrgId())
                .eq(DutyAttendance::getUserId, row.getApplicantId())
                .eq(DutyAttendance::getAttendanceStatus, DutyAttendanceStatus.LEAVE)
                // 跨天夜班的考勤记录挂在起始日前一天，起点回退一天再由 onLeave 精确过滤
                .ge(DutyAttendance::getAttendanceDate, row.getStartTime().toLocalDate().minusDays(1))
                .le(DutyAttendance::getAttendanceDate, row.getEndTime().toLocalDate())
                .last("FOR UPDATE"));
        if (targets.isEmpty()) return;
        DutyAttendanceRule rule = configService.getAttendanceRule(row.getOrgId());
        for (DutyAttendance attendance : targets) {
            if (!DutyAttendanceStatus.onLeave(attendance.getScheduledStart(), attendance.getScheduledEnd(),
                    attendance.getAttendanceDate(), List.of(row))) {
                continue;
            }
            attendance.setExceptionHandled(0);
            attendance.setExceptionRemark(null);
            attendance.setHandledBy(null);
            attendance.setHandledTime(null);
            if (attendance.getCheckInTime() == null && attendance.getCheckOutTime() == null) {
                // 没有任何打卡痕迹：删掉请假派生行，让它自然回到排班底表待补签/待推送
                attendanceMapper.deleteById(attendance.getAttendanceId());
                continue;
            }
            DutyAttendanceStatus.Judgement judgement = DutyAttendanceStatus.judge(
                    attendance.getScheduledStart(), attendance.getScheduledEnd(),
                    attendance.getCheckInTime(), attendance.getCheckOutTime(),
                    attendance.getLateMinutes(), attendance.getEarlyMinutes(),
                    rule.getLateToleranceMinutes(), rule.getEarlyToleranceMinutes());
            attendance.setAttendanceStatus(judgement.status());
            attendance.setLateMinutes(judgement.lateMinutes());
            attendance.setEarlyMinutes(judgement.earlyMinutes());
            attendanceMapper.updateById(attendance);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void review(Long id, AttendanceApplicationRequest.Review request) {
        AuthPrincipal actor = writableActor();
        requireApprover(actor);
        if (orgMapper.lockDutyConfiguration(actor.orgId()) == null) throw new AccessDeniedException("当前机构不存在");
        DutyAttendanceApplication row = lockPending(id, actor.orgId());
        boolean approved = "APPROVED".equals(request.decision());
        ApprovalInstance handled = approvalEngineService == null ? null : (approved
                ? approvalEngineService.approveByBiz("ATTENDANCE_APP", id, request.remark())
                : approvalEngineService.rejectByBiz("ATTENDANCE_APP", id, request.remark()));
        if (handled != null) {
            return;
        }
        // 兼容升级前存量待审考勤申请
        if (!approved && !StringUtils.hasText(request.remark())) {
            throw new ServiceException("驳回必须填写审批意见");
        }
        if (approved) {
            if ("OVERTIME".equals(row.getApplicationType())) {
                assertOvertimeWithinLimit(row.getOrgId(), row.getApplicantId(), row, row.getApplicationId());
            } else if ("LEAVE".equals(row.getApplicationType())) {
                assertNoLeaveOverlap(row.getOrgId(), row.getApplicantId(),
                        row.getStartTime(), row.getEndTime(), row.getApplicationId());
            }
        }
        row.setStatus(request.decision());
        row.setReviewerId(actor.userId());
        row.setReviewRemark(StringUtils.hasText(request.remark()) ? request.remark().trim() : null);
        row.setReviewedAt(now());
        mapper.updateById(row);
        writeApproval(row, approved ? "APPROVE" : "REJECT",
                "PENDING", row.getStatus(), row.getReviewRemark());
        notifyApplicant(row);
        applyApprovedByOperator(row, actor.userId());
    }

    /** 统一审批引擎回调：考勤申请审批通过/退回/撤回。 */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalDecision(Long orgId, Long applicationId, String action, Long operatorId, String remark) {
        DutyAttendanceApplication row = mapper.selectOne(new LambdaQueryWrapper<DutyAttendanceApplication>()
                .eq(DutyAttendanceApplication::getApplicationId, applicationId)
                .eq(DutyAttendanceApplication::getOrgId, orgId)
                .last("FOR UPDATE"));
        if (row == null || !"PENDING".equals(row.getStatus())) {
            return;
        }
        if ("WITHDRAW".equals(action)) {
            row.setStatus("WITHDRAWN");
            row.setWithdrawnAt(now());
            mapper.updateById(row);
            return;
        }
        boolean approved = "APPROVE".equals(action);
        if (approved) {
            if (orgMapper.lockDutyConfiguration(row.getOrgId()) == null) {
                throw new AccessDeniedException("当前机构不存在");
            }
            if ("OVERTIME".equals(row.getApplicationType())) {
                assertOvertimeWithinLimit(row.getOrgId(), row.getApplicantId(), row, row.getApplicationId());
            } else if ("LEAVE".equals(row.getApplicationType())) {
                assertNoLeaveOverlap(row.getOrgId(), row.getApplicantId(),
                        row.getStartTime(), row.getEndTime(), row.getApplicationId());
            }
        }
        row.setStatus(approved ? "APPROVED" : "REJECTED");
        row.setReviewerId(operatorId);
        row.setReviewRemark(StringUtils.hasText(remark) ? remark.trim() : null);
        row.setReviewedAt(now());
        mapper.updateById(row);
        notifyApplicant(row);
        if (approved) {
            applyApprovedByOperator(row, operatorId);
        }
    }

    /** 审批通过后把结果落回考勤：申诉通过消掉异常，请假通过把对应班次标为请假。 */
    private void applyApprovedByOperator(DutyAttendanceApplication row, Long operatorId) {
        if (!"APPROVED".equals(row.getStatus())) return;
        boolean appeal = "APPEAL".equals(row.getApplicationType());
        boolean leave = "LEAVE".equals(row.getApplicationType());
        if (!appeal && !leave) return;
        List<DutyAttendance> targets = appeal
                ? attendanceMapper.selectList(new LambdaQueryWrapper<DutyAttendance>()
                    .eq(DutyAttendance::getAttendanceId, row.getAttendanceId()).last("FOR UPDATE"))
                : attendanceMapper.selectList(new LambdaQueryWrapper<DutyAttendance>()
                    .eq(DutyAttendance::getOrgId, row.getOrgId())
                    .eq(DutyAttendance::getUserId, row.getApplicantId())
                    .ne(DutyAttendance::getAttendanceStatus, DutyAttendanceStatus.LEAVE)
                    // 跨天夜班的考勤记录挂在前一天，起点回退一天再由 onLeave 精确匹配
                    .ge(DutyAttendance::getAttendanceDate, row.getStartTime().toLocalDate().minusDays(1))
                    .le(DutyAttendance::getAttendanceDate, row.getEndTime().toLocalDate()).last("FOR UPDATE"));
        String opinion = StringUtils.hasText(row.getReviewRemark()) ? row.getReviewRemark().trim() : null;
        String remark = appeal
                ? "申诉通过：" + (opinion == null ? "异常已核实" : opinion)
                : "请假申请已批准" + (opinion == null ? "" : "：" + opinion);
        LocalDateTime now = now();
        for (DutyAttendance attendance : targets) {
            if (leave && !DutyAttendanceStatus.onLeave(attendance.getScheduledStart(),
                    attendance.getScheduledEnd(), attendance.getAttendanceDate(), List.of(row))) {
                continue;
            }
            attendance.setExceptionHandled(1);
            attendance.setExceptionRemark(remark);
            attendance.setHandledBy(operatorId);
            attendance.setHandledTime(now);
            if (appeal) {
                attendance.setAppealPassed(1);
            }
            if (leave) {
                attendance.setAttendanceStatus(DutyAttendanceStatus.LEAVE);
                attendance.setLateMinutes(0);
                attendance.setEarlyMinutes(0);
            }
            attendanceMapper.updateById(attendance);
        }
    }

    private void validateAppeal(Long attendanceId, AuthPrincipal actor) {
        if (attendanceId == null) throw new ServiceException("请选择本人考勤异常记录");
        DutyAttendance record = attendanceMapper.selectOne(new LambdaQueryWrapper<DutyAttendance>()
                .eq(DutyAttendance::getAttendanceId, attendanceId)
                .eq(DutyAttendance::getOrgId, actor.orgId())
                .eq(DutyAttendance::getUserId, actor.userId()).last("FOR UPDATE"));
        if (record == null || !DutyAttendanceStatus.isException(record.getAttendanceStatus(),
                record.getLateMinutes(), record.getEarlyMinutes())) {
            throw new ServiceException("只能申诉本人考勤异常");
        }
        if (Integer.valueOf(1).equals(record.getMakeupFlag()) || Integer.valueOf(1).equals(record.getAppealPassed())) {
            throw new ServiceException("该考勤记录已补签或申诉通过，无需重复申诉");
        }
        if (mapper.selectCount(new LambdaQueryWrapper<DutyAttendanceApplication>()
                .eq(DutyAttendanceApplication::getAttendanceId, attendanceId)
                .in(DutyAttendanceApplication::getStatus, "PENDING", "APPROVED")) > 0) {
            throw new ServiceException("该记录已有待审批或已通过的申诉");
        }
    }

    private DutyAttendanceApplication lockPending(Long id, Long orgId) {
        var row = mapper.selectOne(new LambdaQueryWrapper<DutyAttendanceApplication>()
                .eq(DutyAttendanceApplication::getApplicationId, id)
                .eq(DutyAttendanceApplication::getOrgId, orgId).last("FOR UPDATE"));
        if (row == null || !"PENDING".equals(row.getStatus())) throw new ServiceException("申请不存在或已处理");
        return row;
    }

    private void fillNames(List<DutyAttendanceApplication> rows) {
        if (rows.isEmpty()) return;
        Set<Long> userIds = new HashSet<>();
        for (var row : rows) {
            userIds.add(row.getApplicantId());
            if (row.getReviewerId() != null) userIds.add(row.getReviewerId());
        }
        var users = userMapper.selectBatchIds(userIds).stream().collect(Collectors.toMap(SysUser::getUserId, Function.identity()));
        var orgs = orgMapper.selectBatchIds(rows.stream().map(DutyAttendanceApplication::getOrgId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(SysOrg::getOrgId, SysOrg::getOrgName));
        for (var row : rows) {
            SysUser applicant = users.get(row.getApplicantId());
            SysUser reviewer = users.get(row.getReviewerId());
            row.setApplicantName(applicant == null ? null : applicant.getNickName());
            row.setReviewerName(reviewer == null ? null : reviewer.getNickName());
            row.setOrgName(orgs.get(row.getOrgId()));
        }
    }

    private void requireApprover(AuthPrincipal actor) {
        if (!SecurityUtils.hasAuthority("emg:duty:attendance:approve")) {
            throw new AccessDeniedException("仅拥有考勤审批权限的人员可审批考勤申请");
        }
    }

    private AuthPrincipal writableActor() {
        AuthPrincipal actor = principal();
        if (actor.includeChildren()) throw new AccessDeniedException("含下级为只读范围");
        return actor;
    }

    private AuthPrincipal principal() {
        return SecurityUtils.getCurrentPrincipal().orElseThrow(() -> new AccessDeniedException("登录已失效"));
    }

    /**
     * 写统一审批留痕：历次提交、审批、撤回、销假全部可追溯，不再只留最后一条主表状态。
     *
     * @param row        申请
     * @param action     审批动作
     * @param fromStatus 动作前状态
     * @param toStatus   动作后状态
     * @param remark     审批意见
     */
    private void writeApproval(DutyAttendanceApplication row, String action, String fromStatus,
                               String toStatus, String remark) {
        ApprovalCommand cmd = ApprovalCommand.builder()
                .orgId(row.getOrgId())
                .bizType("ATTENDANCE_APP")
                .bizId(row.getApplicationId())
                .bizNo("ATT-" + row.getApplicationId())
                .bizTitle(typeLabel(row.getApplicationType()) + "申请")
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .operatorId(SecurityUtils.getCurrentUserId().orElse(null))
                .remark(remark)
                .build();
        switch (action) {
            case "SUBMIT" -> approvalPort.submit(cmd);
            case "APPROVE" -> approvalPort.approve(cmd);
            case "REJECT" -> approvalPort.reject(cmd);
            case "WITHDRAW" -> approvalPort.withdraw(cmd);
            default -> approvalPort.cancel(cmd);
        }
    }

    /** 提交申请后通知拥有考勤审批权限的人员。 */
    private void notifyReviewers(DutyAttendanceApplication row) {
        var vars = vars(row);
        String title = templateService.title(row.getOrgId(), "ATTENDANCE_APP_REVIEW", vars);
        if (!StringUtils.hasText(title)) {
            return;
        }
        noticeService.push(NoticeMessage.builder()
                .sceneCode("ATTENDANCE_APP_REVIEW")
                .orgId(row.getOrgId())
                .bizType("ATTENDANCE_APP")
                .bizId(row.getApplicationId())
                .bizPath("/duty/attendance")
                .title(title)
                .content(templateService.content(row.getOrgId(), "ATTENDANCE_APP_REVIEW", vars))
                .dedupKey("ATT_APP_REVIEW:" + row.getApplicationId())
                .receiverIds(noticeService.receiversByPermission(row.getOrgId(), "emg:duty:attendance:approve"))
                .excludeUserId(row.getApplicantId())
                .build());
    }

    /** 审批通过/驳回后立即通知申请人本人。 */
    private void notifyApplicant(DutyAttendanceApplication row) {
        var vars = vars(row);
        vars.put("result", "APPROVED".equals(row.getStatus()) ? "审批通过" : "被驳回");
        vars.put("remark", StringUtils.hasText(row.getReviewRemark()) ? row.getReviewRemark() : "无");
        String title = templateService.title(row.getOrgId(), "ATTENDANCE_APP_RESULT", vars);
        if (!StringUtils.hasText(title)) {
            return;
        }
        noticeService.push(NoticeMessage.builder()
                .sceneCode("ATTENDANCE_APP_RESULT")
                .orgId(row.getOrgId())
                .bizType("ATTENDANCE_APP")
                .bizId(row.getApplicationId())
                .bizPath("/duty/attendance")
                .title(title)
                .content(templateService.content(row.getOrgId(), "ATTENDANCE_APP_RESULT", vars))
                .dedupKey("ATT_APP_RESULT:" + row.getApplicationId() + ":" + row.getStatus())
                .receiverIds(List.of(row.getApplicantId()))
                .build());
    }

    private java.util.Map<String, String> vars(DutyAttendanceApplication row) {
        var vars = new java.util.LinkedHashMap<String, String>();
        vars.put("orgName", orgName(row.getOrgId()));
        vars.put("appType", typeLabel(row.getApplicationType()));
        vars.put("applicantName", applicantName(row.getApplicantId()));
        vars.put("startDate", row.getStartTime() == null ? "—"
                : row.getStartTime().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        vars.put("endDate", row.getEndTime() == null ? "—"
                : row.getEndTime().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        return vars;
    }

    private String typeLabel(String type) {
        return TYPE_LABELS.getOrDefault(type, type);
    }

    private String applicantName(Long userId) {
        SysUser user = userId == null ? null : userMapper.selectById(userId);
        return user == null ? "—" : user.getNickName();
    }

    private String orgName(Long orgId) {
        // 统一委托 BizScope，避免各模块重复实现机构名查询
        return bizScope.orgName(orgId);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(BUSINESS_ZONE);
    }
}
