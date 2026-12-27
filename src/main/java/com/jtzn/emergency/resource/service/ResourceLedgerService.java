package com.jtzn.emergency.resource.service;

import cn.hutool.core.io.IORuntimeException;
import cn.hutool.core.text.csv.CsvReadConfig;
import cn.hutool.core.text.csv.CsvRow;
import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.approval.ApprovalCommand;
import com.jtzn.emergency.common.approval.ApprovalPort;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.entity.DutyGroupMember;
import com.jtzn.emergency.duty.entity.DutySchedule;
import com.jtzn.emergency.duty.entity.DutyScheduleCell;
import com.jtzn.emergency.duty.mapper.DutyAttendanceApplicationMapper;
import com.jtzn.emergency.duty.mapper.DutyGroupMemberMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleCellMapper;
import com.jtzn.emergency.duty.mapper.DutyScheduleMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.resource.entity.EmergencyExpert;
import com.jtzn.emergency.resource.entity.EmergencyOrg;
import com.jtzn.emergency.resource.entity.EmergencyOrgLink;
import com.jtzn.emergency.resource.entity.RescueStaff;
import com.jtzn.emergency.resource.entity.RescueTask;
import com.jtzn.emergency.resource.entity.RescueTeam;
import com.jtzn.emergency.resource.entity.ResourceWarehouse;
import com.jtzn.emergency.resource.entity.StaffCert;
import com.jtzn.emergency.resource.entity.TransportCompany;
import com.jtzn.emergency.resource.entity.TransportDriver;
import com.jtzn.emergency.resource.entity.TransportVehicle;
import com.jtzn.emergency.resource.mapper.EmergencyExpertMapper;
import com.jtzn.emergency.resource.mapper.EmergencyOrgLinkMapper;
import com.jtzn.emergency.resource.mapper.EmergencyOrgMapper;
import com.jtzn.emergency.resource.mapper.RescueStaffMapper;
import com.jtzn.emergency.resource.mapper.RescueTaskMapper;
import com.jtzn.emergency.resource.mapper.RescueTeamMapper;
import com.jtzn.emergency.resource.mapper.StaffCertMapper;
import com.jtzn.emergency.resource.mapper.TransportCompanyMapper;
import com.jtzn.emergency.resource.mapper.TransportDriverMapper;
import com.jtzn.emergency.resource.mapper.TransportVehicleMapper;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 应急资源台账：应急机构、救援队伍与人员、专家库、运力。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceLedgerService {

    private static final Set<String> AUDIT_TYPES = Set.of("org", "team", "staff", "expert", "company", "vehicle", "driver");
    private static final List<String> ORG_IMPORT_HEADER = List.of("机构名称", "机构类型", "统一社会信用代码", "地址",
            "联系电话", "负责人", "负责人职务", "核心职能", "覆盖范围", "事件类型", "人员规模", "挂载仓库");
    private static final List<String> STAFF_HEADER = List.of("姓名", "性别", "出生年月", "联系电话", "岗位",
            "人员状态", "所属队伍", "身份证号");
    private static final List<String> VEHICLE_HEADER = List.of("车牌号", "车辆类型", "载重能力", "所属企业", "驾驶员",
            "车辆状态", "当前位置", "保险到期", "年检到期", "挂载仓库");
    private static final int MAX_IMPORT_ROWS = 200;
    /** 业务时区：台账可用性判定与导出日期统一按东八区 */
    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Shanghai");

    private final EmergencyOrgMapper orgMapper;
    private final EmergencyOrgLinkMapper orgLinkMapper;
    private final RescueTeamMapper teamMapper;
    private final RescueStaffMapper staffMapper;
    private final StaffCertMapper certMapper;
    private final RescueTaskMapper taskMapper;
    private final EmergencyExpertMapper expertMapper;
    private final TransportCompanyMapper companyMapper;
    private final TransportVehicleMapper vehicleMapper;
    private final TransportDriverMapper driverMapper;
    private final SysUserMapper userMapper;
    private final DutyAttendanceApplicationMapper attendanceApplicationMapper;
    private final DutyScheduleMapper scheduleMapper;
    private final DutyScheduleCellMapper scheduleCellMapper;
    private final DutyGroupMemberMapper groupMemberMapper;
    private final com.jtzn.emergency.duty.mapper.DutyScheduleMemberSnapshotMapper snapshotMapper;
    private final com.jtzn.emergency.duty.mapper.DutyGroupMapper groupMapper;
    private final com.jtzn.emergency.resource.mapper.ResourceWarehouseMapper warehouseMapper;
    private final ResourceSettingService settingService;
    private final ResourceSupport support;
    private final ApprovalPort approvalPort;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.jtzn.emergency.plan.service.PlanFieldCrypto fieldCrypto;

    private String encryptSensitive(String raw) {
        if (!StringUtils.hasText(raw) || fieldCrypto == null) {
            return raw;
        }
        String trimmed = raw.strip();
        return trimmed.startsWith("ENC:") ? trimmed : fieldCrypto.encrypt(trimmed);
    }

    private String decryptSensitive(String stored) {
        if (!StringUtils.hasText(stored) || fieldCrypto == null) {
            return stored;
        }
        return stored.startsWith("ENC:") ? fieldCrypto.decrypt(stored) : stored;
    }

    private String maskPhone(String phone) {
        String plain = decryptSensitive(phone);
        if (!StringUtils.hasText(plain) || plain.contains("*")) {
            return plain;
        }
        String s = plain.strip();
        if (s.length() >= 7) {
            return s.substring(0, 3) + "****" + s.substring(s.length() - 4);
        }
        return s.charAt(0) + "***";
    }

    private String maskCertNo(String no) {
        String plain = decryptSensitive(no);
        if (!StringUtils.hasText(plain) || plain.contains("*")) {
            return plain;
        }
        String s = plain.strip();
        if (s.length() >= 10) {
            return s.substring(0, 4) + "**********" + s.substring(s.length() - 4);
        }
        return s.length() >= 4 ? s.substring(0, 2) + "***" + s.substring(s.length() - 1) : "***";
    }
    private final NoticeService noticeService;
    private final CommonTemplateService templateService;
    private final org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate jdbc;

    /** 7 类台账各自的审核权限码，编辑已审记录时用于判断是否可直接保持生效。 */
    private static final java.util.Map<String, String> AUDIT_PERMISSIONS = java.util.Map.of(
            "org", "resource:org:audit",
            "team", "resource:team:audit",
            "staff", "resource:staff:audit",
            "expert", "resource:expert:audit",
            "company", "resource:transport:audit",
            "vehicle", "resource:transport:audit",
            "driver", "resource:transport:audit");

    /** 台账类型中文名，用于审核通知文案。 */
    private static final java.util.Map<String, String> LEDGER_LABELS = java.util.Map.of(
            "org", "应急机构", "team", "救援队伍", "staff", "救援人员", "expert", "应急专家",
            "company", "运输企业", "vehicle", "运输车辆", "driver", "驾驶员");

    // ------------------------------------------------------------------ 查询

    public List<EmergencyOrg> listOrgs(String keyword, String orgType, String auditStatus) {
        List<EmergencyOrg> list = orgMapper.selectList(new LambdaQueryWrapper<EmergencyOrg>()
                .in(EmergencyOrg::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(orgType), EmergencyOrg::getOrgType, orgType)
                .eq(StringUtils.hasText(auditStatus), EmergencyOrg::getAuditStatus, auditStatus)
                .orderByDesc(EmergencyOrg::getCreateTime));
        Map<Long, String> warehouseNames = warehouseNameMap(support.readableOrgIds());
        for (EmergencyOrg item : list) {
            item.setWarehouseName(item.getWarehouseId() == null
                    ? null : warehouseNames.get(item.getWarehouseId()));
        }
        String key = keyword == null ? "" : keyword.strip();
        if (key.isEmpty()) {
            return list;
        }
        return list.stream().filter(item -> contains(item.getOrgName(), key)
                || contains(item.getDuties(), key) || contains(item.getLeader(), key)
                || contains(item.getWarehouseName(), key)).toList();
    }

    public List<Map<String, Object>> listOrgLinks() {
        List<EmergencyOrgLink> links = orgLinkMapper.selectList(new LambdaQueryWrapper<EmergencyOrgLink>()
                .in(EmergencyOrgLink::getOrgId, support.readableOrgIds())
                .orderByDesc(EmergencyOrgLink::getCreateTime));
        Map<Long, String> names = orgNameMap();
        return links.stream().map(link -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("linkId", link.getLinkId());
            row.put("orgId", link.getOrgId());
            row.put("fromOrgId", link.getFromOrgId());
            row.put("toOrgId", link.getToOrgId());
            row.put("fromName", names.getOrDefault(link.getFromOrgId(), "—"));
            row.put("toName", names.getOrDefault(link.getToOrgId(), "—"));
            row.put("linkName", link.getLinkName());
            row.put("triggerCondition", link.getTriggerCondition());
            row.put("actionDesc", link.getActionDesc());
            row.put("enabled", link.getEnabled());
            return row;
        }).toList();
    }

    public List<RescueTeam> listTeams(String keyword, String teamType, String auditStatus) {
        List<RescueTeam> list = teamMapper.selectList(new LambdaQueryWrapper<RescueTeam>()
                .in(RescueTeam::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(teamType), RescueTeam::getTeamType, teamType)
                .eq(StringUtils.hasText(auditStatus), RescueTeam::getAuditStatus, auditStatus)
                .orderByDesc(RescueTeam::getCreateTime));
        Map<Long, String> orgNames = new HashMap<>();
        orgMapper.selectList(new LambdaQueryWrapper<EmergencyOrg>()
                        .in(EmergencyOrg::getOrgId, support.readableOrgIds()))
                .forEach(org -> {
                    if (org.getEmergencyOrgId() != null) {
                        orgNames.put(org.getEmergencyOrgId(), org.getOrgName());
                    }
                });
        for (RescueTeam team : list) {
            team.setEmergencyOrgName(team.getEmergencyOrgId() == null
                    ? null : orgNames.get(team.getEmergencyOrgId()));
        }
        Map<Long, String> warehouseNames = warehouseNameMap(support.readableOrgIds());
        for (RescueTeam team : list) {
            team.setWarehouseName(team.getWarehouseId() == null
                    ? null : warehouseNames.get(team.getWarehouseId()));
        }
        String key = keyword == null ? "" : keyword.strip();
        return key.isEmpty() ? list : list.stream()
                .filter(item -> contains(item.getTeamName(), key) || contains(item.getLeader(), key)
                        || contains(item.getLocation(), key) || contains(item.getWarehouseName(), key)).toList();
    }

    public List<Map<String, Object>> listStaff(Long teamId, String keyword, String certState) {
        return listStaff(teamId, keyword, certState, null);
    }

    /**
     * 人员台账查询。
     *
     * @param teamId      所属队伍，可空
     * @param keyword     关键词
     * @param certState   证书状态筛选
     * @param auditStatus 审核状态筛选，可空
     * @return 人员行
     */
    public List<Map<String, Object>> listStaff(Long teamId, String keyword, String certState, String auditStatus) {
        Set<Long> orgIds = support.readableOrgIds();
        List<RescueStaff> staff = staffMapper.selectList(new LambdaQueryWrapper<RescueStaff>()
                .in(RescueStaff::getOrgId, orgIds)
                .eq(teamId != null, RescueStaff::getTeamId, teamId)
                .eq(StringUtils.hasText(auditStatus), RescueStaff::getAuditStatus, auditStatus)
                .orderByDesc(RescueStaff::getCreateTime));
        String key = keyword == null ? "" : keyword.strip();
        if (!key.isEmpty()) {
            staff = staff.stream().filter(item -> contains(item.getStaffName(), key)
                    || contains(item.getPost(), key) || contains(item.getPhone(), key)).toList();
        }
        Map<Long, String> teamNames = teamMapper.selectList(new LambdaQueryWrapper<RescueTeam>()
                        .in(RescueTeam::getOrgId, orgIds)).stream()
                .collect(Collectors.toMap(RescueTeam::getTeamId, RescueTeam::getTeamName, (a, b) -> a));
        Map<Long, List<StaffCert>> certs = certMapper.selectList(new LambdaQueryWrapper<StaffCert>()
                        .in(StaffCert::getOrgId, orgIds)).stream()
                .collect(Collectors.groupingBy(StaffCert::getStaffId));
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        int warnDays = settingService.settingOf(support.currentOrgId()).getCertWarnDays();
        // 今日值守状态：排班快照+班次单元格 / 今日考勤 / 已发布排班，三者结合给出可解释的只读提示，
        // 彻底消除「列表显示在岗但方案生成静默排除」的双轨黑盒
        Set<Long> onDutyToday = staffOnDutyToday(orgIds, today);
        Set<Long> leaveStaffToday = staffIdsOfLeaveUsers(orgIds, today);
        Set<Long> rosteredStaff = staffInPublishedMonthRoster(orgIds, today);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (RescueStaff item : staff) {
            List<StaffCert> own = certs.getOrDefault(item.getStaffId(), List.of());
            String state = certStateOf(own, today, warnDays);
            if (StringUtils.hasText(certState)) {
                boolean matched = "WARN".equals(certState)
                        ? ("EXPIRED".equals(state) || "EXPIRING".equals(state))
                        : certState.equals(state);
                if (!matched) {
                    continue;
                }
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("staffId", item.getStaffId());
            row.put("orgId", item.getOrgId());
            row.put("teamId", item.getTeamId());
            row.put("teamName", teamNames.getOrDefault(item.getTeamId(), "—"));
            row.put("staffName", item.getStaffName());
            row.put("idCard", maskIdCard(item.getIdCard()));
            row.put("gender", item.getGender());
            row.put("birthMonth", item.getBirthMonth());
            row.put("phone", item.getPhone());
            row.put("post", item.getPost());
            row.put("staffStatus", item.getStaffStatus());
            row.put("leaveEndDate", item.getLeaveEndDate());
            row.put("leaveActive", item.getLeaveEndDate() != null && !item.getLeaveEndDate().isBefore(today));
            row.put("taskBusy", item.getTaskBusy() == null ? 0 : item.getTaskBusy());
            row.put("auditStatus", item.getAuditStatus());
            row.put("auditRemark", item.getAuditRemark());
            row.put("certState", state);
            row.put("dutyAvailabilityHint", availabilityHint(item, onDutyToday, leaveStaffToday, rosteredStaff));
            row.put("certs", own.stream().map(cert -> {
                Map<String, Object> certRow = new LinkedHashMap<>();
                certRow.put("certId", cert.getCertId());
                certRow.put("certName", cert.getCertName());
                certRow.put("certNo", cert.getCertNo());
                certRow.put("issuedDate", cert.getIssuedDate());
                certRow.put("expireDate", cert.getExpireDate());
                certRow.put("issuer", cert.getIssuer());
                certRow.put("state", certStateOf(List.of(cert), today, warnDays));
                certRow.put("daysLeft", cert.getExpireDate() == null ? null
                        : java.time.temporal.ChronoUnit.DAYS.between(today, cert.getExpireDate()));
                return certRow;
            }).toList());
            rows.add(row);
        }
        return rows;
    }

    /**
     * 今日在岗人员（按手机号关联本机构启用账号）：已发布排班快照 + 班次单元格，或今日已有考勤记录。
     *
     * @param orgIds 可读机构
     * @param today  今天
     * @return 人员ID集合
     */
    private Set<Long> staffOnDutyToday(Set<Long> orgIds, LocalDate today) {
        Set<Long> ids = new LinkedHashSet<>();
        if (orgIds.isEmpty()) {
            return ids;
        }
        try {
            var params = new org.springframework.jdbc.core.namedparam.MapSqlParameterSource()
                    .addValue("orgIds", orgIds).addValue("today", today);
            jdbc.queryForList("SELECT DISTINCT s.staff_id staffId FROM emg_resource_rescue_staff s"
                    + " INNER JOIN sys_user u ON u.org_id=s.org_id AND u.deleted=0 AND u.status=1"
                    + " AND REPLACE(TRIM(u.phone),' ','')=REPLACE(TRIM(s.phone),' ','')"
                    + " INNER JOIN emg_duty_schedule_member_snapshot m ON m.user_id=u.user_id"
                    + " INNER JOIN emg_duty_schedule sch ON sch.schedule_id=m.schedule_id"
                    + " AND sch.deleted=0 AND sch.status='PUBLISHED'"
                    + " INNER JOIN emg_duty_schedule_cell c ON c.schedule_id=m.schedule_id"
                    + " AND c.group_id=m.group_id AND c.duty_date=:today"
                    + " WHERE s.deleted=0 AND s.org_id IN (:orgIds)"
                    + " AND s.phone IS NOT NULL AND TRIM(s.phone)<>''", params)
                    .forEach(row -> addStaffId(ids, row.get("staffId")));
            jdbc.queryForList("SELECT DISTINCT s.staff_id staffId FROM emg_resource_rescue_staff s"
                    + " INNER JOIN sys_user u ON u.org_id=s.org_id AND u.deleted=0 AND u.status=1"
                    + " AND REPLACE(TRIM(u.phone),' ','')=REPLACE(TRIM(s.phone),' ','')"
                    + " INNER JOIN emg_duty_attendance a ON a.user_id=u.user_id"
                    + " AND a.attendance_date=:today AND a.deleted=0"
                    + " WHERE s.deleted=0 AND s.org_id IN (:orgIds)"
                    + " AND s.phone IS NOT NULL AND TRIM(s.phone)<>''", params)
                    .forEach(row -> addStaffId(ids, row.get("staffId")));
        } catch (RuntimeException ex) {
            log.warn("今日值守状态统计失败，降级为空", ex);
        }
        // 已批准请假人员不得标为「今日值班」
        ids.removeAll(staffIdsOfLeaveUsers(orgIds, today));
        return ids;
    }

    /**
     * 今日已批准请假的系统用户ID。
     */
    private Set<Long> approvedLeaveUserIds(Set<Long> orgIds, LocalDate today) {
        Set<Long> result = new LinkedHashSet<>();
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        attendanceApplicationMapper.selectList(new LambdaQueryWrapper<DutyAttendanceApplication>()
                        .in(DutyAttendanceApplication::getOrgId, orgIds)
                        .eq(DutyAttendanceApplication::getApplicationType, "LEAVE")
                        .eq(DutyAttendanceApplication::getStatus, "APPROVED")
                        .le(DutyAttendanceApplication::getStartTime, now)
                        .ge(DutyAttendanceApplication::getEndTime, now))
                .forEach(item -> {
                    if (item.getApplicantId() != null) {
                        result.add(item.getApplicantId());
                    }
                });
        return result;
    }

    /**
     * 今日已批准请假人员（台账人员ID）。
     */
    private Set<Long> staffIdsOfLeaveUsers(Set<Long> orgIds, LocalDate today) {
        Set<Long> leaveUsers = approvedLeaveUserIds(orgIds, today);
        return staffIdsOfUsersByPhone(orgIds, leaveUsers);
    }

    /**
     * 按手机号匹配用户与台账人员。
     */
    private Set<Long> staffIdsOfUsersByPhone(Set<Long> orgIds, Set<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return new LinkedHashSet<>();
        }
        Set<String> phones = userByPhone(orgIds).entrySet().stream()
                .filter(entry -> userIds.contains(entry.getValue()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
        if (phones.isEmpty()) {
            return new LinkedHashSet<>();
        }
        return staffMapper.selectList(new LambdaQueryWrapper<RescueStaff>()
                        .in(RescueStaff::getOrgId, orgIds)).stream()
                .filter(item -> StringUtils.hasText(item.getPhone())
                        && phones.contains(item.getPhone().strip()))
                .map(RescueStaff::getStaffId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * 当月已发布排班名单内的人员ID（台账人员ID）。
     */
    private Set<Long> staffInPublishedMonthRoster(Set<Long> orgIds, LocalDate today) {
        Set<Long> scheduleIds = scheduleMapper.selectList(new LambdaQueryWrapper<DutySchedule>()
                        .in(DutySchedule::getOrgId, orgIds)
                        .eq(DutySchedule::getStatus, "PUBLISHED")
                        .eq(DutySchedule::getScheduleMonth, YearMonth.from(today).toString())).stream()
                .map(DutySchedule::getScheduleId).collect(Collectors.toSet());
        if (scheduleIds.isEmpty()) {
            return new LinkedHashSet<>();
        }
        List<DutyScheduleCell> monthCells = scheduleCellMapper.selectList(new LambdaQueryWrapper<DutyScheduleCell>()
                .in(DutyScheduleCell::getScheduleId, scheduleIds));
        Set<Long> monthGroupIds = monthCells.stream()
                .map(DutyScheduleCell::getGroupId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (monthGroupIds.isEmpty()) {
            return new LinkedHashSet<>();
        }
        Set<Long> userIds = new LinkedHashSet<>();
        List<com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot> snapshots =
                snapshotMapper.selectList(new LambdaQueryWrapper<
                                com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot>()
                        .in(com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot::getScheduleId, scheduleIds)
                        .in(com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot::getGroupId, monthGroupIds));
        Set<Long> snapshotGroupIds = new LinkedHashSet<>();
        for (com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot snapshot : snapshots) {
            if (snapshot.getUserId() == null) {
                continue;
            }
            snapshotGroupIds.add(snapshot.getGroupId());
            userIds.add(snapshot.getUserId());
        }
        Set<Long> fallbackGroupIds = new LinkedHashSet<>(monthGroupIds);
        fallbackGroupIds.removeAll(snapshotGroupIds);
        if (!fallbackGroupIds.isEmpty()) {
            groupMemberMapper.selectList(new LambdaQueryWrapper<DutyGroupMember>()
                            .in(DutyGroupMember::getGroupId, fallbackGroupIds))
                    .forEach(member -> {
                        if (member.getUserId() != null) {
                            userIds.add(member.getUserId());
                        }
                    });
            groupMapper.selectList(new LambdaQueryWrapper<com.jtzn.emergency.duty.entity.DutyGroup>()
                            .in(com.jtzn.emergency.duty.entity.DutyGroup::getGroupId, fallbackGroupIds))
                    .forEach(group -> {
                        if (group.getLeaderId() != null) {
                            userIds.add(group.getLeaderId());
                        }
                    });
        }
        return staffIdsOfUsersByPhone(orgIds, userIds);
    }

    /**
     * 本月已发布排班的机构，用于区分「今日轮休」与「尚未排班」。
     *
     * @param orgIds 可读机构
     * @param today  今天
     * @return 机构ID集合
     */
    private Set<Long> orgsWithPublishedSchedule(Set<Long> orgIds, LocalDate today) {
        Set<Long> ids = new LinkedHashSet<>();
        if (orgIds.isEmpty()) {
            return ids;
        }
        try {
            jdbc.queryForList("SELECT DISTINCT org_id orgId FROM emg_duty_schedule"
                            + " WHERE deleted=0 AND status='PUBLISHED' AND schedule_month=:month"
                            + " AND org_id IN (:orgIds)",
                    new org.springframework.jdbc.core.namedparam.MapSqlParameterSource()
                            .addValue("orgIds", orgIds)
                            .addValue("month", java.time.YearMonth.from(today).toString()))
                    .forEach(row -> addStaffId(ids, row.get("orgId")));
        } catch (RuntimeException ex) {
            log.warn("排班发布状态统计失败，降级为空", ex);
        }
        return ids;
    }

    private void addStaffId(Set<Long> ids, Object value) {
        if (value instanceof Number number) {
            ids.add(number.longValue());
        }
    }

    /**
     * 人员今日值守提示：请假中 > 今日值班 > 今日轮休（已排班但今天没班）> 可用。
     *
     * @param item          人员
     * @param onDutyToday   今日在岗人员
     * @param scheduledOrgs 本月已发布排班的机构
     * @param today         今天
     * @return 提示文案
     */
    private String availabilityHint(RescueStaff item, Set<Long> onDutyToday, Set<Long> leaveStaffToday,
                                    Set<Long> rosteredStaff) {
        if (item.getLeaveEndDate() != null && !item.getLeaveEndDate().isBefore(LocalDate.now(BUSINESS_ZONE))) {
            return "值守请假中";
        }
        if (leaveStaffToday.contains(item.getStaffId())) {
            return "今日请假";
        }
        if (onDutyToday.contains(item.getStaffId())) {
            return "今日值班";
        }
        if (rosteredStaff.contains(item.getStaffId())) {
            return "今日轮休";
        }
        return "可用";
    }

    public List<StaffCert> listCerts(Long staffId) {
        requireReadableStaff(staffId);
        List<StaffCert> rows = certMapper.selectList(new LambdaQueryWrapper<StaffCert>()
                .eq(StaffCert::getStaffId, staffId)
                .orderByAsc(StaffCert::getExpireDate));
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        int warnDays = settingService.settingOf(support.currentOrgId()).getCertWarnDays();
        for (StaffCert cert : rows) {
            cert.setState(certStateOf(List.of(cert), today, warnDays));
            cert.setDaysLeft(cert.getExpireDate() == null ? null
                    : java.time.temporal.ChronoUnit.DAYS.between(today, cert.getExpireDate()));
            cert.setWarnDays(warnDays);
        }
        return rows;
    }

    public List<Map<String, Object>> listTasks(String status) {
        Set<Long> orgIds = support.readableOrgIds();
        List<RescueTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<RescueTask>()
                .in(RescueTask::getOrgId, orgIds)
                .eq(StringUtils.hasText(status), RescueTask::getTaskStatus, status)
                .orderByDesc(RescueTask::getCreateTime));
        Map<Long, RescueStaff> staff = staffMapper.selectList(new LambdaQueryWrapper<RescueStaff>()
                        .in(RescueStaff::getOrgId, orgIds)).stream()
                .collect(Collectors.toMap(RescueStaff::getStaffId, Function.identity(), (a, b) -> a));
        Map<Long, String> teams = teamMapper.selectList(new LambdaQueryWrapper<RescueTeam>()
                        .in(RescueTeam::getOrgId, orgIds)).stream()
                .collect(Collectors.toMap(RescueTeam::getTeamId, RescueTeam::getTeamName, (a, b) -> a));
        return tasks.stream().map(task -> {
            RescueStaff owner = staff.get(task.getStaffId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("taskId", task.getTaskId());
            row.put("orgId", task.getOrgId());
            row.put("eventType", task.getEventType());
            row.put("title", task.getTitle());
            row.put("staffId", task.getStaffId());
            row.put("staffName", owner == null ? "—" : owner.getStaffName());
            row.put("teamName", teams.getOrDefault(task.getTeamId(), "—"));
            row.put("post", task.getPost());
            row.put("taskStatus", task.getTaskStatus());
            row.put("source", task.getSource());
            row.put("eventId", task.getEventId());
            row.put("createTime", task.getCreateTime());
            return row;
        }).toList();
    }

    public List<EmergencyExpert> listExperts(String keyword, String field, String auditStatus) {
        List<EmergencyExpert> list = expertMapper.selectList(new LambdaQueryWrapper<EmergencyExpert>()
                .in(EmergencyExpert::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(field), EmergencyExpert::getField, field)
                .eq(StringUtils.hasText(auditStatus), EmergencyExpert::getAuditStatus, auditStatus)
                .orderByDesc(EmergencyExpert::getCreateTime));
        fillExpertWarehouseName(list);
        String key = keyword == null ? "" : keyword.strip();
        return key.isEmpty() ? list : list.stream().filter(item -> contains(item.getExpertName(), key)
                || contains(item.getUnit(), key) || contains(item.getField(), key)
                || contains(item.getSpecialties(), key)).toList();
    }

    /**
     * 专家库服务端分页。
     *
     * @param keyword     关键字
     * @param field       专业领域
     * @param auditStatus 审核状态
     * @param pageNum     页码
     * @param pageSize    每页数量
     * @return 分页结果
     */
    public PageResult<EmergencyExpert> pageExperts(String keyword, String field, String auditStatus,
                                                   Integer pageNum, Integer pageSize) {
        String key = keyword == null ? "" : keyword.strip();
        IPage<EmergencyExpert> page = expertMapper.selectPage(
                PageUtils.createPage(PageUtils.normalizePageNum(pageNum), PageUtils.normalizePageSize(pageSize)),
                new LambdaQueryWrapper<EmergencyExpert>()
                        .in(EmergencyExpert::getOrgId, support.readableOrgIds())
                        .eq(StringUtils.hasText(field), EmergencyExpert::getField, field)
                        .eq(StringUtils.hasText(auditStatus), EmergencyExpert::getAuditStatus, auditStatus)
                        .and(!key.isEmpty(), wrapper -> wrapper.like(EmergencyExpert::getExpertName, key)
                                .or().like(EmergencyExpert::getUnit, key)
                                .or().like(EmergencyExpert::getField, key)
                                .or().like(EmergencyExpert::getSpecialties, key))
                        .orderByDesc(EmergencyExpert::getCreateTime));
        fillExpertWarehouseName(page.getRecords());
        return PageResult.of(page);
    }

    public List<TransportCompany> listCompanies(String keyword) {
        return listCompanies(keyword, null);
    }

    /**
     * 运输企业查询。
     *
     * @param keyword     关键词
     * @param auditStatus 审核状态筛选，可空
     * @return 企业列表
     */
    public List<TransportCompany> listCompanies(String keyword, String auditStatus) {
        List<TransportCompany> list = companyMapper.selectList(new LambdaQueryWrapper<TransportCompany>()
                .in(TransportCompany::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(auditStatus), TransportCompany::getAuditStatus, auditStatus)
                .orderByDesc(TransportCompany::getCreateTime));
        String key = keyword == null ? "" : keyword.strip();
        return key.isEmpty() ? list : list.stream()
                .filter(item -> contains(item.getCompanyName(), key) || contains(item.getContact(), key)).toList();
    }

    public List<TransportVehicle> listVehicles(String keyword, String auditStatus) {
        List<TransportVehicle> list = vehicleMapper.selectList(new LambdaQueryWrapper<TransportVehicle>()
                .in(TransportVehicle::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(auditStatus), TransportVehicle::getAuditStatus, auditStatus)
                .orderByDesc(TransportVehicle::getCreateTime));
        Map<Long, String> warehouseNames = warehouseNameMap(support.readableOrgIds());
        for (TransportVehicle item : list) {
            item.setWarehouseName(item.getWarehouseId() == null
                    ? null : warehouseNames.get(item.getWarehouseId()));
        }
        String key = keyword == null ? "" : keyword.strip();
        return key.isEmpty() ? list : list.stream().filter(item -> contains(item.getPlate(), key)
                || contains(item.getVehicleType(), key) || contains(item.getDriver(), key)
                || contains(item.getWarehouseName(), key)).toList();
    }

    public List<TransportDriver> listDrivers(String keyword, String auditStatus) {
        List<TransportDriver> list = driverMapper.selectList(new LambdaQueryWrapper<TransportDriver>()
                .in(TransportDriver::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(auditStatus), TransportDriver::getAuditStatus, auditStatus)
                .orderByDesc(TransportDriver::getCreateTime));
        for (TransportDriver driver : list) {
            driver.setPhone(maskPhone(driver.getPhone()));
            driver.setLicenseNo(maskCertNo(driver.getLicenseNo()));
        }
        String key = keyword == null ? "" : keyword.strip();
        return key.isEmpty() ? list : list.stream()
                .filter(item -> contains(item.getDriverName(), key) || contains(item.getLicenseNo(), key)).toList();
    }

    // ------------------------------------------------------------------ 写入

    @Transactional(rollbackFor = Exception.class)
    public Long saveOrg(EmergencyOrg request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getOrgName())) {
            throw new ServiceException("机构名称不能为空");
        }
        if (!StringUtils.hasText(request.getOrgType())) {
            throw new ServiceException("请选择机构类型");
        }
        EmergencyOrg entity;
        if (request.getEmergencyOrgId() == null) {
            validateMountWarehouse(request.getWarehouseId(), null);
            entity = request;
            entity.setOrgId(support.currentOrgId());
            entity.setAuditStatus(auditStatusOnCreate("org"));
            entity.setAuditRemark(null);
            entity.setDataSource("MANUAL");
            orgMapper.insert(entity);
            afterCreateAudit("org", entity.getEmergencyOrgId(), entity.getAuditStatus(), entity.getOrgName());
            log.info("新增应急机构：orgId={}，id={}", entity.getOrgId(), entity.getEmergencyOrgId());
            return entity.getEmergencyOrgId();
        }
        entity = requireOrg(request.getEmergencyOrgId());
        validateMountWarehouse(request.getWarehouseId(), entity.getWarehouseId());
        // 显式 set 全量可空字段：updateById 会忽略 null，导致挂载仓库/地址等清不掉；
        // 经纬度已收敛到仓库锚点，编辑不再覆盖历史坐标列
        orgMapper.update(null, new LambdaUpdateWrapper<EmergencyOrg>()
                .eq(EmergencyOrg::getEmergencyOrgId, entity.getEmergencyOrgId())
                .set(EmergencyOrg::getWarehouseId, request.getWarehouseId())
                .set(EmergencyOrg::getOrgName, request.getOrgName())
                .set(EmergencyOrg::getOrgType, request.getOrgType())
                .set(EmergencyOrg::getCreditCode, request.getCreditCode())
                .set(EmergencyOrg::getAddress, request.getAddress())
                .set(EmergencyOrg::getPhone, request.getPhone())
                .set(EmergencyOrg::getLeader, request.getLeader())
                .set(EmergencyOrg::getLeaderTitle, request.getLeaderTitle())
                .set(EmergencyOrg::getDuties, request.getDuties())
                .set(EmergencyOrg::getCoverage, request.getCoverage())
                .set(EmergencyOrg::getEventTypes, request.getEventTypes())
                .set(EmergencyOrg::getStaffCount, request.getStaffCount())
                .set(EmergencyOrg::getAuditStatus, auditStatusOnEdit("org", entity.getAuditStatus()))
                .set(EmergencyOrg::getAuditRemark, null));
        recordAutoRecheck("org", entity.getEmergencyOrgId(), entity.getAuditStatus(), entity.getOrgName());
        return entity.getEmergencyOrgId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteOrg(Long id) {
        support.assertLocalWrite();
        requireOrg(id);
        long linked = orgLinkMapper.selectCount(new LambdaQueryWrapper<EmergencyOrgLink>()
                .eq(EmergencyOrgLink::getFromOrgId, id)
                .or().eq(EmergencyOrgLink::getToOrgId, id));
        if (linked > 0) {
            throw new ServiceException("该应急机构存在关联协同关系，请先删除相关协同关系后再删除");
        }
        long teamCount = teamMapper.selectCount(new LambdaQueryWrapper<RescueTeam>()
                .eq(RescueTeam::getEmergencyOrgId, id));
        if (teamCount > 0) {
            throw new ServiceException("该应急机构下还有关联救援队伍，请先调整队伍归属后再删除");
        }
        orgMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveOrgLink(EmergencyOrgLink request) {
        support.assertLocalWrite();
        if (request.getFromOrgId() == null || request.getToOrgId() == null) {
            throw new ServiceException("请选择协同双方机构");
        }
        if (Objects.equals(request.getFromOrgId(), request.getToOrgId())) {
            throw new ServiceException("协同双方不能是同一机构");
        }
        requireOrg(request.getFromOrgId());
        requireOrg(request.getToOrgId());
        if (request.getLinkId() == null) {
            request.setOrgId(support.currentOrgId());
            orgLinkMapper.insert(request);
            return request.getLinkId();
        }
        EmergencyOrgLink entity = orgLinkMapper.selectById(request.getLinkId());
        if (entity == null || !support.readableOrgIds().contains(entity.getOrgId())) {
            throw new ServiceException("协同关系不存在");
        }
        request.setOrgId(entity.getOrgId());
        orgLinkMapper.updateById(request);
        return request.getLinkId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteOrgLink(Long id) {
        support.assertLocalWrite();
        EmergencyOrgLink entity = orgLinkMapper.selectById(id);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("协同关系不存在或无权操作");
        }
        orgLinkMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveTeam(RescueTeam request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getTeamName())) {
            throw new ServiceException("队伍名称不能为空");
        }
        if (request.getEmergencyOrgId() != null) {
            requireOrg(request.getEmergencyOrgId());
        }
        if (request.getTeamId() == null) {
            validateMountWarehouse(request.getWarehouseId(), null);
            request.setOrgId(support.currentOrgId());
            request.setAuditStatus(auditStatusOnCreate("team"));
            request.setAuditRemark(null);
            teamMapper.insert(request);
            afterCreateAudit("team", request.getTeamId(), request.getAuditStatus(), request.getTeamName());
            return request.getTeamId();
        }
        RescueTeam entity = requireTeam(request.getTeamId());
        validateMountWarehouse(request.getWarehouseId(), entity.getWarehouseId());
        teamMapper.update(null, new LambdaUpdateWrapper<RescueTeam>()
                .eq(RescueTeam::getTeamId, entity.getTeamId())
                .set(RescueTeam::getWarehouseId, request.getWarehouseId())
                .set(RescueTeam::getTeamName, request.getTeamName())
                .set(RescueTeam::getTeamType, request.getTeamType())
                .set(RescueTeam::getPeopleCount, request.getPeopleCount())
                .set(RescueTeam::getLeader, request.getLeader())
                .set(RescueTeam::getPhone, request.getPhone())
                .set(RescueTeam::getLocation, request.getLocation())
                .set(RescueTeam::getEventTypes, request.getEventTypes())
                .set(RescueTeam::getEquipment, request.getEquipment())
                .set(RescueTeam::getExpertNames, request.getExpertNames())
                .set(RescueTeam::getTechLevel, request.getTechLevel())
                .set(RescueTeam::getTeamStatus, request.getTeamStatus())
                .set(RescueTeam::getEmergencyOrgId, request.getEmergencyOrgId())
                .set(RescueTeam::getAuditStatus, auditStatusOnEdit("team", entity.getAuditStatus()))
                .set(RescueTeam::getAuditRemark, null));
        recordAutoRecheck("team", entity.getTeamId(), entity.getAuditStatus(), entity.getTeamName());
        return entity.getTeamId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteTeam(Long id) {
        support.assertLocalWrite();
        requireTeam(id);
        long staffCount = staffMapper.selectCount(new LambdaQueryWrapper<RescueStaff>()
                .eq(RescueStaff::getTeamId, id));
        if (staffCount > 0) {
            throw new ServiceException("该队伍下还有人员，请先调整人员归属");
        }
        teamMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveStaff(RescueStaff request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getStaffName())) {
            throw new ServiceException("人员姓名不能为空");
        }
        boolean maskedIdCard = request.getIdCard() != null && request.getIdCard().contains("*");
        if (request.getStaffId() == null && maskedIdCard) {
            throw new ServiceException("请填写完整身份证号");
        }
        if (!maskedIdCard && StringUtils.hasText(request.getIdCard())) {
            String idCard = request.getIdCard().strip();
            long duplicate = staffMapper.selectCount(new LambdaQueryWrapper<RescueStaff>()
                    .eq(RescueStaff::getIdCard, idCard)
                    .ne(request.getStaffId() != null, RescueStaff::getStaffId, request.getStaffId()));
            if (duplicate > 0) {
                throw new ServiceException("身份证号已存在，请核对后重试");
            }
            request.setIdCard(idCard);
        }
        if (request.getTeamId() != null) {
            requireTeam(request.getTeamId());
        }
        if (request.getStaffId() == null) {
            request.setOrgId(support.currentOrgId());
            request.setAuditStatus(auditStatusOnCreate("staff"));
            request.setAuditRemark(null);
            request.setDataSource("MANUAL");
            request.setTaskBusy(0);
            staffMapper.insert(request);
            afterCreateAudit("staff", request.getStaffId(), request.getAuditStatus(), request.getStaffName());
            return request.getStaffId();
        }
        RescueStaff entity = requireStaff(request.getStaffId());
        // 未传、空白或脱敏占位均保留原身份证，避免编辑其他字段时把身份证清空或把展示用的 **** 写进库
        String idCard = maskedIdCard || !StringUtils.hasText(request.getIdCard())
                ? entity.getIdCard() : request.getIdCard().strip();
        // 显式 set 可置空字段；taskBusy 保留原值，不允许通过编辑接口手工改占用状态
        staffMapper.update(null, new LambdaUpdateWrapper<RescueStaff>()
                .eq(RescueStaff::getStaffId, entity.getStaffId())
                .set(RescueStaff::getTeamId, request.getTeamId())
                .set(RescueStaff::getStaffName, request.getStaffName())
                .set(RescueStaff::getIdCard, idCard)
                .set(RescueStaff::getGender, request.getGender())
                .set(RescueStaff::getBirthMonth, request.getBirthMonth())
                .set(RescueStaff::getPhone, request.getPhone())
                .set(RescueStaff::getPost, request.getPost())
                .set(RescueStaff::getStaffStatus, request.getStaffStatus())
                .set(RescueStaff::getLeaveEndDate, request.getLeaveEndDate())
                .set(RescueStaff::getAuditStatus, auditStatusOnEdit("staff", entity.getAuditStatus()))
                .set(RescueStaff::getAuditRemark, null));
        recordAutoRecheck("staff", entity.getStaffId(), entity.getAuditStatus(), entity.getStaffName());
        return entity.getStaffId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteStaff(Long id) {
        support.assertLocalWrite();
        requireStaff(id);
        long activeTasks = taskMapper.selectCount(new LambdaQueryWrapper<RescueTask>()
                .eq(RescueTask::getStaffId, id)
                .in(RescueTask::getTaskStatus, List.of("PENDING", "ACCEPTED")));
        if (activeTasks > 0) {
            throw new ServiceException("该人员还有未完成任务，不能删除");
        }
        certMapper.delete(new LambdaQueryWrapper<StaffCert>().eq(StaffCert::getStaffId, id));
        staffMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveCert(StaffCert request) {
        support.assertLocalWrite();
        if (request.getStaffId() == null) {
            throw new ServiceException("请选择人员");
        }
        RescueStaff staff = requireStaff(request.getStaffId());
        if (!StringUtils.hasText(request.getCertName())) {
            throw new ServiceException("资质名称不能为空");
        }
        request.setOrgId(staff.getOrgId());
        if (request.getCertId() == null) {
            certMapper.insert(request);
            return request.getCertId();
        }
        StaffCert entity = certMapper.selectById(request.getCertId());
        if (entity == null || !Objects.equals(entity.getStaffId(), request.getStaffId())) {
            throw new ServiceException("资质记录不存在");
        }
        certMapper.updateById(request);
        return request.getCertId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteCert(Long id) {
        support.assertLocalWrite();
        StaffCert entity = certMapper.selectById(id);
        if (entity == null) {
            throw new ServiceException("资质记录不存在");
        }
        requireStaff(entity.getStaffId());
        certMapper.deleteById(id);
    }

    /**
     * 统一救援人员可用性过滤：排除未审核、休假/培训、离岗期、任务占用、值班请假及已纳入值班排班但当日轮休人员。
     * 未纳入值班排班表的专职救援队员不受排班过滤误杀。
     *
     * @param orgIds 机构范围
     * @param today  基准日期
     * @return 可用人员列表（在岗优先于备勤）
     */
    public List<RescueStaff> listAvailableStaff(Set<Long> orgIds, LocalDate today) {
        if (orgIds == null || orgIds.isEmpty()) {
            return List.of();
        }
        LocalDate baseDate = today == null ? LocalDate.now(BUSINESS_ZONE) : today;
        List<RescueStaff> staff = staffMapper.selectList(new LambdaQueryWrapper<RescueStaff>()
                .in(RescueStaff::getOrgId, orgIds)
                .eq(RescueStaff::getAuditStatus, "APPROVED")
                .notIn(RescueStaff::getStaffStatus, List.of("LEAVE", "TRAINING"))
                .and(wrapper -> wrapper.isNull(RescueStaff::getLeaveEndDate)
                        .or().lt(RescueStaff::getLeaveEndDate, baseDate))
                .and(wrapper -> wrapper.isNull(RescueStaff::getTaskBusy)
                        .or().eq(RescueStaff::getTaskBusy, 0)));
        if (staff.isEmpty()) {
            return List.of();
        }
        Set<Long> busyStaffIds = taskMapper.selectList(new LambdaQueryWrapper<RescueTask>()
                        .in(RescueTask::getOrgId, orgIds)
                        .in(RescueTask::getTaskStatus, List.of("PENDING", "ACCEPTED"))).stream()
                .map(RescueTask::getStaffId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, Long> userByPhone = userByPhone(orgIds);
        Set<Long> dutyUnavailable = dutyUnavailableUserIds(orgIds, baseDate);
        List<RescueStaff> available = new ArrayList<>();
        for (RescueStaff item : staff) {
            if (busyStaffIds.contains(item.getStaffId())) {
                continue;
            }
            Long userId = StringUtils.hasText(item.getPhone()) ? userByPhone.get(item.getPhone()) : null;
            if (userId != null && dutyUnavailable.contains(userId)) {
                continue;
            }
            available.add(item);
        }
        available.sort(Comparator.comparingInt((RescueStaff s) -> "ON_DUTY".equals(s.getStaffStatus()) ? 0 : 1)
                .thenComparing(RescueStaff::getStaffId));
        return available;
    }

    /**
     * 获取指定机构当前可用救援人员，供预案处置方案选人复用统一口径。
     *
     * @param orgId 机构ID
     * @return 可用人员列表
     */
    public List<RescueStaff> availableStaffForOrg(Long orgId) {
        if (orgId == null) {
            return List.of();
        }
        return listAvailableStaff(Set.of(orgId), LocalDate.now(BUSINESS_ZONE));
    }

    /**
     * 应急事件执行处置时占用方案中的救援人员，幂等写入来源为 PLAN 的人员任务。
     *
     * @param orgId      机构ID
     * @param eventId    事件ID
     * @param eventType  事件类型
     * @param eventTitle 事件标题
     * @param staffIds   人员ID集合
     */
    @Transactional(rollbackFor = Exception.class)
    public void occupyStaffForEvent(Long orgId, Long eventId, String eventType, String eventTitle,
                                    List<Long> staffIds) {
        if (orgId == null || eventId == null || staffIds == null || staffIds.isEmpty()) {
            return;
        }
        Set<Long> existingStaff = taskMapper.selectList(new LambdaQueryWrapper<RescueTask>()
                        .eq(RescueTask::getEventId, eventId)
                        .in(RescueTask::getTaskStatus, List.of("PENDING", "ACCEPTED"))).stream()
                .map(RescueTask::getStaffId).filter(Objects::nonNull).collect(Collectors.toSet());
        String title = "事件处置：" + (StringUtils.hasText(eventTitle) ? eventTitle.strip() : ("#" + eventId));
        String type = StringUtils.hasText(eventType) ? eventType.strip() : "应急处置";
        for (Long staffId : new LinkedHashSet<>(staffIds)) {
            if (staffId == null || existingStaff.contains(staffId)) {
                continue;
            }
            RescueStaff staff = staffMapper.selectById(staffId);
            if (staff == null || !orgId.equals(staff.getOrgId())) {
                continue;
            }
            // 占用前逐一校验可用性，避免把休假/培训/离岗/已占用人员排进处置方案
            assertStaffAvailable(staff, eventId);
            RescueTask task = new RescueTask();
            task.setOrgId(orgId);
            task.setEventId(eventId);
            task.setEventType(type);
            task.setTitle(title);
            task.setStaffId(staff.getStaffId());
            task.setTeamId(staff.getTeamId());
            task.setPost(staff.getPost());
            task.setTaskStatus("ACCEPTED");
            task.setSource("PLAN");
            taskMapper.insert(task);
            staff.setTaskBusy(1);
            staffMapper.updateById(staff);
        }
    }

    /**
     * 人员可用性 + 占用冲突守卫：已审、非休假/培训、不在离岗期、且无其他事件在途任务。
     *
     * @param staff   人员
     * @param eventId 当前事件ID（同事件重复占用视为幂等，不算冲突）
     */
    private void assertStaffAvailable(RescueStaff staff, Long eventId) {
        String status = String.valueOf(staff.getStaffStatus());
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        boolean onLeave = staff.getLeaveEndDate() != null && !staff.getLeaveEndDate().isBefore(today);
        if (!"APPROVED".equals(staff.getAuditStatus())
                || "LEAVE".equals(status) || "TRAINING".equals(status) || onLeave) {
            throw new ServiceException("人员「" + staff.getStaffName()
                    + "」当前不可用或已被其他任务占用，请调整处置方案");
        }
        long busy = taskMapper.selectCount(new LambdaQueryWrapper<RescueTask>()
                .eq(RescueTask::getStaffId, staff.getStaffId())
                .in(RescueTask::getTaskStatus, List.of("PENDING", "ACCEPTED"))
                .and(wrapper -> wrapper.isNull(RescueTask::getEventId)
                        .or().ne(RescueTask::getEventId, eventId)));
        if (busy > 0) {
            throw new ServiceException("人员「" + staff.getStaffName()
                    + "」当前不可用或已被其他任务占用，请调整处置方案");
        }
    }

    /**
     * 应急事件闭环或作废时释放该事件占用的救援人员（仅当该人员无其他未完成任务时置空闲）。
     *
     * @param eventId      事件ID
     * @param targetStatus 结束状态（COMPLETED 或 CANCELLED）
     */
    @Transactional(rollbackFor = Exception.class)
    public void releaseStaffForEvent(Long eventId, String targetStatus) {
        if (eventId == null) {
            return;
        }
        String finalStatus = "CANCELLED".equals(targetStatus) ? "CANCELLED" : "COMPLETED";
        List<RescueTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<RescueTask>()
                .eq(RescueTask::getEventId, eventId)
                .in(RescueTask::getTaskStatus, List.of("PENDING", "ACCEPTED")));
        if (tasks.isEmpty()) {
            return;
        }
        Set<Long> affectedStaffIds = new LinkedHashSet<>();
        for (RescueTask task : tasks) {
            task.setTaskStatus(finalStatus);
            taskMapper.updateById(task);
            if (task.getStaffId() != null) {
                affectedStaffIds.add(task.getStaffId());
            }
        }
        for (Long staffId : affectedStaffIds) {
            refreshStaffBusyFlag(staffId);
        }
    }

    /**
     * 事件类型对应必备资质「已全部过期」的人员：方案匹配时需剔除，避免把证书过期人员排进处置方案。
     * <p>
     * 仅剔除「持有该资质但已过期」的人员；完全没有该资质记录的人员不在此列，
     * 因为方案人员规则本身是按岗位/角色匹配的。
     *
     * @param orgId     机构ID
     * @param eventType 事件类型
     * @return 人员ID集合
     */
    public Set<Long> expiredRequiredCertStaffIds(Long orgId, String eventType) {
        if (orgId == null || !StringUtils.hasText(eventType)) {
            return Set.of();
        }
        Set<String> required = requiredCerts(eventType);
        if (required.isEmpty()) {
            return Set.of();
        }
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        List<StaffCert> certs = certMapper.selectList(new LambdaQueryWrapper<StaffCert>()
                .eq(StaffCert::getOrgId, orgId)
                .isNotNull(StaffCert::getExpireDate));
        Map<Long, List<StaffCert>> byStaff = certs.stream()
                .filter(cert -> matchesAnyCert(cert.getCertName(), required))
                .collect(Collectors.groupingBy(StaffCert::getStaffId));
        Set<Long> result = new LinkedHashSet<>();
        byStaff.forEach((staffId, own) -> {
            boolean hasValid = own.stream().anyMatch(cert -> !cert.getExpireDate().isBefore(today));
            if (!hasValid) {
                result.add(staffId);
            }
        });
        return result;
    }

    /**
     * 按事件类型匹配持证且状态合适的人员，返回建议名单。
     *
     * @param eventType 事件类型
     * @return 建议人员
     */
    public List<Map<String, Object>> matchStaff(String eventType) {
        if (!StringUtils.hasText(eventType)) {
            throw new ServiceException("请选择事件类型");
        }
        Set<String> required = requiredCerts(eventType);
        Set<Long> orgIds = support.readableOrgIds();
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        List<RescueStaff> staff = listAvailableStaff(orgIds, today);
        Map<Long, String> teams = teamMapper.selectList(new LambdaQueryWrapper<RescueTeam>()
                        .in(RescueTeam::getOrgId, orgIds)).stream()
                .collect(Collectors.toMap(RescueTeam::getTeamId, RescueTeam::getTeamName, (a, b) -> a));
        Map<Long, List<StaffCert>> certs = certMapper.selectList(new LambdaQueryWrapper<StaffCert>()
                        .in(StaffCert::getOrgId, orgIds)).stream()
                .collect(Collectors.groupingBy(StaffCert::getStaffId));
        List<Map<String, Object>> result = new ArrayList<>();
        for (RescueStaff item : staff) {
            // 仅采信未过期有效资质证书，并做名称归一化比对
            List<StaffCert> validCerts = certs.getOrDefault(item.getStaffId(), List.of()).stream()
                    .filter(cert -> cert.getExpireDate() == null || !cert.getExpireDate().isBefore(today))
                    .toList();
            List<String> matched = validCerts.stream()
                    .map(StaffCert::getCertName)
                    .filter(name -> matchesAnyCert(name, required))
                    .distinct().toList();
            int score = matched.size() * 10 + ("ON_DUTY".equals(item.getStaffStatus()) ? 5 : 0);
            if (!required.isEmpty() && matched.isEmpty()) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("staffId", item.getStaffId());
            row.put("staffName", item.getStaffName());
            row.put("teamName", teams.getOrDefault(item.getTeamId(), "—"));
            row.put("post", item.getPost());
            row.put("staffStatus", item.getStaffStatus());
            row.put("matchedCerts", matched);
            row.put("score", score);
            result.add(row);
        }
        result.sort(Comparator.comparingInt((Map<String, Object> row) -> (int) row.get("score")).reversed());
        return result.stream().limit(10).toList();
    }

    /**
     * 人员联系方式与系统用户的对应关系，用于排除当天请假与无排班人员。
     */
    private Map<String, Long> userByPhone(Set<Long> orgIds) {
        return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .in(SysUser::getOrgId, orgIds)
                        .eq(SysUser::getStatus, 1)).stream()
                .filter(item -> StringUtils.hasText(item.getPhone()))
                .collect(Collectors.toMap(item -> item.getPhone().strip(), SysUser::getUserId, (a, b) -> a));
    }

    /**
     * 当天不可派出的人员：已批准请假；以及已纳入当月已发布值班排班表、但当日轮休的值班人员。
     * 未纳入值班排班表的专职救援队员不会被排除。
     * <p>排班成员优先读批 1C 的发布快照（含班组长），无快照回退班组成员并补上组长。</p>
     */
    private Set<Long> dutyUnavailableUserIds(Set<Long> orgIds, LocalDate today) {
        Set<Long> result = new LinkedHashSet<>();
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        result.addAll(approvedLeaveUserIds(orgIds, today));
        Set<Long> scheduleIds = scheduleMapper.selectList(new LambdaQueryWrapper<DutySchedule>()
                        .in(DutySchedule::getOrgId, orgIds)
                        .eq(DutySchedule::getStatus, "PUBLISHED")
                        .eq(DutySchedule::getScheduleMonth, YearMonth.from(today).toString())).stream()
                .map(DutySchedule::getScheduleId).collect(Collectors.toSet());
        if (scheduleIds.isEmpty()) {
            return result;
        }
        List<DutyScheduleCell> monthCells = scheduleCellMapper.selectList(new LambdaQueryWrapper<DutyScheduleCell>()
                .in(DutyScheduleCell::getScheduleId, scheduleIds));
        Set<Long> monthGroupIds = monthCells.stream()
                .map(DutyScheduleCell::getGroupId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (monthGroupIds.isEmpty()) {
            return result;
        }
        Set<Long> todayGroupIds = monthCells.stream()
                .filter(cell -> today.equals(cell.getDutyDate()))
                .map(DutyScheduleCell::getGroupId).filter(Objects::nonNull).collect(Collectors.toSet());
        // 优先使用发布快照的成员（含班组长），快照缺失的班组再回退实时班组成员 + 组长
        List<com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot> snapshots =
                snapshotMapper.selectList(new LambdaQueryWrapper<
                                com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot>()
                        .in(com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot::getScheduleId, scheduleIds)
                        .in(com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot::getGroupId, monthGroupIds));
        Set<Long> rosteredUserIds = new LinkedHashSet<>();
        Set<Long> snapshotGroupIds = new LinkedHashSet<>();
        Set<Long> todayUsers = new LinkedHashSet<>();
        for (com.jtzn.emergency.duty.entity.DutyScheduleMemberSnapshot snapshot : snapshots) {
            if (snapshot.getUserId() == null) {
                continue;
            }
            snapshotGroupIds.add(snapshot.getGroupId());
            rosteredUserIds.add(snapshot.getUserId());
            if (todayGroupIds.contains(snapshot.getGroupId())) {
                todayUsers.add(snapshot.getUserId());
            }
        }
        Set<Long> fallbackGroupIds = new LinkedHashSet<>(monthGroupIds);
        fallbackGroupIds.removeAll(snapshotGroupIds);
        if (!fallbackGroupIds.isEmpty()) {
            List<DutyGroupMember> members = groupMemberMapper.selectList(new LambdaQueryWrapper<DutyGroupMember>()
                    .in(DutyGroupMember::getGroupId, fallbackGroupIds));
            for (DutyGroupMember member : members) {
                if (member.getUserId() == null) {
                    continue;
                }
                rosteredUserIds.add(member.getUserId());
                if (todayGroupIds.contains(member.getGroupId())) {
                    todayUsers.add(member.getUserId());
                }
            }
            // 组长可能不在成员表里，单独补上
            groupMapper.selectList(new LambdaQueryWrapper<com.jtzn.emergency.duty.entity.DutyGroup>()
                            .in(com.jtzn.emergency.duty.entity.DutyGroup::getGroupId, fallbackGroupIds))
                    .forEach(group -> {
                        if (group.getLeaderId() == null) {
                            return;
                        }
                        rosteredUserIds.add(group.getLeaderId());
                        if (todayGroupIds.contains(group.getGroupId())) {
                            todayUsers.add(group.getLeaderId());
                        }
                    });
        }
        rosteredUserIds.stream().filter(userId -> !todayUsers.contains(userId)).forEach(result::add);
        return result;
    }

    private boolean matchesAnyCert(String certName, Set<String> required) {
        if (!StringUtils.hasText(certName) || required.isEmpty()) {
            return false;
        }
        String norm = normalizeCertName(certName);
        for (String req : required) {
            String reqNorm = normalizeCertName(req);
            if (norm.equals(reqNorm) || norm.contains(reqNorm) || reqNorm.contains(norm)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeCertName(String name) {
        if (name == null) {
            return "";
        }
        return name.replace("（", "(")
                .replace("）", ")")
                .replaceAll("\\s+", "")
                .toLowerCase();
    }

    private void refreshStaffBusyFlag(Long staffId) {
        if (staffId == null) {
            return;
        }
        long active = taskMapper.selectCount(new LambdaQueryWrapper<RescueTask>()
                .eq(RescueTask::getStaffId, staffId)
                .in(RescueTask::getTaskStatus, List.of("PENDING", "ACCEPTED")));
        if (active == 0) {
            RescueStaff staff = staffMapper.selectById(staffId);
            if (staff != null) {
                staff.setTaskBusy(0);
                staffMapper.updateById(staff);
            }
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createTask(RescueTask request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getTitle())) {
            throw new ServiceException("任务标题不能为空");
        }
        if (!StringUtils.hasText(request.getEventType())) {
            throw new ServiceException("请选择事件类型");
        }
        if (request.getStaffId() == null) {
            throw new ServiceException("请选择执行人员");
        }
        RescueStaff staff = requireStaff(request.getStaffId());
        // 派发前校验人员可用性与占用冲突，避免同一人同时被派两张在途任务
        assertStaffAvailable(staff, null);
        request.setOrgId(support.currentOrgId());
        request.setTeamId(staff.getTeamId());
        request.setPost(staff.getPost());
        request.setTaskStatus("PENDING");
        request.setSource("MATCH");
        taskMapper.insert(request);
        staff.setTaskBusy(1);
        staffMapper.updateById(staff);
        return request.getTaskId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateTaskStatus(Long taskId, String status) {
        support.assertLocalWrite();
        if (!Set.of("ACCEPTED", "COMPLETED", "CANCELLED").contains(status)) {
            throw new ServiceException("任务状态不支持");
        }
        RescueTask task = taskMapper.selectById(taskId);
        if (task == null || !support.currentOrgId().equals(task.getOrgId())) {
            throw new ServiceException("任务不存在或无权操作");
        }
        // 事件联动任务由事件闭环/作废统一释放，禁止在资源台账端绕过事件直接结束
        if (task.getEventId() != null && Set.of("COMPLETED", "CANCELLED").contains(status)) {
            throw new ServiceException("该任务由应急事件联动占用，请在事件处置闭环或作废后自动释放");
        }
        String current = task.getTaskStatus();
        if ("ACCEPTED".equals(status) && !"PENDING".equals(current)) {
            throw new ServiceException("只有待接受的任务可以接受");
        }
        if ("COMPLETED".equals(status) && !"ACCEPTED".equals(current)) {
            throw new ServiceException("只有已接受的任务可以标记完成");
        }
        if ("CANCELLED".equals(status) && !Set.of("PENDING", "ACCEPTED").contains(current)) {
            throw new ServiceException("只有未完成的任务可以取消");
        }
        task.setTaskStatus(status);
        taskMapper.updateById(task);
        if (Set.of("COMPLETED", "CANCELLED").contains(status) && task.getStaffId() != null) {
            refreshStaffBusyFlag(task.getStaffId());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveExpert(EmergencyExpert request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getExpertName())) {
            throw new ServiceException("专家姓名不能为空");
        }
        if (request.getExpertId() == null) {
            validateMountWarehouse(request.getWarehouseId(), null);
            request.setOrgId(support.currentOrgId());
            request.setAuditStatus(auditStatusOnCreate("expert"));
            request.setAuditRemark(null);
            request.setDataSource("MANUAL");
            expertMapper.insert(request);
            afterCreateAudit("expert", request.getExpertId(), request.getAuditStatus(), request.getExpertName());
            return request.getExpertId();
        }
        EmergencyExpert entity = requireExpert(request.getExpertId());
        validateMountWarehouse(request.getWarehouseId(), entity.getWarehouseId());
        expertMapper.update(null, new LambdaUpdateWrapper<EmergencyExpert>()
                .eq(EmergencyExpert::getExpertId, entity.getExpertId())
                .set(EmergencyExpert::getWarehouseId, request.getWarehouseId())
                .set(EmergencyExpert::getExpertName, request.getExpertName())
                .set(EmergencyExpert::getUnit, request.getUnit())
                .set(EmergencyExpert::getBirthMonth, request.getBirthMonth())
                .set(EmergencyExpert::getGender, request.getGender())
                .set(EmergencyExpert::getTitle, request.getTitle())
                .set(EmergencyExpert::getPost, request.getPost())
                .set(EmergencyExpert::getPhone, request.getPhone())
                .set(EmergencyExpert::getAddress, request.getAddress())
                .set(EmergencyExpert::getField, request.getField())
                .set(EmergencyExpert::getSpecialties, request.getSpecialties())
                .set(EmergencyExpert::getAuditStatus, auditStatusOnEdit("expert", entity.getAuditStatus()))
                .set(EmergencyExpert::getAuditRemark, null));
        recordAutoRecheck("expert", entity.getExpertId(), entity.getAuditStatus(), entity.getExpertName());
        return entity.getExpertId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteExpert(Long id) {
        support.assertLocalWrite();
        requireExpert(id);
        expertMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveCompany(TransportCompany request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getCompanyName())) {
            throw new ServiceException("企业名称不能为空");
        }
        if (request.getCompanyId() == null) {
            request.setOrgId(support.currentOrgId());
            request.setAuditStatus(auditStatusOnCreate("company"));
            request.setAuditNote(null);
            // 经纬度已收敛到仓库锚点，不再写入废弃坐标列
            request.setLongitude(null);
            request.setLatitude(null);
            companyMapper.insert(request);
            afterCreateAudit("company", request.getCompanyId(), request.getAuditStatus(), request.getCompanyName());
            return request.getCompanyId();
        }
        TransportCompany entity = requireCompany(request.getCompanyId());
        companyMapper.update(null, new LambdaUpdateWrapper<TransportCompany>()
                .eq(TransportCompany::getCompanyId, entity.getCompanyId())
                .set(TransportCompany::getCompanyName, request.getCompanyName())
                .set(TransportCompany::getCreditCode, request.getCreditCode())
                .set(TransportCompany::getCompanyType, request.getCompanyType())
                .set(TransportCompany::getRoutes, request.getRoutes())
                .set(TransportCompany::getContact, request.getContact())
                .set(TransportCompany::getPhone, request.getPhone())
                .set(TransportCompany::getAddress, request.getAddress())
                .set(TransportCompany::getVehicleCount, request.getVehicleCount())
                .set(TransportCompany::getDriverCount, request.getDriverCount())
                .set(TransportCompany::getAuditStatus, auditStatusOnEdit("company", entity.getAuditStatus()))
                .set(TransportCompany::getAuditNote, null));
        recordAutoRecheck("company", entity.getCompanyId(), entity.getAuditStatus(), entity.getCompanyName());
        return entity.getCompanyId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteCompany(Long id) {
        support.assertLocalWrite();
        requireCompany(id);
        long vehicles = vehicleMapper.selectCount(new LambdaQueryWrapper<TransportVehicle>()
                .eq(TransportVehicle::getCompanyId, id));
        long drivers = driverMapper.selectCount(new LambdaQueryWrapper<TransportDriver>()
                .eq(TransportDriver::getCompanyId, id));
        if (vehicles + drivers > 0) {
            throw new ServiceException("该企业下还有车辆或驾驶员，请先调整归属");
        }
        companyMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveVehicle(TransportVehicle request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getPlate())) {
            throw new ServiceException("车牌号不能为空");
        }
        if (request.getCompanyId() != null) {
            requireCompany(request.getCompanyId());
        }
        // 车牌号本机构唯一（与批量导入口径一致），排除自身；编辑时按记录归属机构校验
        TransportVehicle entity = request.getVehicleId() == null ? null : requireVehicle(request.getVehicleId());
        Long plateOrgId = entity == null ? support.currentOrgId() : entity.getOrgId();
        long duplicatePlate = vehicleMapper.selectCount(new LambdaQueryWrapper<TransportVehicle>()
                .eq(TransportVehicle::getOrgId, plateOrgId)
                .eq(TransportVehicle::getPlate, request.getPlate().strip())
                .ne(request.getVehicleId() != null, TransportVehicle::getVehicleId, request.getVehicleId()));
        if (duplicatePlate > 0) {
            throw new ServiceException("车牌号已存在，请核对后重试");
        }
        if (entity == null) {
            validateMountWarehouse(request.getWarehouseId(), null);
            request.setOrgId(support.currentOrgId());
            request.setPlate(request.getPlate().strip());
            request.setAuditStatus(auditStatusOnCreate("vehicle"));
            request.setAuditRemark(null);
            vehicleMapper.insert(request);
            afterCreateAudit("vehicle", request.getVehicleId(), request.getAuditStatus(), request.getPlate());
            return request.getVehicleId();
        }
        validateMountWarehouse(request.getWarehouseId(), entity.getWarehouseId());
        vehicleMapper.update(null, new LambdaUpdateWrapper<TransportVehicle>()
                .eq(TransportVehicle::getVehicleId, entity.getVehicleId())
                .set(TransportVehicle::getWarehouseId, request.getWarehouseId())
                .set(TransportVehicle::getPlate, request.getPlate().strip())
                .set(TransportVehicle::getVehicleType, request.getVehicleType())
                .set(TransportVehicle::getCapacity, request.getCapacity())
                .set(TransportVehicle::getCompanyId, request.getCompanyId())
                .set(TransportVehicle::getDriver, request.getDriver())
                .set(TransportVehicle::getVehicleStatus, request.getVehicleStatus())
                .set(TransportVehicle::getLocation, request.getLocation())
                .set(TransportVehicle::getMileage, request.getMileage())
                .set(TransportVehicle::getInsuranceExpire, request.getInsuranceExpire())
                .set(TransportVehicle::getInspectionExpire, request.getInspectionExpire())
                .set(TransportVehicle::getAuditStatus, auditStatusOnEdit("vehicle", entity.getAuditStatus()))
                .set(TransportVehicle::getAuditRemark, null));
        recordAutoRecheck("vehicle", entity.getVehicleId(), entity.getAuditStatus(), entity.getPlate());
        return entity.getVehicleId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteVehicle(Long id) {
        support.assertLocalWrite();
        requireVehicle(id);
        vehicleMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveDriver(TransportDriver request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getDriverName())) {
            throw new ServiceException("驾驶员姓名不能为空");
        }
        if (request.getCompanyId() != null) {
            requireCompany(request.getCompanyId());
        }
        if (request.getDriverId() == null) {
            if (request.getPhone() != null && request.getPhone().contains("*")) {
                request.setPhone(null);
            }
            request.setOrgId(support.currentOrgId());
            request.setPhone(encryptSensitive(request.getPhone()));
            request.setLicenseNo(encryptSensitive(request.getLicenseNo()));
            request.setAuditStatus(auditStatusOnCreate("driver"));
            request.setAuditRemark(null);
            driverMapper.insert(request);
            afterCreateAudit("driver", request.getDriverId(), request.getAuditStatus(), request.getDriverName());
            return request.getDriverId();
        }
        TransportDriver entity = requireDriver(request.getDriverId());
        // 手机号/驾驶证号脱敏占位时保留原加密值，新值则加密落库
        String phone = (request.getPhone() != null && request.getPhone().contains("*"))
                ? entity.getPhone() : encryptSensitive(request.getPhone());
        String licenseNo = (request.getLicenseNo() != null && request.getLicenseNo().contains("*"))
                ? entity.getLicenseNo() : encryptSensitive(request.getLicenseNo());
        driverMapper.update(null, new LambdaUpdateWrapper<TransportDriver>()
                .eq(TransportDriver::getDriverId, entity.getDriverId())
                .set(TransportDriver::getDriverName, request.getDriverName())
                .set(TransportDriver::getCompanyId, request.getCompanyId())
                .set(TransportDriver::getPhone, phone)
                .set(TransportDriver::getLicenseType, request.getLicenseType())
                .set(TransportDriver::getSkillType, request.getSkillType())
                .set(TransportDriver::getLicenseNo, licenseNo)
                .set(TransportDriver::getLicenseExpire, request.getLicenseExpire())
                .set(TransportDriver::getDriverStatus, request.getDriverStatus())
                .set(TransportDriver::getAuditStatus, auditStatusOnEdit("driver", entity.getAuditStatus()))
                .set(TransportDriver::getAuditRemark, null));
        recordAutoRecheck("driver", entity.getDriverId(), entity.getAuditStatus(), entity.getDriverName());
        return entity.getDriverId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteDriver(Long id) {
        support.assertLocalWrite();
        requireDriver(id);
        driverMapper.deleteById(id);
    }

    /**
     * 统一审核台账对象。
     *
     * @param type     对象类型 org/team/staff/expert/company/vehicle/driver
     * @param id       对象ID
     * @param approved 是否通过
     * @param remark   审核意见
     */
    @Transactional(rollbackFor = Exception.class)
    public void audit(String type, Long id, boolean approved, String remark) {
        support.assertLocalWrite();
        if (!AUDIT_TYPES.contains(type)) {
            throw new ServiceException("不支持的审核类型");
        }
        if (!approved && !StringUtils.hasText(remark)) {
            throw new ServiceException("请填写驳回原因");
        }
        String status = approved ? "APPROVED" : "REJECTED";
        String itemName;
        int updated;
        switch (type) {
            case "org" -> {
                EmergencyOrg entity = requireOrg(id);
                auditGuard(entity.getAuditStatus(), entity.getCreateBy());
                itemName = entity.getOrgName();
                updated = orgMapper.update(null, new LambdaUpdateWrapper<EmergencyOrg>()
                        .eq(EmergencyOrg::getEmergencyOrgId, id)
                        .eq(EmergencyOrg::getAuditStatus, "PENDING")
                        .set(EmergencyOrg::getAuditStatus, status)
                        .set(EmergencyOrg::getAuditRemark, remark));
            }
            case "team" -> {
                RescueTeam entity = requireTeam(id);
                auditGuard(entity.getAuditStatus(), entity.getCreateBy());
                itemName = entity.getTeamName();
                updated = teamMapper.update(null, new LambdaUpdateWrapper<RescueTeam>()
                        .eq(RescueTeam::getTeamId, id)
                        .eq(RescueTeam::getAuditStatus, "PENDING")
                        .set(RescueTeam::getAuditStatus, status)
                        .set(RescueTeam::getAuditRemark, remark));
            }
            case "staff" -> {
                RescueStaff entity = requireStaff(id);
                auditGuard(entity.getAuditStatus(), entity.getCreateBy());
                itemName = entity.getStaffName();
                updated = staffMapper.update(null, new LambdaUpdateWrapper<RescueStaff>()
                        .eq(RescueStaff::getStaffId, id)
                        .eq(RescueStaff::getAuditStatus, "PENDING")
                        .set(RescueStaff::getAuditStatus, status)
                        .set(RescueStaff::getAuditRemark, remark));
            }
            case "expert" -> {
                EmergencyExpert entity = requireExpert(id);
                auditGuard(entity.getAuditStatus(), entity.getCreateBy());
                itemName = entity.getExpertName();
                updated = expertMapper.update(null, new LambdaUpdateWrapper<EmergencyExpert>()
                        .eq(EmergencyExpert::getExpertId, id)
                        .eq(EmergencyExpert::getAuditStatus, "PENDING")
                        .set(EmergencyExpert::getAuditStatus, status)
                        .set(EmergencyExpert::getAuditRemark, remark));
            }
            case "company" -> {
                TransportCompany entity = requireCompany(id);
                auditGuard(entity.getAuditStatus(), entity.getCreateBy());
                itemName = entity.getCompanyName();
                updated = companyMapper.update(null, new LambdaUpdateWrapper<TransportCompany>()
                        .eq(TransportCompany::getCompanyId, id)
                        .eq(TransportCompany::getAuditStatus, "PENDING")
                        .set(TransportCompany::getAuditStatus, status)
                        .set(TransportCompany::getAuditNote, remark));
            }
            case "vehicle" -> {
                TransportVehicle entity = requireVehicle(id);
                auditGuard(entity.getAuditStatus(), entity.getCreateBy());
                itemName = entity.getPlate();
                updated = vehicleMapper.update(null, new LambdaUpdateWrapper<TransportVehicle>()
                        .eq(TransportVehicle::getVehicleId, id)
                        .eq(TransportVehicle::getAuditStatus, "PENDING")
                        .set(TransportVehicle::getAuditStatus, status)
                        .set(TransportVehicle::getAuditRemark, remark));
            }
            default -> {
                TransportDriver entity = requireDriver(id);
                auditGuard(entity.getAuditStatus(), entity.getCreateBy());
                itemName = entity.getDriverName();
                updated = driverMapper.update(null, new LambdaUpdateWrapper<TransportDriver>()
                        .eq(TransportDriver::getDriverId, id)
                        .eq(TransportDriver::getAuditStatus, "PENDING")
                        .set(TransportDriver::getAuditStatus, status)
                        .set(TransportDriver::getAuditRemark, remark));
            }
        }
        if (updated != 1) {
            throw new ServiceException("该记录审核状态已变更，请刷新后重试");
        }
        writeAuditApproval(type, id, itemName, "PENDING", status, remark);
        notifyAuditResult(type, id, itemName, status, remark);
    }

    /**
     * 新增台账进入待审后，通知拥有对应审核权限的人员。
     *
     * @param type     台账类型
     * @param id       对象ID
     * @param itemName 对象名称
     */
    private void notifyAuditPending(String type, Long id, String itemName) {
        try {
            String permission = AUDIT_PERMISSIONS.get(type);
            var receivers = noticeService.receiversByPermission(support.currentOrgId(), permission);
            if (receivers == null || receivers.isEmpty()) {
                return;
            }
            var vars = new java.util.LinkedHashMap<String, String>();
            vars.put("orgName", support.orgName(support.currentOrgId()));
            vars.put("itemName", itemName == null ? "资源台账" : itemName);
            vars.put("ledgerType", LEDGER_LABELS.getOrDefault(type, "资源台账"));
            vars.put("action", "已提交待审核");
            String title = templateService.title(support.currentOrgId(), "RESOURCE_AUDIT_FLOW", vars);
            if (!StringUtils.hasText(title)) {
                return;
            }
            noticeService.push(com.jtzn.emergency.common.notice.NoticeMessage.builder()
                    .sceneCode("RESOURCE_AUDIT_FLOW")
                    .orgId(support.currentOrgId())
                    .bizType("RESOURCE_" + type.toUpperCase(java.util.Locale.ROOT))
                    .bizId(id)
                    .bizPath("/resource/ledger")
                    .title(title)
                    .content(templateService.content(support.currentOrgId(), "RESOURCE_AUDIT_FLOW", vars))
                    .dedupKey("RES_AUDIT_PENDING:" + type + ":" + id)
                    .receiverIds(receivers)
                    .build());
        } catch (RuntimeException ex) {
            log.warn("资源台账待审通知失败：type={}，id={}", type, id, ex);
        }
    }

    /**
     * 台账新建时判定审核状态：具备对应审核权人员新建记录直接生效，免除“自己审自己”。
     *
     * @param type 台账类型
     * @return 初始审核状态
     */
    private String auditStatusOnCreate(String type) { 
        return support.hasPermission(AUDIT_PERMISSIONS.get(type)) ? "APPROVED" : "PENDING";
    }

    /**
     * 台账新建后处理审核留痕或待审提醒。
     *
     * @param type        台账类型
     * @param id          对象ID
     * @param auditStatus 初始审核状态
     * @param itemName    对象名称
     */
    private void afterCreateAudit(String type, Long id, String auditStatus, String itemName) {
        if ("APPROVED".equals(auditStatus)) {
            writeAuditApproval(type, id, itemName, "NEW", "APPROVED",
                    "有审核权人员新建记录，系统自动审核通过");
        } else {
            notifyAuditPending(type, id, itemName);
        }
    }

    /**
     * 台账编辑时判定审核状态：已审记录由有审核权人员维护，直接保持生效并写自动复核留痕，
     * 避免正在服役的救援人员与车辆「一改即下架」从调度池和一张图消失。
     *
     * @param type          台账类型
     * @param currentStatus 编辑前审核状态
     * @return 编辑后审核状态
     */
    private String auditStatusOnEdit(String type, String currentStatus) {
        if ("APPROVED".equals(currentStatus) && support.hasPermission(AUDIT_PERMISSIONS.get(type))) {
            return "APPROVED";
        }
        return "PENDING";
    }

    /**
     * 有审核权人员编辑已审记录后补一条自动复核留痕。
     *
     * @param type           台账类型
     * @param id             对象ID
     * @param previousStatus 编辑前审核状态
     * @param itemName       对象名称
     */
    private void recordAutoRecheck(String type, Long id, String previousStatus, String itemName) {
        if (!"APPROVED".equals(previousStatus) || !support.hasPermission(AUDIT_PERMISSIONS.get(type))) {
            return;
        }
        writeAuditApproval(type, id, itemName, "APPROVED", "APPROVED",
                "有审核权人员编辑已审记录，系统自动复核通过，保持生效不下架");
    }

    /**
     * 写台账审批留痕。
     *
     * @param type       台账类型
     * @param id         对象ID
     * @param itemName   对象名称
     * @param fromStatus 动作前状态
     * @param toStatus   动作后状态
     * @param remark     审批意见
     */
    private void writeAuditApproval(String type, Long id, String itemName, String fromStatus,
                                    String toStatus, String remark) {
        ApprovalCommand cmd = ApprovalCommand.builder()
                .orgId(support.currentOrgId())
                .bizType("RESOURCE_" + type.toUpperCase(java.util.Locale.ROOT))
                .bizId(id)
                .bizNo("LEDGER-" + type + "-" + id)
                .bizTitle(itemName)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .operatorId(support.userId())
                .operatorName(support.userName())
                .remark(remark)
                .build();
        if ("APPROVED".equals(toStatus)) {
            approvalPort.approve(cmd);
        } else {
            approvalPort.reject(cmd);
        }
    }

    /**
     * 台账审核结果通知创建/修改人（按可定位的用户ID），失败不影响主流程。
     *
     * @param type     台账类型
     * @param id       对象ID
     * @param itemName 对象名称
     * @param status   审核结果
     * @param remark   审核意见
     */
    private void notifyAuditResult(String type, Long id, String itemName, String status, String remark) {
        try {
            String action = "APPROVED".equals(status) ? "审核通过" : "审核退回";
            var vars = new java.util.LinkedHashMap<String, String>();
            vars.put("orgName", support.orgName(support.currentOrgId()));
            vars.put("itemName", itemName == null ? "资源台账" : itemName);
            vars.put("ledgerType", LEDGER_LABELS.getOrDefault(type, "资源台账"));
            vars.put("action", action);
            String title = templateService.title(support.currentOrgId(), "RESOURCE_AUDIT_FLOW", vars);
            if (!StringUtils.hasText(title)) {
                return;
            }
            Long receiver = auditReceiverOf(type, id);
            if (receiver == null) {
                return;
            }
            noticeService.push(com.jtzn.emergency.common.notice.NoticeMessage.builder()
                    .sceneCode("RESOURCE_AUDIT_FLOW")
                    .orgId(support.currentOrgId())
                    .bizType("RESOURCE_" + type.toUpperCase(java.util.Locale.ROOT))
                    .bizId(id)
                    .bizPath("/resource/ledger")
                    .title(title)
                    .content(templateService.content(support.currentOrgId(), "RESOURCE_AUDIT_FLOW", vars)
                            + (StringUtils.hasText(remark) ? " 审核意见：" + remark : ""))
                    .dedupKey("RES_AUDIT:" + type + ":" + id + ":" + status + ":" + System.currentTimeMillis())
                    .receiverIds(java.util.List.of(receiver))
                    .build());
        } catch (RuntimeException ex) {
            log.warn("资源台账审核通知失败：type={}，id={}", type, id, ex);
        }
    }

    /**
     * 定位台账记录的创建人用户ID（手机号/创建人字段），定位不到返回 null。
     *
     * @param type 台账类型
     * @param id   对象ID
     * @return 用户ID
     */
    private Long auditReceiverOf(String type, Long id) {
        return switch (type) {
            case "staff" -> {
                RescueStaff entity = requireStaff(id);
                Long byPhone = userByPhone(entity.getPhone());
                yield byPhone != null ? byPhone : creatorOrUpdater(entity);
            }
            case "driver" -> {
                TransportDriver entity = requireDriver(id);
                Long byPhone = userByPhone(entity.getPhone());
                yield byPhone != null ? byPhone : creatorOrUpdater(entity);
            }
            case "team" -> creatorOrUpdater(requireTeam(id));
            case "expert" -> {
                EmergencyExpert entity = requireExpert(id);
                Long byPhone = userByPhone(entity.getPhone());
                yield byPhone != null ? byPhone : creatorOrUpdater(entity);
            }
            case "org", "emergencyOrg" -> creatorOrUpdater(orgMapper.selectById(id));
            case "company" -> creatorOrUpdater(requireCompany(id));
            case "vehicle" -> creatorOrUpdater(requireVehicle(id));
            default -> null;
        };
    }

    private Long creatorOrUpdater(com.jtzn.emergency.common.entity.BaseEntity entity) {
        if (entity == null) {
            return null;
        }
        return entity.getUpdateBy() != null ? entity.getUpdateBy() : entity.getCreateBy();
    }

    private Long userByPhone(String phone) {
        if (!StringUtils.hasText(phone)) {
            return null;
        }
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getPhone, phone.strip())
                .eq(SysUser::getStatus, 1)
                .last("LIMIT 1"));
        return user == null ? null : user.getUserId();
    }

    /**
     * 台账审核前置校验：必须是待审核状态。允许自审，操作日志留痕。
     *
     * @param auditStatus 当前审核状态
     * @param createBy    提交人（保留参数，不再限制）
     */
    private void auditGuard(String auditStatus, Long createBy) {
        if (!"PENDING".equals(auditStatus)) {
            throw new ServiceException("该记录不在待审核状态");
        }
    }

    // ------------------------------------------------------------------ 概览

    /**
     * 资源总览指标与待办。
     *
     * @return 汇总数据
     */
    public Map<String, Object> overview() {
        Set<Long> orgIds = support.readableOrgIds();
        // KPI 只统计已审核通过的有效资源，未审/驳回数据不计入总览
        long orgCount = orgMapper.selectCount(new LambdaQueryWrapper<EmergencyOrg>()
                .in(EmergencyOrg::getOrgId, orgIds).eq(EmergencyOrg::getAuditStatus, "APPROVED"));
        long teamCount = teamMapper.selectCount(new LambdaQueryWrapper<RescueTeam>()
                .in(RescueTeam::getOrgId, orgIds).eq(RescueTeam::getAuditStatus, "APPROVED"));
        long staffCount = staffMapper.selectCount(new LambdaQueryWrapper<RescueStaff>()
                .in(RescueStaff::getOrgId, orgIds).eq(RescueStaff::getAuditStatus, "APPROVED"));
        long expertCount = expertMapper.selectCount(new LambdaQueryWrapper<EmergencyExpert>()
                .in(EmergencyExpert::getOrgId, orgIds).eq(EmergencyExpert::getAuditStatus, "APPROVED"));
        long companyCount = companyMapper.selectCount(new LambdaQueryWrapper<TransportCompany>()
                .in(TransportCompany::getOrgId, orgIds).eq(TransportCompany::getAuditStatus, "APPROVED"));
        long vehicleCount = vehicleMapper.selectCount(new LambdaQueryWrapper<TransportVehicle>()
                .in(TransportVehicle::getOrgId, orgIds).eq(TransportVehicle::getAuditStatus, "APPROVED")
                .ne(TransportVehicle::getVehicleStatus, "DISABLED"));
        long pendingOrg = orgMapper.selectCount(new LambdaQueryWrapper<EmergencyOrg>()
                .in(EmergencyOrg::getOrgId, orgIds).eq(EmergencyOrg::getAuditStatus, "PENDING"));
        long pendingTeam = teamMapper.selectCount(new LambdaQueryWrapper<RescueTeam>()
                .in(RescueTeam::getOrgId, orgIds).eq(RescueTeam::getAuditStatus, "PENDING"));
        long pendingStaff = staffMapper.selectCount(new LambdaQueryWrapper<RescueStaff>()
                .in(RescueStaff::getOrgId, orgIds).eq(RescueStaff::getAuditStatus, "PENDING"));
        long pendingExpert = expertMapper.selectCount(new LambdaQueryWrapper<EmergencyExpert>()
                .in(EmergencyExpert::getOrgId, orgIds).eq(EmergencyExpert::getAuditStatus, "PENDING"));
        long pendingCompany = companyMapper.selectCount(new LambdaQueryWrapper<TransportCompany>()
                .in(TransportCompany::getOrgId, orgIds).eq(TransportCompany::getAuditStatus, "PENDING"));
        long pendingVehicle = vehicleMapper.selectCount(new LambdaQueryWrapper<TransportVehicle>()
                .in(TransportVehicle::getOrgId, orgIds).eq(TransportVehicle::getAuditStatus, "PENDING"));
        long pendingDriver = driverMapper.selectCount(new LambdaQueryWrapper<TransportDriver>()
                .in(TransportDriver::getOrgId, orgIds).eq(TransportDriver::getAuditStatus, "PENDING"));
        int warnDays = settingService.settingOf(support.currentOrgId()).getCertWarnDays();
        LocalDate limit = LocalDate.now(BUSINESS_ZONE).plusDays(warnDays);
        // 与人员列表「已过期/即将到期」筛选口径对齐，按人员去重统计
        long certExpiring = certMapper.selectList(new LambdaQueryWrapper<StaffCert>()
                        .select(StaffCert::getStaffId)
                        .in(StaffCert::getOrgId, orgIds).isNotNull(StaffCert::getExpireDate)
                        .le(StaffCert::getExpireDate, limit)).stream()
                .map(StaffCert::getStaffId).filter(Objects::nonNull).distinct().count();

        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("orgCount", orgCount);
        kpi.put("teamCount", teamCount);
        kpi.put("staffCount", staffCount);
        kpi.put("expertCount", expertCount);
        kpi.put("companyCount", companyCount);
        kpi.put("vehicleCount", vehicleCount);
        Map<String, Object> todo = new LinkedHashMap<>();
        todo.put("orgPending", pendingOrg);
        todo.put("teamPending", pendingTeam);
        todo.put("staffPending", pendingStaff);
        todo.put("expertPending", pendingExpert);
        todo.put("companyPending", pendingCompany);
        todo.put("vehiclePending", pendingVehicle);
        todo.put("driverPending", pendingDriver);
        todo.put("certExpiring", certExpiring);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kpi", kpi);
        result.put("todo", todo);
        result.put("certWarnDays", warnDays);
        return result;
    }

    // ------------------------------------------------------------------ 导出/导入
    public String exportOrgsCsv() {
        List<EmergencyOrg> list = listOrgs(null, null, null);
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine(ORG_IMPORT_HEADER.toArray(String[]::new));
            for (EmergencyOrg item : list) {
                csv.writeLine(safe(item.getOrgName()), safe(item.getOrgType()), safe(item.getCreditCode()),
                        safe(item.getAddress()), safe(item.getPhone()), safe(item.getLeader()),
                        safe(item.getLeaderTitle()), safe(item.getDuties()), safe(item.getCoverage()),
                        safe(item.getEventTypes()), String.valueOf(item.getStaffCount() == null ? 0 : item.getStaffCount()),
                        csvText(item.getWarehouseName()));
            }
        }
        return "\uFEFF" + output;
    }

    public String expertDirectoryCsv() {
        List<EmergencyExpert> list = sortedApprovedExperts();
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("专家姓名", "所属单位", "职称", "职务", "专业领域", "专业特长", "联系电话");
            for (EmergencyExpert item : list) {
                csv.writeLine(safe(item.getExpertName()), safe(item.getUnit()), safe(item.getTitle()),
                        safe(item.getPost()), safe(item.getField()), safe(item.getSpecialties()), safe(item.getPhone()));
            }
        }
        return "\uFEFF" + output;
    }

    private List<EmergencyExpert> sortedApprovedExperts() {
        List<EmergencyExpert> list = new ArrayList<>(listExperts(null, null, "APPROVED"));
        list.sort(java.util.Comparator
                .comparing((EmergencyExpert e) -> e.getField() == null ? "" : e.getField())
                .thenComparing(e -> e.getExpertName() == null ? "" : e.getExpertName()));
        return list;
    }

    /**
     * 多格式导出专家通讯录（CSV / EXCEL / WORD / PDF）。
     */
    public byte[] exportExpertsByFormat(String format) {
        String fmt = format == null ? "CSV" : format.strip().toUpperCase(java.util.Locale.ROOT);
        if ("CSV".equals(fmt)) {
            return expertDirectoryCsv().getBytes(StandardCharsets.UTF_8);
        }
        List<EmergencyExpert> list = sortedApprovedExperts();
        List<String> headers = List.of("专家姓名", "所属单位", "职称", "职务", "专业领域", "专业特长", "联系电话");
        List<List<String>> rows = new ArrayList<>();
        for (EmergencyExpert item : list) {
            rows.add(List.of(
                    item.getExpertName() == null ? "" : item.getExpertName(),
                    item.getUnit() == null ? "" : item.getUnit(),
                    item.getTitle() == null ? "" : item.getTitle(),
                    item.getPost() == null ? "" : item.getPost(),
                    item.getField() == null ? "" : item.getField(),
                    item.getSpecialties() == null ? "" : item.getSpecialties(),
                    item.getPhone() == null ? "" : item.getPhone()
            ));
        }
        if ("EXCEL".equals(fmt) || "XLSX".equals(fmt)) {
            List<List<Object>> excelRows = rows.stream()
                    .map(r -> (List<Object>) new ArrayList<Object>(r)).toList();
            return com.jtzn.emergency.common.export.ExcelWriter.writeBook(
                    List.of(new com.jtzn.emergency.common.export.ExcelWriter.SheetData(
                            "应急专家通讯录", "共 " + rows.size() + " 名在册已审专家（按专业领域与姓名排序）",
                            headers, excelRows, List.of())));
        }
        if ("WORD".equals(fmt) || "DOCX".equals(fmt)) {
            try (com.jtzn.emergency.common.export.WordWriter writer = new com.jtzn.emergency.common.export.WordWriter()) {
                writer.start("应急专家通讯录").paragraph("共 " + rows.size() + " 名在册已审专家（按专业领域与姓名排序）");
                writer.table(headers, rows);
                return writer.toBytes();
            }
        }
        if ("PDF".equals(fmt)) {
            try (com.jtzn.emergency.common.export.PdfWriter writer = new com.jtzn.emergency.common.export.PdfWriter()) {
                writer.start("应急专家通讯录").paragraph("共 " + rows.size() + " 名在册已审专家（按专业领域与姓名排序）");
                writer.table(headers, rows);
                return writer.toBytes();
            }
        }
        return expertDirectoryCsv().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 导入应急机构 CSV。
     *
     * @param file CSV 文件
     * @return 导入条数
     */
    @Transactional(rollbackFor = Exception.class)
    public int importOrgs(MultipartFile file) {
        support.assertLocalWrite();
        if (file == null || file.isEmpty() || file.getSize() > 512 * 1024) {
            throw new ServiceException("请选择不超过 512KB 的 CSV 文件");
        }
        int count = 0;
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.getBytes())).toString();
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }
            var reader = CsvUtil.getReader(CsvReadConfig.defaultConfig().setSkipEmptyRows(true));
            var data = reader.read(new StringReader(text));
            if (data.getRowCount() == 0) {
                throw new ServiceException("机构导入表头不正确，请先下载模板");
            }
            List<String> headerCells = data.getRow(0).getRawList().stream().map(String::strip).toList();
            boolean withWarehouse = ORG_IMPORT_HEADER.equals(headerCells);
            boolean legacy = ORG_IMPORT_HEADER.subList(0, ORG_IMPORT_HEADER.size() - 1).equals(headerCells);
            if (!withWarehouse && !legacy) {
                throw new ServiceException("机构导入表头不正确，请先下载模板");
            }
            if (data.getRowCount() < 2 || data.getRowCount() > MAX_IMPORT_ROWS + 1) {
                throw new ServiceException("每次导入须含 1 至 200 个机构");
            }
            Map<String, Long> enabledWarehouseIds = withWarehouse ? enabledWarehouseNameMap() : Map.of();
            for (int i = 1; i < data.getRowCount(); i++) {
                CsvRow row = data.getRow(i);
                if (row.size() != headerCells.size()) {
                    throw new ServiceException("第 " + (i + 1) + " 行：列数不正确");
                }
                List<String> cells = row.getRawList().stream().map(String::strip).toList();
                if (cells.get(0).isEmpty()) {
                    throw new ServiceException("第 " + (i + 1) + " 行：机构名称不能为空");
                }
                EmergencyOrg entity = new EmergencyOrg();
                entity.setOrgName(cells.get(0));
                entity.setOrgType(cells.get(1).isEmpty() ? "救援机构" : cells.get(1));
                entity.setCreditCode(cells.get(2));
                entity.setAddress(cells.get(3));
                entity.setPhone(cells.get(4));
                entity.setLeader(cells.get(5));
                entity.setLeaderTitle(cells.get(6));
                entity.setDuties(cells.get(7));
                entity.setCoverage(cells.get(8));
                entity.setEventTypes(cells.get(9));
                try {
                    entity.setStaffCount(cells.get(10).isEmpty() ? 0 : Integer.valueOf(cells.get(10)));
                } catch (NumberFormatException ex) {
                    throw new ServiceException("第 " + (i + 1) + " 行：人员规模须填数字");
                }
                if (withWarehouse) {
                    String warehouseName = cells.size() > 11 ? cells.get(11) : "";
                    if (!warehouseName.isEmpty()) {
                        Long warehouseId = enabledWarehouseIds.get(warehouseName);
                        if (warehouseId == null) {
                            throw new ServiceException("第 " + (i + 1) + " 行：挂载仓库不存在或已停用");
                        }
                        entity.setWarehouseId(warehouseId);
                    }
                }
                entity.setOrgId(support.currentOrgId());
                entity.setAuditStatus("PENDING");
                entity.setDataSource("IMPORT");
                orgMapper.insert(entity);
                count++;
            }
        } catch (IOException | IORuntimeException ex) {
            throw new ServiceException("无法读取文件，请使用 UTF-8 编码的 CSV 模板");
        }
        return count;
    }

    public String orgTemplateCsv() {
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine(ORG_IMPORT_HEADER.toArray(String[]::new));
        }
        return "\uFEFF" + output;
    }

    public String exportStaffCsv() {
        List<Map<String, Object>> rows = listStaff(null, null, null);
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine(STAFF_HEADER.toArray(String[]::new));
            for (Map<String, Object> row : rows) {
                // 空值与占位符统一导出为空串，并走 CsvExportUtils 防公式注入
                csv.writeLine(safe(csvText(row.get("staffName"))), safe(csvText(row.get("gender"))),
                        safe(csvText(row.get("birthMonth"))), safe(csvText(row.get("phone"))),
                        safe(csvText(row.get("post"))), safe(staffStatusText(csvText(row.get("staffStatus")))),
                        safe(csvText(row.get("teamName"))), safe(csvText(row.get("idCard"))));
            }
        }
        return "\uFEFF" + output;
    }

    /**
     * 导出取值：null 与占位符「—」一律转空串。
     *
     * @param value 原始值
     * @return 可安全写入 CSV 的文本
     */
    private String csvText(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        return "null".equals(text) || "—".equals(text) ? "" : text;
    }

    public String staffTemplateCsv() {
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine(STAFF_HEADER.toArray(String[]::new));
        }
        return "\uFEFF" + output;
    }

    /**
     * 导入应急人员 CSV，队伍按名称匹配，导入后待审核。
     *
     * @param file CSV 文件
     * @return 导入条数
     */
    @Transactional(rollbackFor = Exception.class)
    public int importStaff(MultipartFile file) {
        support.assertLocalWrite();
        List<CsvRow> rows = readCsv(file, STAFF_HEADER, "人员");
        Map<String, Long> teamIds = teamMapper.selectList(new LambdaQueryWrapper<RescueTeam>()
                        .eq(RescueTeam::getOrgId, support.currentOrgId())).stream()
                .collect(Collectors.toMap(RescueTeam::getTeamName, RescueTeam::getTeamId, (a, b) -> a));
        int count = 0;
        for (CsvRow row : rows) {
            long line = row.getOriginalLineNumber() + 1;
            List<String> cells = row.getRawList().stream().map(String::strip).toList();
            String name = cells.get(0);
            if (name.isEmpty()) {
                throw new ServiceException("第 " + line + " 行：姓名不能为空");
            }
            String teamName = cells.get(6);
            Long teamId = null;
            if (!teamName.isEmpty()) {
                teamId = teamIds.get(teamName);
                if (teamId == null) {
                    throw new ServiceException("第 " + line + " 行：所属队伍不存在");
                }
            }
            String idCard = cells.get(7);
            if (!idCard.isEmpty()) {
                if (idCard.contains("*")) {
                    throw new ServiceException("第 " + line + " 行：身份证号为脱敏占位，请填写真实身份证号或留空");
                }
                long duplicate = staffMapper.selectCount(new LambdaQueryWrapper<RescueStaff>()
                        .eq(RescueStaff::getIdCard, idCard));
                if (duplicate > 0) {
                    throw new ServiceException("第 " + line + " 行：身份证号已存在");
                }
            }
            RescueStaff staff = new RescueStaff();
            staff.setOrgId(support.currentOrgId());
            staff.setTeamId(teamId);
            staff.setStaffName(name);
            staff.setGender(cells.get(1));
            staff.setBirthMonth(cells.get(2));
            staff.setPhone(cells.get(3));
            staff.setPost(cells.get(4));
            staff.setStaffStatus(staffStatusCode(cells.get(5)));
            staff.setIdCard(idCard.isEmpty() ? null : idCard);
            staff.setAuditStatus("PENDING");
            staff.setDataSource("IMPORT");
            staffMapper.insert(staff);
            count++;
        }
        return count;
    }

    public String exportVehiclesCsv() {
        List<TransportVehicle> rows = listVehicles(null, null);
        Map<Long, String> companies = companyMapper.selectList(new LambdaQueryWrapper<TransportCompany>()
                        .in(TransportCompany::getOrgId, support.readableOrgIds())).stream()
                .collect(Collectors.toMap(TransportCompany::getCompanyId, TransportCompany::getCompanyName, (a, b) -> a));
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine(VEHICLE_HEADER.toArray(String[]::new));
            for (TransportVehicle item : rows) {
                csv.writeLine(safe(item.getPlate()), safe(item.getVehicleType()), safe(item.getCapacity()),
                        safe(companies.getOrDefault(item.getCompanyId(), "")), safe(item.getDriver()),
                        vehicleStatusText(item.getVehicleStatus()), safe(item.getLocation()),
                        item.getInsuranceExpire() == null ? "" : item.getInsuranceExpire().toString(),
                        item.getInspectionExpire() == null ? "" : item.getInspectionExpire().toString(),
                        csvText(item.getWarehouseName()));
            }
        }
        return "\uFEFF" + output;
    }

    public String vehicleTemplateCsv() {
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine(VEHICLE_HEADER.toArray(String[]::new));
        }
        return "\uFEFF" + output;
    }

    /**
     * 导入应急运输车辆 CSV，企业按名称匹配，导入后待审核。
     *
     * @param file CSV 文件
     * @return 导入条数
     */
    @Transactional(rollbackFor = Exception.class)
    public int importVehicles(MultipartFile file) {
        support.assertLocalWrite();
        CsvTable table = readCsvWithOptionalTail(file, VEHICLE_HEADER, "车辆");
        List<CsvRow> rows = table.rows();
        boolean withWarehouse = table.withTail();
        Map<String, Long> companyIds = companyMapper.selectList(new LambdaQueryWrapper<TransportCompany>()
                        .eq(TransportCompany::getOrgId, support.currentOrgId())).stream()
                .collect(Collectors.toMap(TransportCompany::getCompanyName, TransportCompany::getCompanyId, (a, b) -> a));
        Map<String, Long> enabledWarehouseIds = withWarehouse ? enabledWarehouseNameMap() : Map.of();
        int count = 0;
        for (CsvRow row : rows) {
            long line = row.getOriginalLineNumber() + 1;
            List<String> cells = row.getRawList().stream().map(String::strip).toList();
            String plate = cells.get(0);
            String type = cells.get(1);
            if (plate.isEmpty() || type.isEmpty()) {
                throw new ServiceException("第 " + line + " 行：车牌号和车辆类型不能为空");
            }
            long duplicate = vehicleMapper.selectCount(new LambdaQueryWrapper<TransportVehicle>()
                    .eq(TransportVehicle::getOrgId, support.currentOrgId())
                    .eq(TransportVehicle::getPlate, plate));
            if (duplicate > 0) {
                throw new ServiceException("第 " + line + " 行：车牌号已存在");
            }
            Long companyId = null;
            if (!cells.get(3).isEmpty()) {
                companyId = companyIds.get(cells.get(3));
                if (companyId == null) {
                    throw new ServiceException("第 " + line + " 行：所属企业不存在");
                }
            }
            Long warehouseId = null;
            if (withWarehouse) {
                String warehouseName = cells.size() > 9 ? cells.get(9) : "";
                if (!warehouseName.isEmpty()) {
                    warehouseId = enabledWarehouseIds.get(warehouseName);
                    if (warehouseId == null) {
                        throw new ServiceException("第 " + line + " 行：挂载仓库不存在或已停用");
                    }
                }
            }
            TransportVehicle vehicle = new TransportVehicle();
            vehicle.setOrgId(support.currentOrgId());
            vehicle.setWarehouseId(warehouseId);
            vehicle.setPlate(plate);
            vehicle.setVehicleType(type);
            vehicle.setCapacity(cells.get(2));
            vehicle.setCompanyId(companyId);
            vehicle.setDriver(cells.get(4));
            vehicle.setVehicleStatus(vehicleStatusCode(cells.get(5)));
            vehicle.setLocation(cells.get(6));
            vehicle.setInsuranceExpire(parseDate(cells.get(7), line, "保险到期"));
            vehicle.setInspectionExpire(parseDate(cells.get(8), line, "年检到期"));
            vehicle.setAuditStatus("PENDING");
            vehicleMapper.insert(vehicle);
            count++;
        }
        return count;
    }

    /**
     * 读取 CSV 并兼容末尾追加可选列的旧模板（旧表头为完整表头去掉最后一列）。
     *
     * @param file   CSV 文件
     * @param header 新表头（末尾为可选列）
     * @param label  业务名称
     * @return 解析结果（是否带可选列）
     */
    private CsvTable readCsvWithOptionalTail(MultipartFile file, List<String> header, String label) {
        if (file == null || file.isEmpty() || file.getSize() > 512 * 1024) {
            throw new ServiceException("请选择不超过 512KB 的 CSV 文件");
        }
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.getBytes())).toString();
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }
            var reader = CsvUtil.getReader(CsvReadConfig.defaultConfig().setSkipEmptyRows(true));
            var data = reader.read(new StringReader(text));
            if (data.getRowCount() == 0) {
                throw new ServiceException(label + "导入表头不正确，请先下载模板");
            }
            List<String> headerCells = data.getRow(0).getRawList().stream().map(String::strip).toList();
            boolean withTail = header.equals(headerCells);
            boolean legacy = header.subList(0, header.size() - 1).equals(headerCells);
            if (!withTail && !legacy) {
                throw new ServiceException(label + "导入表头不正确，请先下载模板");
            }
            if (data.getRowCount() < 2 || data.getRowCount() > MAX_IMPORT_ROWS + 1) {
                throw new ServiceException("每次导入须含 1 至 200 条" + label);
            }
            List<CsvRow> rows = new ArrayList<>();
            for (int i = 1; i < data.getRowCount(); i++) {
                CsvRow row = data.getRow(i);
                if (row.size() != headerCells.size()) {
                    throw new ServiceException("第 " + (i + 1) + " 行：列数不正确");
                }
                rows.add(row);
            }
            return new CsvTable(rows, withTail);
        } catch (IOException | IORuntimeException ex) {
            throw new ServiceException("无法读取文件，请使用 UTF-8 编码的 CSV 模板");
        }
    }

    /** CSV 解析结果：是否包含末尾可选列。 */
    private record CsvTable(List<CsvRow> rows, boolean withTail) {
    }

    /**
     * 本机构启用仓库名称映射：导入台账挂载仓库时按名称精确匹配，零 N+1。
     *
     * @return 仓库名称 -> 仓库ID
     */
    private Map<String, Long> enabledWarehouseNameMap() {
        return warehouseMapper.selectList(new LambdaQueryWrapper<ResourceWarehouse>()
                        .eq(ResourceWarehouse::getOrgId, support.currentOrgId())
                        .eq(ResourceWarehouse::getStatus, 1)).stream()
                .filter(item -> item.getWarehouseName() != null)
                .collect(Collectors.toMap(ResourceWarehouse::getWarehouseName,
                        ResourceWarehouse::getWarehouseId, (a, b) -> a));
    }

    private List<CsvRow> readCsv(MultipartFile file, List<String> header, String label) {
        if (file == null || file.isEmpty() || file.getSize() > 512 * 1024) {
            throw new ServiceException("请选择不超过 512KB 的 CSV 文件");
        }
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.getBytes())).toString();
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }
            var reader = CsvUtil.getReader(CsvReadConfig.defaultConfig().setSkipEmptyRows(true));
            var data = reader.read(new StringReader(text));
            if (data.getRowCount() == 0
                    || !header.equals(data.getRow(0).getRawList().stream().map(String::strip).toList())) {
                throw new ServiceException(label + "导入表头不正确，请先下载模板");
            }
            if (data.getRowCount() < 2 || data.getRowCount() > MAX_IMPORT_ROWS + 1) {
                throw new ServiceException("每次导入须含 1 至 200 条" + label);
            }
            List<CsvRow> rows = new ArrayList<>();
            for (int i = 1; i < data.getRowCount(); i++) {
                CsvRow row = data.getRow(i);
                if (row.size() != header.size()) {
                    throw new ServiceException("第 " + (i + 1) + " 行：列数不正确");
                }
                rows.add(row);
            }
            return rows;
        } catch (IOException | IORuntimeException ex) {
            throw new ServiceException("无法读取文件，请使用 UTF-8 编码的 CSV 模板");
        }
    }

    private LocalDate parseDate(String value, long line, String label) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException ex) {
            throw new ServiceException("第 " + line + " 行：" + label + "格式应为 yyyy-MM-dd");
        }
    }

    private String staffStatusText(String code) {
        return switch (code) {
            case "STANDBY" -> "备勤";
            case "LEAVE" -> "休假";
            case "TRAINING" -> "培训";
            default -> "在岗";
        };
    }

    private String staffStatusCode(String text) {
        return switch (text) {
            case "备勤" -> "STANDBY";
            case "休假" -> "LEAVE";
            case "培训" -> "TRAINING";
            default -> "ON_DUTY";
        };
    }

    private String vehicleStatusText(String code) {
        return switch (code) {
            case "IN_USE" -> "在用";
            case "REPAIR" -> "维修";
            case "DISABLED" -> "停用";
            default -> "可用";
        };
    }

    private String vehicleStatusCode(String text) {
        return switch (text) {
            case "在用" -> "IN_USE";
            case "维修" -> "REPAIR";
            case "停用" -> "DISABLED";
            default -> "AVAILABLE";
        };
    }

    // ------------------------------------------------------------------ 内部

    private EmergencyOrg requireOrg(Long id) {
        EmergencyOrg entity = orgMapper.selectById(id);
        if (entity == null || !support.readableOrgIds().contains(entity.getOrgId())) {
            throw new ServiceException("应急机构不存在或不在当前范围");
        }
        if (!support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("上级只读：请切换为本级机构后操作");
        }
        return entity;
    }

    private RescueTeam requireTeam(Long id) {
        RescueTeam entity = teamMapper.selectById(id);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("队伍不存在或无权操作");
        }
        return entity;
    }

    private RescueStaff requireReadableStaff(Long id) {
        RescueStaff entity = staffMapper.selectById(id);
        if (entity == null || !support.readableOrgIds().contains(entity.getOrgId())) {
            throw new ServiceException("人员不存在或不在当前范围");
        }
        return entity;
    }

    private RescueStaff requireStaff(Long id) {
        RescueStaff entity = staffMapper.selectById(id);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("人员不存在或无权操作");
        }
        return entity;
    }

    private EmergencyExpert requireExpert(Long id) {
        EmergencyExpert entity = expertMapper.selectById(id);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("专家不存在或无权操作");
        }
        return entity;
    }

    private TransportCompany requireCompany(Long id) {
        TransportCompany entity = companyMapper.selectById(id);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("运输企业不存在或无权操作");
        }
        return entity;
    }

    private TransportVehicle requireVehicle(Long id) {
        TransportVehicle entity = vehicleMapper.selectById(id);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("车辆不存在或无权操作");
        }
        return entity;
    }

    private TransportDriver requireDriver(Long id) {
        TransportDriver entity = driverMapper.selectById(id);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("驾驶员不存在或无权操作");
        }
        return entity;
    }

    private Map<Long, String> orgNameMap() {
        return orgMapper.selectList(new LambdaQueryWrapper<EmergencyOrg>()
                        .in(EmergencyOrg::getOrgId, support.readableOrgIds())).stream()
                .collect(Collectors.toMap(EmergencyOrg::getEmergencyOrgId, EmergencyOrg::getOrgName, (a, b) -> a));
    }

    /**
     * 批量取仓库名称，供台账列表回填挂载仓库名称，避免逐行查库。
     *
     * @param orgIds 机构范围
     * @return 仓库ID与名称映射
     */
    private Map<Long, String> warehouseNameMap(Set<Long> orgIds) {
        if (orgIds == null || orgIds.isEmpty()) {
            return java.util.Collections.emptyMap();
        }
        return warehouseMapper.selectList(new LambdaQueryWrapper<com.jtzn.emergency.resource.entity.ResourceWarehouse>()
                        .in(com.jtzn.emergency.resource.entity.ResourceWarehouse::getOrgId, orgIds)).stream()
                .collect(Collectors.toMap(
                        com.jtzn.emergency.resource.entity.ResourceWarehouse::getWarehouseId,
                        com.jtzn.emergency.resource.entity.ResourceWarehouse::getWarehouseName, (a, b) -> a));
    }

    /**
     * 批量回填专家挂载仓库名称。
     *
     * @param rows 专家行
     */
    private void fillExpertWarehouseName(List<EmergencyExpert> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Map<Long, String> warehouseNames = warehouseNameMap(support.readableOrgIds());
        for (EmergencyExpert item : rows) {
            item.setWarehouseName(item.getWarehouseId() == null
                    ? null : warehouseNames.get(item.getWarehouseId()));
        }
    }

    /**
     * 校验台账挂载仓库：必须属于当前机构；已停用仓库仅允许编辑原绑定记录时原样保留。
     *
     * @param requestWarehouseId  请求挂载的仓库ID，可空
     * @param existingWarehouseId 记录原挂载仓库ID，新增时为空
     */
    private void validateMountWarehouse(Long requestWarehouseId, Long existingWarehouseId) {
        if (requestWarehouseId == null) {
            return;
        }
        var warehouse = warehouseMapper.selectById(requestWarehouseId);
        if (warehouse == null || !support.currentOrgId().equals(warehouse.getOrgId())) {
            throw new ServiceException("所属仓库不存在或不属于当前机构");
        }
        if (!Integer.valueOf(1).equals(warehouse.getStatus())
                && !requestWarehouseId.equals(existingWarehouseId)) {
            throw new ServiceException("该仓库已停用，请选择其他启用仓库");
        }
    }

    private Set<String> requiredCerts(String eventType) {
        Map<String, Set<String>> rules = new HashMap<>();
        rules.put("危化品泄漏", Set.of("危化品处置资格证"));
        rules.put("隧道事故", Set.of("消防设施操作员", "应急救援员（三级）"));
        rules.put("交通事故", Set.of("A2 驾驶证", "应急救援员（三级）", "起重机械操作证"));
        rules.put("恶劣天气", Set.of("除雪设备操作证", "A2 驾驶证"));
        rules.put("防汛排涝", Set.of("抽排水设备操作证", "A2 驾驶证"));
        // 兼容全站统一事件类型字典中的标准名称
        rules.put("危险货物运输", Set.of("危化品处置资格证", "A2 驾驶证"));
        rules.put("水毁灾害", Set.of("抽排水设备操作证", "A2 驾驶证"));
        rules.put("冰雪灾害", Set.of("除雪设备操作证", "A2 驾驶证"));
        return rules.getOrDefault(eventType, Set.of());
    }

    private String certStateOf(List<StaffCert> certs, LocalDate today, int warnDays) {
        if (certs.isEmpty()) {
            return "NONE";
        }
        boolean expiring = false;
        for (StaffCert cert : certs) {
            if (cert.getExpireDate() == null) {
                continue;
            }
            long days = java.time.temporal.ChronoUnit.DAYS.between(today, cert.getExpireDate());
            if (days < 0) {
                return "EXPIRED";
            }
            if (days <= warnDays) {
                expiring = true;
            }
        }
        return expiring ? "EXPIRING" : "VALID";
    }

    /**
     * 导出驾驶员台账。
     *
     * @return CSV 内容
     */
    public String exportDriversCsv() {
        List<TransportDriver> rows = listDrivers(null, null);
        Map<Long, String> companies = companyMapper.selectList(new LambdaQueryWrapper<TransportCompany>()
                        .in(TransportCompany::getOrgId, support.readableOrgIds())).stream()
                .collect(Collectors.toMap(TransportCompany::getCompanyId, TransportCompany::getCompanyName, (a, b) -> a));
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("姓名", "所属企业", "联系电话", "准驾车型", "技能分类", "驾驶证号", "驾驶证有效期", "状态", "出勤次数");
            for (TransportDriver item : rows) {
                csv.writeLine(safe(item.getDriverName()), safe(companies.getOrDefault(item.getCompanyId(), "")),
                        safe(item.getPhone()), safe(item.getLicenseType()), safe(item.getSkillType()),
                        safe(item.getLicenseNo()),
                        item.getLicenseExpire() == null ? "" : item.getLicenseExpire().toString(),
                        driverStatusText(item.getDriverStatus()),
                        String.valueOf(item.getTrips() == null ? 0 : item.getTrips()));
            }
        }
        return "\uFEFF" + output;
    }

    private String driverStatusText(String code) {
        return switch (code == null ? "" : code) {
            case "STANDBY" -> "备勤";
            case "LEAVE" -> "休假";
            default -> "在岗";
        };
    }

    private String maskIdCard(String idCard) {
        if (idCard == null || idCard.length() < 8) {
            return idCard;
        }
        return idCard.substring(0, 6) + "********" + idCard.substring(idCard.length() - 4);
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }

    /** 统一走 CsvExportUtils，防公式注入口径全平台一致。 */
    private String safe(String value) {
        return com.jtzn.emergency.common.export.CsvExportUtils.safe(value);
    }
}
