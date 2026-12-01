package com.jtzn.emergency.duty.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.entity.DutyAttendance;
import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DutyAttendanceApplicationService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Set<String> APPROVER_ROLES = Set.of("SYS_ADMIN", "BUSINESS_ADMIN", "DUTY_LEADER");
    private final DutyAttendanceApplicationMapper mapper;
    private final DutyAttendanceMapper attendanceMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper roleMapper;
    private final SysOrgMapper orgMapper;
    private final OrgScopeService orgScopeService;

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
        }
        mapper.insert(application);
        return application.getApplicationId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void withdraw(Long id) {
        AuthPrincipal actor = writableActor();
        DutyAttendanceApplication row = lockPending(id, actor.orgId());
        if (!actor.userId().equals(row.getApplicantId())) throw new AccessDeniedException("只能撤销本人申请");
        row.setStatus("WITHDRAWN");
        row.setWithdrawnAt(now());
        mapper.updateById(row);
    }

    @Transactional(rollbackFor = Exception.class)
    public void review(Long id, AttendanceApplicationRequest.Review request) {
        AuthPrincipal actor = writableActor();
        requireApprover(actor);
        if (orgMapper.lockDutyConfiguration(actor.orgId()) == null) throw new AccessDeniedException("当前机构不存在");
        DutyAttendanceApplication row = lockPending(id, actor.orgId());
        if (actor.userId().equals(row.getApplicantId())) throw new AccessDeniedException("不能审批本人申请");
        if ("REJECTED".equals(request.decision()) && !StringUtils.hasText(request.remark())) {
            throw new ServiceException("驳回必须填写审批意见");
        }
        row.setStatus(request.decision());
        row.setReviewerId(actor.userId());
        row.setReviewRemark(StringUtils.hasText(request.remark()) ? request.remark().trim() : null);
        row.setReviewedAt(now());
        mapper.updateById(row);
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
        if (!SecurityUtils.getCurrentAuthorities().contains("emg:duty:attendance:approve")
                || roleMapper.selectRoleCodesByUserId(actor.userId()).stream().noneMatch(APPROVER_ROLES::contains)) {
            throw new AccessDeniedException("仅值班长和管理员可审批考勤申请");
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

    private LocalDateTime now() {
        return LocalDateTime.now(BUSINESS_ZONE);
    }
}
