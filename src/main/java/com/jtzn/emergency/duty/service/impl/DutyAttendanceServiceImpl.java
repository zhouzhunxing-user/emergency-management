package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.duty.entity.DutyAttendance;
import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.entity.DutyAttendanceRule;
import com.jtzn.emergency.duty.entity.DutyAttendanceSyncLog;
import com.jtzn.emergency.duty.mapper.DutyAttendanceApplicationMapper;
import com.jtzn.emergency.duty.mapper.DutyAttendanceMapper;
import com.jtzn.emergency.duty.mapper.DutyAttendanceSyncLogMapper;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendanceHandleRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendancePushRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendanceAssessmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendancePushResultVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendanceSourceStatusVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.DutyAttendanceSummaryVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.DutyAttendanceVO;
import com.jtzn.emergency.duty.service.DutyAttendanceService;
import com.jtzn.emergency.duty.service.DutyAttendanceStatus;
import com.jtzn.emergency.duty.service.DutyConfigService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.entity.IntegrationSyncLog;
import com.jtzn.emergency.integration.service.IntegrationSyncLogService;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import com.jtzn.emergency.system.service.OrgScopeService;
import com.jtzn.emergency.system.service.UserDataScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 考勤服务实现，原始考勤来自外部接口。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DutyAttendanceServiceImpl implements DutyAttendanceService {

    private static final Set<String> ALLOWED_STATUS = Set.of(
            "NORMAL", "LATE", "EARLY", "ABSENT", "LEAVE");
    private static final String NOT_SYNCED = "NOT_SYNCED";
    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Shanghai");

    private final BizScope bizScope;
    private final DutyAttendanceMapper attendanceMapper;
    private final DutyAttendanceSyncLogMapper syncLogMapper;
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final OrgScopeService orgScopeService;
    private final UserDataScope userDataScope;
    private final DutyAttendanceApplicationMapper applicationMapper;
    private final DutyConfigService configService;
    private final IntegrationSyncLogService integrationSyncLogService;

    @Value("${emergency.duty.demo-enabled:false}")
    private boolean demoEnabled;

    @Override
    public boolean canGenerateDemo() {
        return demoEnabled && !SecurityUtils.getCurrentIncludeChildren().orElse(false) && !isOperator();
    }

    /** 只补无实际考勤的已发布班次；不会写入或覆盖外部来源。 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int generateDemo(LocalDate date) {
        if (!canGenerateDemo()) {
            throw new AccessDeniedException("当前环境或权限不允许生成演示考勤");
        }
        if (date.isAfter(LocalDate.now(BUSINESS_ZONE))) {
            throw new ServiceException("不能生成未来日期的演示考勤");
        }
        Long orgId = currentOrgId();
        List<DutyAttendanceVO> existing = loadPeriod(date, date, null);
        int created = 0;
        for (DutyAttendanceVO planned : existing) {
            if (!NOT_SYNCED.equals(planned.getAttendanceStatus())) continue;
            LocalDateTime start = planned.getScheduledStart();
            LocalDateTime end = planned.getScheduledEnd();
            if (start == null || end == null || end.isAfter(LocalDateTime.now(BUSINESS_ZONE))
                    || Duration.between(start, end).toMinutes() <= 40) continue;
            int variant = Math.floorMod(planned.getPlannedKey().hashCode(), 8);
            boolean late = variant == 0;
            boolean early = variant == 1;
            boolean absent = variant == 2;
            DutyAttendance row = new DutyAttendance();
            row.setOrgId(orgId);
            row.setUserId(planned.getUserId());
            row.setExternalEmployeeNo(StringUtils.hasText(planned.getExternalEmployeeNo())
                    ? planned.getExternalEmployeeNo() : "DEMO-USER-" + planned.getUserId());
            row.setExternalRecordId("DEMO-DUTY-" + orgId + "-" + planned.getPlannedKey());
            row.setDataSource("DEMO");
            row.setAttendanceDate(date);
            row.setShiftName(planned.getShiftName());
            row.setScheduledStart(start);
            row.setScheduledEnd(end);
            row.setAttendanceStatus(absent ? "ABSENT" : late ? "LATE" : early ? "EARLY" : "NORMAL");
            row.setLateMinutes(late ? 15 : 0);
            row.setEarlyMinutes(early ? 20 : 0);
            if (!absent) {
                row.setCheckInTime(start.plusMinutes(late ? 15 : -5));
                row.setCheckOutTime(end.minusMinutes(early ? 20 : 0));
            }
            row.setWorkMinutes(absent ? 0 : Math.toIntExact(Duration.between(row.getCheckInTime(), row.getCheckOutTime()).toMinutes()));
            row.setSyncTime(LocalDateTime.now(BUSINESS_ZONE));
            row.setExceptionHandled(0);
            created += attendanceMapper.insertDemoIfAbsent(row);
        }
        return created;
    }

    @Override
    public AttendancePushResultVO ingest(AttendancePushRequest request) {
        return ingest(request, "EXTERNAL");
    }

    @Override
    public AttendancePushResultVO ingest(AttendancePushRequest request, String dataSource) {
        return ingest(request, dataSource, null);
    }

    @Override
    public AttendancePushResultVO ingest(AttendancePushRequest request, String dataSource, Long allowedOrgId) {
        String source = "IMPORT".equals(dataSource) ? "IMPORT" : "EXTERNAL";
        AttendancePushResultVO result = new AttendancePushResultVO();
        result.setBatchNo(request.getBatchNo());
        result.setTotal(request.getRecords().size());
        int success = 0;
        int index = 0;
        List<String> errors = new ArrayList<>();
        for (AttendancePushRequest.AttendancePushRecord record : request.getRecords()) {
            index++;
            try {
                ingestRecord(record, source, allowedOrgId);
                success++;
            } catch (Exception e) {
                errors.add("第 " + index + " 条（" + record.getEmployeeNo() + "）：" + e.getMessage());
            }
        }
        result.setSuccess(success);
        result.setFailed(request.getRecords().size() - success);
        String message = errors.isEmpty() ? "全部成功" : String.join("; ", errors);
        result.setMessage(message.length() > 1000 ? message.substring(0, 1000) : message);
        saveSyncLog(request.getBatchNo(), source, request.getRecords().size(), success, result.getFailed(),
                result.getMessage());
        log.info("考勤推送完成：batchNo={}，source={}，total={}，success={}，failed={}",
                request.getBatchNo(), source, result.getTotal(), success, result.getFailed());
        return result;
    }

    @Override
    public AttendanceSourceStatusVO sourceStatus() {
        AttendanceSourceStatusVO vo = new AttendanceSourceStatusVO();
        vo.setProvider("物联中台");
        vo.setDemoEnabled(demoEnabled);
        List<IntegrationSyncLog> unified = integrationSyncLogService.list(ExternalCapability.ATTENDANCE.name(), 1);
        if (!unified.isEmpty()) {
            IntegrationSyncLog log = unified.get(0);
            vo.setLastSyncTime(log.getReceivedAt());
            vo.setLastStatus(log.getStatus());
            vo.setLastMessage(log.getErrorMsg());
            return vo;
        }
        List<DutyAttendanceSyncLog> legacy = syncLogMapper.selectList(new LambdaQueryWrapper<DutyAttendanceSyncLog>()
                .orderByDesc(DutyAttendanceSyncLog::getSyncTime)
                .last("LIMIT 1"));
        if (!legacy.isEmpty()) {
            DutyAttendanceSyncLog log = legacy.get(0);
            vo.setLastSyncTime(log.getSyncTime());
            vo.setLastStatus(log.getFailedCount() == null || log.getFailedCount() == 0 ? "SUCCESS"
                    : log.getSuccessCount() == null || log.getSuccessCount() == 0 ? "FAILED" : "PARTIAL");
            vo.setLastMessage(log.getMessage());
        }
        return vo;
    }

    @Override
    public DutyAttendanceSummaryVO daily(LocalDate date) {
        if (date == null) {
            throw new ServiceException("考勤日期不能为空");
        }
        List<DutyAttendanceVO> vos = loadPeriod(date, date, null);
        DutyAttendanceSummaryVO summary = new DutyAttendanceSummaryVO();
        summary.setTotal(vos.size());
        summary.setCanGenerateDemo(canGenerateDemo());
        summary.setNormal(countStatus(vos, "NORMAL"));
        summary.setLate(countStatus(vos, "LATE"));
        summary.setEarly(countStatus(vos, "EARLY"));
        summary.setAbsent(countStatus(vos, "ABSENT"));
        summary.setLeave(countStatus(vos, "LEAVE"));
        summary.setNotSynced(countStatus(vos, NOT_SYNCED));
        summary.setPendingExceptions((int) vos.stream()
                .filter(item -> isException(item) && !Integer.valueOf(1).equals(item.getExceptionHandled()))
                .count());
        summary.setRecords(vos);
        return summary;
    }

    @Override
    public List<DutyAttendanceVO> list(String month, Long userId, String status) {
        YearMonth yearMonth = parseMonth(month);
        return loadPeriod(yearMonth.atDay(1), yearMonth.atEndOfMonth(), userId).stream()
                .filter(item -> !StringUtils.hasText(status) || status.equals(effectiveStatus(item)))
                .toList();
    }

    /** 已补签或申诉通过的行对外视为正常，保证按状态筛选与考核/台账口径一致。 */
    private String effectiveStatus(DutyAttendanceVO item) {
        if (Integer.valueOf(1).equals(item.getMakeupFlag()) || Integer.valueOf(1).equals(item.getAppealPassed())) {
            return "NORMAL";
        }
        return item.getAttendanceStatus();
    }

    @Override
    public List<DutyAttendanceVO> exceptions(String month, boolean includeHandled) {
        YearMonth yearMonth = parseMonth(month);
        return loadPeriod(yearMonth.atDay(1), yearMonth.atEndOfMonth(), null).stream()
                .filter(this::isException)
                .filter(item -> includeHandled || !Integer.valueOf(1).equals(item.getExceptionHandled()))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handle(Long attendanceId, AttendanceHandleRequest request) {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false) || isOperator()) {
            throw new AccessDeniedException("仅允许在当前机构处理考勤异常");
        }
        DutyAttendance attendance = attendanceMapper.selectOne(new LambdaQueryWrapper<DutyAttendance>()
                .eq(DutyAttendance::getAttendanceId, attendanceId)
                .eq(DutyAttendance::getOrgId, currentOrgId()).last("FOR UPDATE"));
        if (attendance == null) {
            throw new ServiceException("考勤记录不存在或不属于当前机构");
        }
        if (!DutyAttendanceStatus.isException(attendance.getAttendanceStatus(), attendance.getLateMinutes(), attendance.getEarlyMinutes())
                || Integer.valueOf(1).equals(attendance.getExceptionHandled())) {
            throw new ServiceException("该考勤不是待处理异常");
        }
        attendance.setExceptionHandled(1);
        attendance.setExceptionRemark(request.getRemark());
        attendance.setHandledBy(currentUserId());
        attendance.setHandledTime(LocalDateTime.now(BUSINESS_ZONE));
        attendanceMapper.updateById(attendance);
    }

    @Override
    public List<AttendanceAssessmentVO> assessment(String month) {
        YearMonth yearMonth = parseMonth(month);
        List<DutyAttendanceVO> records = loadPeriod(yearMonth.atDay(1), yearMonth.atEndOfMonth(), null);
        Map<Long, List<DutyAttendanceVO>> byUser = records.stream()
                .filter(item -> item.getUserId() != null)
                .collect(Collectors.groupingBy(DutyAttendanceVO::getUserId));
        BigDecimal passRate = passRate();
        List<AttendanceAssessmentVO> result = new ArrayList<>();
        byUser.forEach((userId, list) -> result.add(buildAssessment(userId, list, passRate)));
        result.sort(Comparator.comparing(AttendanceAssessmentVO::getAttendanceRate,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(AttendanceAssessmentVO::getNickName,
                        Comparator.nullsLast(Comparator.naturalOrder())));
        return result;
    }

    /** 单人月度考核汇总：应出勤含当月已结束的无打卡记录班次（不含请假与未到班）；无应出勤班次时出勤率为空并标记待统计，避免出现虚假 100%。 */
    private AttendanceAssessmentVO buildAssessment(Long userId, List<DutyAttendanceVO> list, BigDecimal passRate) {
        AttendanceAssessmentVO vo = new AttendanceAssessmentVO();
        vo.setUserId(userId);
        vo.setNickName(list.get(0).getNickName());
        vo.setOrgName(list.get(0).getOrgName());
        int normal = 0;
        int late = 0;
        int early = 0;
        int absent = 0;
        int leave = 0;
        int unrecorded = 0;
        for (DutyAttendanceVO item : list) {
            if (Integer.valueOf(1).equals(item.getAppealPassed())
                    || Integer.valueOf(1).equals(item.getMakeupFlag())) {
                normal++;
                continue;
            }
            switch (item.getAttendanceStatus()) {
                case "NORMAL" -> normal++;
                case "LATE" -> late++;
                case "EARLY" -> early++;
                case "ABSENT" -> absent++;
                case "LEAVE" -> leave++;
                case "NOT_SYNCED" -> {
                    // 仅已结束且无打卡的班次计为无打卡记录，当天未到班/进行中班次不计入
                    if ("无打卡记录".equals(item.getBusinessStatus())) {
                        unrecorded++;
                    }
                }
                default -> {
                    // 未来未到班等非已发生班次不参与考核
                }
            }
        }
        int expected = normal + late + early + absent + unrecorded;
        vo.setExpected(expected);
        vo.setNormal(normal);
        vo.setLate(late);
        vo.setEarly(early);
        vo.setAbsent(absent);
        vo.setLeave(leave);
        vo.setUnrecorded(unrecorded);
        vo.setExceptionCount(late + early + absent);
        vo.setPassRate(passRate);
        if (expected == 0) {
            vo.setAttendanceRate(null);
            vo.setAssessmentStatus("PENDING");
            vo.setPass(false);
        } else {
            BigDecimal rate = BigDecimal.valueOf(normal * 100.0 / expected).setScale(1, RoundingMode.HALF_UP);
            vo.setAttendanceRate(rate);
            boolean pass = rate.compareTo(passRate) >= 0;
            vo.setAssessmentStatus(pass ? "PASS" : "FAIL");
            vo.setPass(pass);
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void makeup(Long attendanceId, String remark) {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false) || isOperator()) {
            throw new AccessDeniedException("仅允许在当前机构办理补签");
        }
        if (!StringUtils.hasText(remark)) {
            throw new ServiceException("请填写补签说明");
        }
        DutyAttendance attendance = attendanceMapper.selectOne(new LambdaQueryWrapper<DutyAttendance>()
                .eq(DutyAttendance::getAttendanceId, attendanceId)
                .eq(DutyAttendance::getOrgId, currentOrgId()).last("FOR UPDATE"));
        if (attendance == null) {
            throw new ServiceException("考勤记录不存在或不属于当前机构");
        }
        if (Integer.valueOf(1).equals(attendance.getAppealPassed())) {
            throw new ServiceException("该记录已申诉通过，无需重复补签");
        }
        if (!DutyAttendanceStatus.isException(attendance.getAttendanceStatus(),
                attendance.getLateMinutes(), attendance.getEarlyMinutes())
                || Integer.valueOf(1).equals(attendance.getMakeupFlag())) {
            throw new ServiceException("该考勤不是待补签记录");
        }
        attendance.setMakeupFlag(1);
        attendance.setMakeupBy(currentUserId());
        attendance.setMakeupTime(LocalDateTime.now(BUSINESS_ZONE));
        attendance.setExceptionHandled(1);
        attendance.setExceptionRemark("补签：" + remark.strip());
        attendance.setHandledBy(currentUserId());
        attendance.setHandledTime(LocalDateTime.now(BUSINESS_ZONE));
        attendanceMapper.updateById(attendance);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void makeupPlanned(String plannedKey, LocalDate attendanceDate, String remark) {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false) || isOperator()) {
            throw new AccessDeniedException("仅允许在当前机构办理补签");
        }
        if (!StringUtils.hasText(plannedKey) || attendanceDate == null) {
            throw new ServiceException("缺少待补签的排班班次信息");
        }
        if (!StringUtils.hasText(remark)) {
            throw new ServiceException("请填写补签说明");
        }
        Long orgId = currentOrgId();
        orgMapper.lockDutyConfiguration(orgId);
        List<DutyAttendanceVO> period = loadPeriod(attendanceDate, attendanceDate, null);
        DutyAttendanceVO target = period.stream()
                .filter(row -> plannedKey.equals(row.getPlannedKey()) && row.getAttendanceId() == null)
                .findFirst()
                .orElseThrow(() -> new ServiceException("该班次已有考勤记录或不在当前排班中，请刷新后重试"));
        if (!NOT_SYNCED.equals(target.getAttendanceStatus())) {
            throw new ServiceException("该班次状态已变更（如已请假），无需补签");
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        if (target.getScheduledEnd() == null || !now.isAfter(target.getScheduledEnd())) {
            throw new ServiceException("班次尚未结束，暂不支持补签");
        }
        String externalId = "MAKEUP-" + orgId + "-" + plannedKey;
        if (attendanceMapper.selectCount(new LambdaQueryWrapper<DutyAttendance>()
                .eq(DutyAttendance::getExternalRecordId, externalId)) > 0) {
            throw new ServiceException("该班次已补签，请刷新页面");
        }
        DutyAttendance row = new DutyAttendance();
        row.setOrgId(orgId);
        row.setUserId(target.getUserId());
        row.setExternalEmployeeNo(StringUtils.hasText(target.getExternalEmployeeNo())
                ? target.getExternalEmployeeNo() : "EMP-" + target.getUserId());
        row.setExternalRecordId(externalId);
        row.setDataSource("MAKEUP");
        row.setAttendanceDate(attendanceDate);
        row.setShiftName(target.getShiftName());
        row.setScheduledStart(target.getScheduledStart());
        row.setScheduledEnd(target.getScheduledEnd());
        row.setAttendanceStatus("ABSENT");
        row.setLateMinutes(0);
        row.setEarlyMinutes(0);
        row.setWorkMinutes(target.getScheduledStart() != null && target.getScheduledEnd() != null
                ? Math.max(0, (int) Duration.between(target.getScheduledStart(), target.getScheduledEnd()).toMinutes()) : 0);
        row.setSyncTime(now);
        row.setMakeupFlag(1);
        row.setMakeupBy(currentUserId());
        row.setMakeupTime(now);
        row.setExceptionHandled(1);
        row.setExceptionRemark("补签：" + remark.strip());
        row.setHandledBy(currentUserId());
        row.setHandledTime(now);
        attendanceMapper.insert(row);
    }

    @Override
    public List<DutyAttendanceSyncLog> syncLogs() {
        // 接口已用 emg:duty:attendance:sync-log 鉴权，不再硬编码系统管理员角色名（自定义角色会失效）
        return syncLogMapper.selectList(new LambdaQueryWrapper<DutyAttendanceSyncLog>()
                .orderByDesc(DutyAttendanceSyncLog::getSyncTime)
                .last("LIMIT 20"));
    }

    private void ingestRecord(AttendancePushRequest.AttendancePushRecord record, String dataSource,
                              Long allowedOrgId) {
        if (!StringUtils.hasText(record.getRecordId())) {
            throw new ServiceException("记录ID为空");
        }
        if (record.getRecordId().toUpperCase(java.util.Locale.ROOT).startsWith("DEMO-DUTY-")) {
            throw new ServiceException("外部记录不能使用演示编号");
        }
        if (!StringUtils.hasText(record.getEmployeeNo())) {
            throw new ServiceException("外部工号为空");
        }
        if (record.getAttendanceDate() == null) {
            throw new ServiceException("考勤日期为空");
        }
        String pushedStatus = StringUtils.hasText(record.getStatus()) ? record.getStatus() : null;
        if (pushedStatus != null && !ALLOWED_STATUS.contains(pushedStatus)) {
            throw new ServiceException("考勤状态不正确");
        }
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getExternalEmployeeNo, record.getEmployeeNo())
                .eq(SysUser::getStatus, 1)
                .last("LIMIT 1"));
        if (user == null) {
            throw new ServiceException("外部工号未匹配到启用用户");
        }
        if (allowedOrgId != null && !Objects.equals(allowedOrgId, user.getOrgId())) {
            throw new ServiceException("该员工不属于当前机构，禁止跨机构导入");
        }
        // 已批准请假优先于外部推送，避免把请假日记成缺勤污染台账与预警
        boolean onLeave = hasApprovedLeave(user.getOrgId(), user.getUserId(),
                record.getAttendanceDate(), record.getScheduledStart(), record.getScheduledEnd());
        // 外部给了状态就信外部；没给就按本机构考勤规则（迟到/早退容忍）自己判。
        DutyAttendanceRule rule = pushedStatus == null && !onLeave ? configService.getAttendanceRule(user.getOrgId()) : null;
        DutyAttendanceStatus.Judgement judgement = pushedStatus != null || onLeave ? null
                : DutyAttendanceStatus.judge(record.getScheduledStart(), record.getScheduledEnd(),
                record.getCheckInTime(), record.getCheckOutTime(),
                record.getLateMinutes(), record.getEarlyMinutes(),
                rule.getLateToleranceMinutes(), rule.getEarlyToleranceMinutes());
        DutyAttendance entity = attendanceMapper.selectOne(new LambdaQueryWrapper<DutyAttendance>()
                .eq(DutyAttendance::getExternalRecordId, record.getRecordId())
                .last("LIMIT 1"));
        if (entity != null && !Objects.equals(entity.getOrgId(), user.getOrgId())) {
            throw new ServiceException("外部考勤流水号已被其他机构使用，禁止跨机构覆盖");
        }
        if (entity != null && allowedOrgId != null && !Objects.equals(allowedOrgId, entity.getOrgId())) {
            throw new ServiceException("外部考勤流水号已被其他机构使用，禁止跨机构覆盖");
        }
        if (entity != null && "DEMO".equals(entity.getDataSource())) {
            throw new ServiceException("外部记录不能覆盖演示原始行");
        }
        boolean insert = entity == null;
        if (insert) {
            entity = new DutyAttendance();
            entity.setExternalRecordId(record.getRecordId());
            entity.setExceptionHandled(0);
        }
        entity.setOrgId(user.getOrgId());
        entity.setUserId(user.getUserId());
        entity.setExternalEmployeeNo(record.getEmployeeNo());
        entity.setDataSource(dataSource);
        entity.setAttendanceDate(record.getAttendanceDate());
        entity.setShiftName(record.getShiftName());
        entity.setScheduledStart(record.getScheduledStart());
        entity.setScheduledEnd(record.getScheduledEnd());
        entity.setCheckInTime(record.getCheckInTime());
        entity.setCheckOutTime(record.getCheckOutTime());
        if (onLeave) {
            entity.setAttendanceStatus(DutyAttendanceStatus.LEAVE);
            entity.setLateMinutes(0);
            entity.setEarlyMinutes(0);
        } else {
            entity.setAttendanceStatus(pushedStatus != null ? pushedStatus : judgement.status());
            entity.setLateMinutes(pushedStatus != null ? Math.max(0, safe(record.getLateMinutes())) : judgement.lateMinutes());
            entity.setEarlyMinutes(pushedStatus != null ? Math.max(0, safe(record.getEarlyMinutes())) : judgement.earlyMinutes());
        }
        entity.setWorkMinutes(record.getWorkMinutes() != null ? Math.max(0, record.getWorkMinutes())
                : record.getCheckInTime() != null && record.getCheckOutTime() != null
                ? (int) Duration.between(record.getCheckInTime(), record.getCheckOutTime()).toMinutes() : 0);
        entity.setExternalUpdatedAt(record.getExternalUpdatedAt());
        entity.setSyncTime(LocalDateTime.now(BUSINESS_ZONE));
        entity.setRawPayload(record.getRawPayload());
        if (insert) {
            attendanceMapper.insert(entity);
        } else {
            attendanceMapper.updateById(entity);
        }
    }

    /** 该用户该班次时段内是否存在已批准的请假，命中时外部推送不得覆盖为缺勤。 */
    private boolean hasApprovedLeave(Long orgId, Long userId, LocalDate attendanceDate,
                                     LocalDateTime scheduledStart, LocalDateTime scheduledEnd) {
        if (orgId == null || userId == null || attendanceDate == null) {
            return false;
        }
        LocalDateTime start = scheduledStart != null ? scheduledStart : attendanceDate.atStartOfDay();
        LocalDateTime end = scheduledEnd != null ? scheduledEnd : attendanceDate.plusDays(1).atStartOfDay();
        List<DutyAttendanceApplication> leaves = applicationMapper.selectList(
                new LambdaQueryWrapper<DutyAttendanceApplication>()
                        .eq(DutyAttendanceApplication::getOrgId, orgId)
                        .eq(DutyAttendanceApplication::getApplicantId, userId)
                        .eq(DutyAttendanceApplication::getApplicationType, "LEAVE")
                        .eq(DutyAttendanceApplication::getStatus, "APPROVED")
                        .lt(DutyAttendanceApplication::getStartTime, end)
                        .gt(DutyAttendanceApplication::getEndTime, start));
        return !leaves.isEmpty();
    }

    private void saveSyncLog(String batchNo, String source, int total, int success, int failed, String message) {
        DutyAttendanceSyncLog syncLog = syncLogMapper.selectOne(new LambdaQueryWrapper<DutyAttendanceSyncLog>()
                .eq(DutyAttendanceSyncLog::getBatchNo, batchNo)
                .last("LIMIT 1"));
        boolean insert = syncLog == null;
        if (insert) {
            syncLog = new DutyAttendanceSyncLog();
            syncLog.setBatchNo(batchNo);
        }
        syncLog.setSource(source);
        syncLog.setTotalCount(total);
        syncLog.setSuccessCount(success);
        syncLog.setFailedCount(failed);
        syncLog.setMessage(message);
        syncLog.setSyncTime(LocalDateTime.now(BUSINESS_ZONE));
        if (insert) {
            syncLogMapper.insert(syncLog);
        } else {
            syncLogMapper.updateById(syncLog);
        }
    }

    private LambdaQueryWrapper<DutyAttendance> scopeWrapper() {
        LambdaQueryWrapper<DutyAttendance> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(DutyAttendance::getOrgId, readOrgIds());
        if (isOperator()) {
            wrapper.eq(DutyAttendance::getUserId, currentUserId());
        }
        return wrapper;
    }

    private Set<Long> readOrgIds() {
        Long orgId = currentOrgId();
        if (!SecurityUtils.getCurrentIncludeChildren().orElse(false)) return Set.of(orgId);
        Set<Long> ids = orgScopeService.getOrgAndDescendantIds(orgId);
        return ids.isEmpty() ? Set.of(orgId) : ids;
    }

    private List<DutyAttendanceVO> loadPeriod(LocalDate start, LocalDate end, Long userId) {
        Set<Long> orgIds = readOrgIds();
        if (isOperator() && userId != null && !userId.equals(currentUserId())) return List.of();
        Long scopedUserId = isOperator() ? currentUserId() : userId;
        List<DutyAttendanceVO> result = new ArrayList<>(preferSource(toVOList(attendanceMapper.selectList(
                new LambdaQueryWrapper<DutyAttendance>().in(DutyAttendance::getOrgId, orgIds)
                        .between(DutyAttendance::getAttendanceDate, start, end)
                        .eq(scopedUserId != null, DutyAttendance::getUserId, scopedUserId)))));
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        if (!start.isAfter(today)) {
            List<DutyAttendanceVO> planned = attendanceMapper.selectPlanned(start, end.isAfter(today) ? today : end,
                    orgIds, scopedUserId);
            Map<AttendanceDay, List<DutyAttendanceVO>> syncedByDay = result.stream()
                    .collect(Collectors.groupingBy(AttendanceDay::of));
            planned.stream().filter(row -> syncedByDay.getOrDefault(AttendanceDay.of(row), List.of()).stream()
                    .noneMatch(synced -> matchesShift(synced, row)))
                    .forEach(row -> {
                        row.setAppealPassed(0);
                        row.setMakeupFlag(0);
                        row.setBusinessStatus(businessStatus(row.getAttendanceStatus(), 0, 0,
                                row.getScheduledStart(), row.getScheduledEnd()));
                        result.add(row);
                    });
        }
        markApprovedLeave(result, orgIds, scopedUserId, start, end);
        result.sort(Comparator.comparing(DutyAttendanceVO::getAttendanceDate).reversed()
                .thenComparing(DutyAttendanceVO::getUserId)
                .thenComparing(DutyAttendanceVO::getScheduledStart, Comparator.nullsLast(Comparator.naturalOrder())));
        return result;
    }

    /**
     * 已批准请假覆盖的班次一律按请假展示：外部还没推、推成缺勤、演示数据都盖掉，
     * 保证“批了假考勤还缺勤”这种自相矛盾在任何来源下都不会出现。
     */
    private void markApprovedLeave(List<DutyAttendanceVO> rows, Set<Long> orgIds, Long scopedUserId,
                                   LocalDate start, LocalDate end) {
        Map<Long, List<DutyAttendanceApplication>> leavesByUser = applicationMapper.selectList(
                        new LambdaQueryWrapper<DutyAttendanceApplication>()
                                .select(DutyAttendanceApplication::getApplicantId, DutyAttendanceApplication::getStartTime,
                                        DutyAttendanceApplication::getEndTime)
                                .in(DutyAttendanceApplication::getOrgId, orgIds)
                                .eq(scopedUserId != null, DutyAttendanceApplication::getApplicantId, scopedUserId)
                                .eq(DutyAttendanceApplication::getApplicationType, "LEAVE")
                                .eq(DutyAttendanceApplication::getStatus, "APPROVED")
                                .lt(DutyAttendanceApplication::getStartTime, end.plusDays(2).atStartOfDay())
                                .gt(DutyAttendanceApplication::getEndTime, start.atStartOfDay()))
                .stream().collect(Collectors.groupingBy(DutyAttendanceApplication::getApplicantId));
        if (leavesByUser.isEmpty()) return;
        for (DutyAttendanceVO row : rows) {
            if (DutyAttendanceStatus.LEAVE.equals(row.getAttendanceStatus())) continue;
            if (DutyAttendanceStatus.onLeave(row.getScheduledStart(), row.getScheduledEnd(), row.getAttendanceDate(),
                    leavesByUser.getOrDefault(row.getUserId(), List.of()))) {
                row.setAttendanceStatus(DutyAttendanceStatus.LEAVE);
                row.setBusinessStatus("请假");
                row.setLateMinutes(0);
                row.setEarlyMinutes(0);
            }
        }
    }

    /** 已落库的初始化记录正常参与统计；同一班次有实际推送后优先采用推送行。 */
    static List<DutyAttendanceVO> preferSource(List<DutyAttendanceVO> rows) {
        Map<AttendanceDay, List<DutyAttendanceVO>> real = rows.stream()
                .filter(row -> !"DEMO".equals(row.getDataSource())).collect(Collectors.groupingBy(AttendanceDay::of));
        return rows.stream().filter(row -> !"DEMO".equals(row.getDataSource()) || real.getOrDefault(AttendanceDay.of(row), List.of()).stream().noneMatch(other -> matchesShift(other, row)))
                .toList();
    }

    private static boolean matchesShift(DutyAttendanceVO synced, DutyAttendanceVO planned) {
        if (synced.getScheduledStart() != null && planned.getScheduledStart() != null) {
            return synced.getScheduledStart().equals(planned.getScheduledStart());
        }
        return StringUtils.hasText(synced.getShiftName()) && synced.getShiftName().equals(planned.getShiftName());
    }

    private record AttendanceDay(Long orgId, Long userId, LocalDate date) {
        static AttendanceDay of(DutyAttendanceVO row) {
            return new AttendanceDay(row.getOrgId(), row.getUserId(), row.getAttendanceDate());
        }
    }

    private List<DutyAttendanceVO> toVOList(List<DutyAttendance> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = records.stream().map(DutyAttendance::getUserId).collect(Collectors.toSet());
        records.stream().map(DutyAttendance::getHandledBy).filter(Objects::nonNull)
                .forEach(userIds::add);
        Map<Long, SysUser> userMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getUserId, Function.identity()));
        Map<Long, SysOrg> orgs = orgMapper.selectBatchIds(records.stream().map(DutyAttendance::getOrgId)
                .collect(Collectors.toSet())).stream().collect(Collectors.toMap(SysOrg::getOrgId, Function.identity()));
        return records.stream().map(record -> {
            DutyAttendanceVO vo = new DutyAttendanceVO();
            vo.setAttendanceId(record.getAttendanceId());
            vo.setDataSource(record.getDataSource());
            vo.setOrgId(record.getOrgId());
            vo.setUserId(record.getUserId());
            vo.setExternalEmployeeNo(record.getExternalEmployeeNo());
            SysUser user = userMap.get(record.getUserId());
            vo.setNickName(user == null ? record.getExternalEmployeeNo() : user.getNickName());
            vo.setUsername(user == null ? null : user.getUsername());
            SysOrg org = orgs.get(record.getOrgId());
            vo.setOrgName(org == null ? null : org.getOrgName());
            vo.setAttendanceDate(record.getAttendanceDate());
            vo.setShiftName(record.getShiftName());
            vo.setScheduledStart(record.getScheduledStart());
            vo.setScheduledEnd(record.getScheduledEnd());
            vo.setCheckInTime(record.getCheckInTime());
            vo.setCheckOutTime(record.getCheckOutTime());
            vo.setAttendanceStatus(record.getAttendanceStatus());
            vo.setAppealPassed(record.getAppealPassed());
            vo.setMakeupFlag(record.getMakeupFlag());
            vo.setMakeupTime(record.getMakeupTime());
            vo.setBusinessStatus(businessStatus(record.getAttendanceStatus(), record.getAppealPassed(),
                    record.getMakeupFlag(), record.getScheduledStart(), record.getScheduledEnd()));
            vo.setLateMinutes(record.getLateMinutes());
            vo.setEarlyMinutes(record.getEarlyMinutes());
            vo.setWorkMinutes(record.getWorkMinutes());
            vo.setExceptionHandled(record.getExceptionHandled());
            vo.setExceptionRemark(record.getExceptionRemark());
            vo.setHandledTime(record.getHandledTime());
            SysUser handler = record.getHandledBy() == null ? null : userMap.get(record.getHandledBy());
            vo.setHandlerName(handler == null ? null : handler.getNickName());
            return vo;
        }).collect(Collectors.toList());
    }

    private boolean isException(DutyAttendanceVO vo) {
        if (Integer.valueOf(1).equals(vo.getAppealPassed()) || Integer.valueOf(1).equals(vo.getMakeupFlag())) {
            return false;
        }
        return DutyAttendanceStatus.isException(vo.getAttendanceStatus(), vo.getLateMinutes(), vo.getEarlyMinutes());
    }

    private int countStatus(List<DutyAttendanceVO> records, String status) {
        return (int) records.stream().filter(item -> {
            if (Integer.valueOf(1).equals(item.getAppealPassed())
                    || Integer.valueOf(1).equals(item.getMakeupFlag())) {
                return "NORMAL".equals(status);
            }
            return status.equals(item.getAttendanceStatus());
        }).count();
    }

    /**
     * 业务状态：未打卡班次按时间显示未到班或无打卡记录，申诉通过与已补签单独标识。
     *
     * @param status         考勤状态
     * @param appealPassed   申诉是否通过
     * @param makeupFlag     是否已补签
     * @param scheduledStart 应上班时间
     * @param scheduledEnd   应下班时间
     * @return 业务状态
     */
    private String businessStatus(String status, Integer appealPassed, Integer makeupFlag,
                                  LocalDateTime scheduledStart, LocalDateTime scheduledEnd) {
        if (Integer.valueOf(1).equals(appealPassed)) {
            return "申诉通过";
        }
        if (Integer.valueOf(1).equals(makeupFlag)) {
            return "已补签";
        }
        if (!"NOT_SYNCED".equals(status)) {
            return switch (status) {
                case "NORMAL" -> "正常";
                case "LATE" -> "迟到";
                case "EARLY" -> "早退";
                case "ABSENT" -> "缺勤";
                case "LEAVE" -> "请假";
                default -> "未到班";
            };
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        if (scheduledStart != null && now.isBefore(scheduledStart)) {
            return "未到班";
        }
        if (scheduledEnd != null && now.isAfter(scheduledEnd)) {
            return "无打卡记录";
        }
        return "未到班";
    }

    /**
     * 机构配置的考核达标线，默认 95%。
     */
    private BigDecimal passRate() {
        Integer configured = configService.getAttendanceRule().getAssessmentPassRate();
        return BigDecimal.valueOf(configured == null ? 95 : configured);
    }

    private int safe(Integer value) {
        return value == null ? 0 : value;
    }

    private YearMonth parseMonth(String month) {
        try {
            return YearMonth.parse(month);
        } catch (Exception e) {
            throw new ServiceException("考勤月份格式应为 yyyy-MM");
        }
    }

    private boolean isOperator() {
        return userDataScope.onlySelf();
    }

    private Long currentUserId() {
        return SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("登录已失效"));
    }

    private Long currentOrgId() {
        // 统一委托 BizScope
        return bizScope.currentOrgId();
    }
}
