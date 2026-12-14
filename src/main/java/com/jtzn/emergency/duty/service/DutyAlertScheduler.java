package com.jtzn.emergency.duty.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.duty.entity.DutyHandover;
import com.jtzn.emergency.duty.entity.DutyPatrolTask;
import com.jtzn.emergency.duty.mapper.DutyHandoverMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolTaskMapper;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.template.CommonTemplateService;
import org.springframework.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 值守预警统一扫描：交接超时、巡查到点未执行、整改到期。
 * 是否投递、投给谁由通知规则决定，规则停用后不再产生通知。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DutyAlertScheduler {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final String STATUS_REVIEW = "REVIEW";
    private static final String STATUS_PENDING = "PENDING";
    private static final String REVIEW_PERMISSION = "emg:duty:handover:review";
    private static final String SCENE_HANDOVER_OVERDUE = "HANDOVER_OVERDUE";
    private static final String SCENE_PATROL_OVERDUE = "PATROL_OVERDUE";
    private static final String SCENE_PATROL_RECTIFY = "PATROL_RECTIFY_DUE";
    private static final String SCENE_DOCUMENT_OVERDUE = "DOCUMENT_APPROVAL_OVERDUE";
    private static final String SCENE_ATTENDANCE_EXCEPTION = "ATTENDANCE_EXCEPTION";
    private static final String SCENE_RESOURCE_CERT = "RESOURCE_CERT_EXPIRING";
    private static final String SCENE_SCHEDULE_DUE = "SCHEDULE_NEXT_MONTH_DUE";
    private static final String SCENE_ASSURANCE_DUE = "ASSURANCE_DUE_SOON";
    private static final String SCENE_TRANSFER_DUE = "TRANSFER_DUE_SOON";
    private static final String SCENE_TRANSPORT_CERT = "TRANSPORT_CERT_EXPIRING";
    private static final String SCENE_CONTACT_BIRTHDAY = "CONTACT_BIRTHDAY";
    private static final String ATTENDANCE_PERMISSION = "emg:duty:attendance:handle";
    private static final int BATCH_LIMIT = 200;
    private static final int PATROL_GRACE_MINUTES = 30;
    /** 临期判定窗口：距时限不足 24 小时即提醒 */
    private static final int DUE_SOON_HOURS = 24;
    /** 运力证照默认提前预警天数（可在 emg_resource_setting.cert_warn_days 覆盖） */
    private static final int TRANSPORT_CERT_WARN_DAYS = 30;
    /** 通讯录生日提前提醒天数 */
    private static final int BIRTHDAY_WARN_DAYS = 3;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("MM-dd HH:mm");
    private static final DateTimeFormatter BIRTHDAY_FORMAT = DateTimeFormatter.ofPattern("MM-dd");

    private final BizScope bizScope;
    private final DutyHandoverMapper handoverMapper;
    private final DutyPatrolTaskMapper patrolTaskMapper;
    private final DutyNoticeService dutyNoticeService;
    private final NamedParameterJdbcTemplate jdbc;
    private final CommonTemplateService templateService;

    /**
     * 每分钟扫描一次到期事项，单个场景失败不影响其他场景。
     */
    @Scheduled(initialDelayString = "${emergency.duty.alert.initial-delay-ms:20000}",
            fixedDelayString = "${emergency.duty.alert.poll-ms:60000}")
    public void scan() {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        try {
            scanHandovers(now);
        } catch (RuntimeException ex) {
            log.warn("交接超时扫描失败", ex);
        }
        try {
            scanPatrolOverdue(now);
        } catch (RuntimeException ex) {
            log.warn("巡查超时扫描失败", ex);
        }
        try {
            scanRectifyDue(now);
        } catch (RuntimeException ex) {
            log.warn("整改到期扫描失败", ex);
        }
        try {
            scanDocumentApproval(now);
        } catch (RuntimeException ex) {
            log.warn("收发文审批超时扫描失败", ex);
        }
        try {
            scanAttendance(now);
        } catch (RuntimeException ex) {
            log.warn("考勤异常提醒扫描失败", ex);
        }
        try {
            scanResourceCerts(now);
        } catch (RuntimeException ex) {
            log.warn("资源资质到期扫描失败", ex);
        }
        try {
            scanNextMonthSchedule(now);
        } catch (RuntimeException ex) {
            log.warn("下月排班未发布扫描失败", ex);
        }
        try {
            scanAssuranceDue(now);
        } catch (RuntimeException ex) {
            log.warn("保障任务临期扫描失败", ex);
        }
        try {
            scanTransferDue(now);
        } catch (RuntimeException ex) {
            log.warn("转接咨诉临期扫描失败", ex);
        }
        try {
            scanTransportCerts(now);
        } catch (RuntimeException ex) {
            log.warn("运力证照到期扫描失败", ex);
        }
        try {
            scanContactBirthdays(now);
        } catch (RuntimeException ex) {
            log.warn("通讯录生日提醒扫描失败", ex);
        }
    }

    /**
     * 保障任务临期/超期提醒：扫描已指派、办理中与退回待整改且时限不足 24 小时或已逾期的任务，
     * 向承办人推送提醒，按「任务+日期」去重，同一天多次扫描只提醒一次。
     *
     * @param now 当前时间
     */
    private void scanAssuranceDue(LocalDateTime now) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT task_id taskId,org_id orgId,task_no taskNo,title,due_at dueAt,owner_id ownerId,owner_name ownerName"
                        + " FROM emg_duty_assurance_task"
                        + " WHERE deleted=0 AND status IN ('ASSIGNED','IN_PROGRESS','RETURNED')"
                        + " AND due_at IS NOT NULL AND due_at <= :limit"
                        + " ORDER BY due_at LIMIT " + BATCH_LIMIT,
                new MapSqlParameterSource("limit", now.plusHours(DUE_SOON_HOURS)));
        for (Map<String, Object> row : rows) {
            Long ownerId = numberOrNull(row.get("ownerId"));
            if (ownerId == null) {
                continue;
            }
            Long orgId = ((Number) row.get("orgId")).longValue();
            Long taskId = ((Number) row.get("taskId")).longValue();
            LocalDateTime dueAt = toLocalDateTime(row.get("dueAt"));
            String dueState = dueState(dueAt, now);
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("orgName", orgName(orgId));
            vars.put("taskTitle", String.valueOf(row.get("title")));
            vars.put("taskNo", String.valueOf(row.get("taskNo")));
            vars.put("dueAt", dueAt.format(TIME_FORMAT));
            vars.put("dueState", dueState);
            String title = templateService.title(orgId, SCENE_ASSURANCE_DUE, vars);
            String content = templateService.content(orgId, SCENE_ASSURANCE_DUE, vars);
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_ASSURANCE_DUE)
                    .orgId(orgId)
                    .bizType("DUTY_ASSURANCE")
                    .bizId(taskId)
                    .bizPath("/duty/assurance?taskId=" + taskId)
                    .title(title == null ? "保障任务临期：" + row.get("title") : title)
                    .content(content == null
                            ? "保障任务「" + row.get("title") + "」" + dueState + "，时限 " + dueAt.format(TIME_FORMAT)
                            : content)
                    .dedupKey("ASSURANCE_DUE_SOON:" + taskId + ":" + now.toLocalDate())
                    .receiverIds(List.of(ownerId))
                    .build());
        }
    }

    /**
     * 转接咨诉临期/超期提醒：扫描未闭环且时限不足 24 小时或已逾期的任务，
     * 向承办人推送（无承办人时退回发起人），按「任务+日期」去重。
     *
     * @param now 当前时间
     */
    private void scanTransferDue(LocalDateTime now) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT task_id taskId,org_id orgId,task_no taskNo,title,due_at dueAt,assignee_id assigneeId,create_by createBy"
                        + " FROM emg_duty_transfer_task"
                        + " WHERE deleted=0 AND status NOT IN ('CLOSED','CANCELLED')"
                        + " AND due_at IS NOT NULL AND due_at <= :limit"
                        + " ORDER BY due_at LIMIT " + BATCH_LIMIT,
                new MapSqlParameterSource("limit", now.plusHours(DUE_SOON_HOURS)));
        for (Map<String, Object> row : rows) {
            Long receiver = numberOrNull(row.get("assigneeId"));
            if (receiver == null) {
                receiver = numberOrNull(row.get("createBy"));
            }
            if (receiver == null) {
                continue;
            }
            Long orgId = ((Number) row.get("orgId")).longValue();
            Long taskId = ((Number) row.get("taskId")).longValue();
            LocalDateTime dueAt = toLocalDateTime(row.get("dueAt"));
            String dueState = dueState(dueAt, now);
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("orgName", orgName(orgId));
            vars.put("taskTitle", String.valueOf(row.get("title")));
            vars.put("taskNo", String.valueOf(row.get("taskNo")));
            vars.put("dueAt", dueAt.format(TIME_FORMAT));
            vars.put("dueState", dueState);
            String title = templateService.title(orgId, SCENE_TRANSFER_DUE, vars);
            String content = templateService.content(orgId, SCENE_TRANSFER_DUE, vars);
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_TRANSFER_DUE)
                    .orgId(orgId)
                    .bizType("DUTY_TRANSFER")
                    .bizId(taskId)
                    .bizPath("/duty/communications?tab=TRANSFER")
                    .title(title == null ? "转接咨诉临期：" + row.get("title") : title)
                    .content(content == null
                            ? "转接咨诉「" + row.get("title") + "」" + dueState + "，时限 " + dueAt.format(TIME_FORMAT)
                            : content)
                    .dedupKey("TRANSFER_DUE_SOON:" + taskId + ":" + now.toLocalDate())
                    .receiverIds(List.of(receiver))
                    .build());
        }
    }

    /**
     * 运力证照到期提醒：车辆保险/年检与驾驶员驾照已过期或剩余天数不超过预警天数的，
     * 按机构汇总推送给运力管理员，按「机构+日期」去重。
     *
     * @param now 当前时间
     */
    private void scanTransportCerts(LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        Map<Long, Integer> warnDays = new LinkedHashMap<>();
        jdbc.queryForList("SELECT org_id orgId, cert_warn_days warnDays FROM emg_resource_setting WHERE deleted=0",
                        new MapSqlParameterSource())
                .forEach(row -> warnDays.put(((Number) row.get("orgId")).longValue(),
                        ((Number) row.get("warnDays")).intValue()));
        List<Long> orgIds = jdbc.queryForList(
                "SELECT DISTINCT org_id FROM ("
                        + " SELECT org_id FROM emg_resource_transport_vehicle WHERE deleted=0 AND audit_status='APPROVED'"
                        + " UNION SELECT org_id FROM emg_resource_transport_driver WHERE deleted=0 AND audit_status='APPROVED'"
                        + ") t",
                new MapSqlParameterSource(), Long.class);
        for (Long orgId : orgIds) {
            int days = warnDays.getOrDefault(orgId, TRANSPORT_CERT_WARN_DAYS);
            LocalDate limit = today.plusDays(days);
            List<Map<String, Object>> vehicles = jdbc.queryForList(
                    "SELECT plate, insurance_expire insuranceExpire, inspection_expire inspectionExpire"
                            + " FROM emg_resource_transport_vehicle"
                            + " WHERE org_id=:orgId AND deleted=0 AND audit_status='APPROVED'"
                            + " AND ((insurance_expire IS NOT NULL AND insurance_expire <= :limit)"
                            + "   OR (inspection_expire IS NOT NULL AND inspection_expire <= :limit))"
                            + " ORDER BY insurance_expire LIMIT 20",
                    new MapSqlParameterSource("orgId", orgId).addValue("limit", limit));
            List<Map<String, Object>> drivers = jdbc.queryForList(
                    "SELECT driver_name driverName, license_expire licenseExpire"
                            + " FROM emg_resource_transport_driver"
                            + " WHERE org_id=:orgId AND deleted=0 AND audit_status='APPROVED'"
                            + " AND license_expire IS NOT NULL AND license_expire <= :limit"
                            + " ORDER BY license_expire LIMIT 20",
                    new MapSqlParameterSource("orgId", orgId).addValue("limit", limit));
            if (vehicles.isEmpty() && drivers.isEmpty()) {
                continue;
            }
            Set<Long> receivers = new LinkedHashSet<>(
                    dutyNoticeService.receiversByPermission(orgId, "resource:transport:edit"));
            receivers.remove(null);
            if (receivers.isEmpty()) {
                continue;
            }
            int certCount = vehicles.size() + drivers.size();
            StringBuilder summary = new StringBuilder();
            for (Map<String, Object> vehicle : vehicles) {
                if (summary.length() > 0) {
                    summary.append("；");
                }
                summary.append("车辆 ").append(vehicle.get("plate")).append(" ")
                        .append(certText("保险", vehicle.get("insuranceExpire"), today))
                        .append("、").append(certText("年检", vehicle.get("inspectionExpire"), today));
            }
            for (Map<String, Object> driver : drivers) {
                if (summary.length() > 0) {
                    summary.append("；");
                }
                summary.append("驾驶员 ").append(driver.get("driverName")).append(" ")
                        .append(certText("驾照", driver.get("licenseExpire"), today));
            }
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("orgName", orgName(orgId));
            vars.put("certCount", String.valueOf(certCount));
            vars.put("itemSummary", summary.toString());
            String title = templateService.title(orgId, SCENE_TRANSPORT_CERT, vars);
            String content = templateService.content(orgId, SCENE_TRANSPORT_CERT, vars);
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_TRANSPORT_CERT)
                    .orgId(orgId)
                    .bizType("RESOURCE_TRANSPORT")
                    .bizId(orgId)
                    .bizPath("/resource/ledger?tab=transport")
                    .title(title == null ? "运力证照到期提醒：" + certCount + " 项" : title)
                    .content(content == null ? summary.toString() : content)
                    .dedupKey("TRANSPORT_CERT_EXPIRING:" + orgId + ":" + today)
                    .receiverIds(new ArrayList<>(receivers))
                    .build());
        }
    }

    /**
     * 通讯录生日提醒：联系人生日落在今天至未来 3 天内，提醒该联系人所属的个人通讯录主人。
     *
     * @param now 当前时间
     */
    private void scanContactBirthdays(LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        // emg_duty_contact 为物理删除表（无 deleted 列），删除即移出通讯录，不能再按软删除过滤
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT contact_id contactId,org_id orgId,owner_id ownerId,display_name displayName,"
                        + "birthday,category FROM emg_duty_contact"
                        + " WHERE owner_id IS NOT NULL AND birthday IS NOT NULL"
                        + " ORDER BY contact_id LIMIT " + BATCH_LIMIT,
                new MapSqlParameterSource());
        for (Map<String, Object> row : rows) {
            LocalDate birthday = toLocalDate(row.get("birthday"));
            if (birthday == null) {
                continue;
            }
            long offset = birthdayOffset(birthday, today);
            if (offset < 0 || offset > BIRTHDAY_WARN_DAYS) {
                continue;
            }
            Long ownerId = numberOrNull(row.get("ownerId"));
            if (ownerId == null) {
                continue;
            }
            Long orgId = ((Number) row.get("orgId")).longValue();
            Long contactId = ((Number) row.get("contactId")).longValue();
            String birthdayText = offset == 0 ? "今天生日"
                    : offset + " 天后生日（" + birthday.format(BIRTHDAY_FORMAT) + "）";
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("orgName", orgName(orgId));
            vars.put("contactName", String.valueOf(row.get("displayName")));
            vars.put("contactTitle", row.get("category") == null ? "" : " · " + row.get("category"));
            vars.put("birthdayText", birthdayText);
            String title = templateService.title(orgId, SCENE_CONTACT_BIRTHDAY, vars);
            String content = templateService.content(orgId, SCENE_CONTACT_BIRTHDAY, vars);
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_CONTACT_BIRTHDAY)
                    .orgId(orgId)
                    .bizType("DUTY_CONTACT")
                    .bizId(contactId)
                    .bizPath("/duty/communications?tab=DIRECTORY")
                    .title(title == null ? "通讯录生日提醒：" + row.get("displayName") : title)
                    .content(content == null ? row.get("displayName") + " " + birthdayText : content)
                    .dedupKey("CONTACT_BIRTHDAY:" + contactId + ":" + today.getYear())
                    .receiverIds(List.of(ownerId))
                    .build());
        }
    }

    /**
     * 临期状态文案：已逾期 X 小时 / 剩余 X 小时。
     *
     * @param dueAt 时限
     * @param now   当前时间
     * @return 状态文案
     */
    private String dueState(LocalDateTime dueAt, LocalDateTime now) {
        long minutes = Duration.between(now, dueAt).toMinutes();
        if (minutes < 0) {
            long overdue = Math.max(1, -minutes);
            return overdue >= 60 ? "已逾期 " + (overdue / 60) + " 小时" : "已逾期 " + overdue + " 分钟";
        }
        long remain = Math.max(1, minutes);
        return remain >= 60 ? "剩余 " + (remain / 60) + " 小时" : "剩余 " + remain + " 分钟";
    }

    /**
     * 证照到期文案。
     *
     * @param label 证照名称
     * @param value 到期日期
     * @param today 今天
     * @return 文案，无日期时返回「未登记」
     */
    private String certText(String label, Object value, LocalDate today) {
        LocalDate date = toLocalDate(value);
        if (date == null) {
            return label + "未登记";
        }
        long days = ChronoUnit.DAYS.between(today, date);
        if (days < 0) {
            return label + "已过期 " + (-days) + " 天";
        }
        return label + (days == 0 ? "今天到期" : " " + days + " 天后到期");
    }

    /**
     * 生日与今天的间隔天数（按每年重复的月日计算，跨年自动折算）。
     *
     * @param birthday 生日
     * @param today    今天
     * @return 间隔天数，生日不在窗口内时返回 -1
     */
    private long birthdayOffset(LocalDate birthday, LocalDate today) {
        java.time.MonthDay target = java.time.MonthDay.from(birthday);
        for (int i = 0; i <= BIRTHDAY_WARN_DAYS; i++) {
            LocalDate candidate = today.plusDays(i);
            if (java.time.MonthDay.from(candidate).equals(target)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 兼容 DATE/DATETIME 与字符串返回类型的日期解析。
     *
     * @param value 数据库日期
     * @return 本地日期，无法解析返回 null
     */
    private LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate date) {
            return date;
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime.toLocalDate();
        }
        try {
            return LocalDate.parse(String.valueOf(value).substring(0, 10));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * 数值列转 Long，空值返回 null。
     *
     * @param value 列值
     * @return 长整型
     */
    private Long numberOrNull(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    /**
     * 每月 25 日起检查下月排班是否已发布，未发布时提醒有生成/发布权限的人员。
     *
     * @param now 当前时间
     */
    private void scanNextMonthSchedule(LocalDateTime now) {
        if (now.getDayOfMonth() < 25) {
            return;
        }
        String nextMonth = YearMonth.from(now).plusMonths(1).toString();
        List<Long> orgIds = jdbc.queryForList(
                "SELECT DISTINCT sh.org_id FROM emg_duty_shift sh"
                        + " WHERE sh.deleted=0 AND sh.status=1"
                        + " AND EXISTS (SELECT 1 FROM emg_duty_group g"
                        + " WHERE g.org_id=sh.org_id AND g.deleted=0 AND g.status=1)",
                new MapSqlParameterSource(), Long.class);
        long remainDays = ChronoUnit.DAYS.between(now.toLocalDate(), YearMonth.parse(nextMonth).atDay(1));
        for (Long orgId : orgIds) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT status FROM emg_duty_schedule"
                            + " WHERE org_id=:orgId AND schedule_month=:month AND deleted=0 LIMIT 1",
                    new MapSqlParameterSource("orgId", orgId).addValue("month", nextMonth));
            boolean exists = !rows.isEmpty();
            if (exists && "PUBLISHED".equals(String.valueOf(rows.get(0).get("status")))) {
                continue;
            }
            Set<Long> receivers = new LinkedHashSet<>();
            receivers.addAll(dutyNoticeService.receiversByPermission(orgId, "emg:duty:schedule:publish"));
            receivers.addAll(dutyNoticeService.receiversByPermission(orgId, "emg:duty:schedule:generate"));
            receivers.remove(null);
            if (receivers.isEmpty()) {
                continue;
            }
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_SCHEDULE_DUE)
                    .orgId(orgId)
                    .bizType("DUTY_SCHEDULE")
                    .bizId(orgId)
                    .bizPath("/duty/schedule?month=" + nextMonth)
                    .title(nextMonth + " 值班排班尚未发布")
                    .content("距离下月生效仅剩 " + Math.max(0, remainDays) + " 天，当前状态："
                            + (exists ? "草稿编制中" : "尚未生成") + "，请尽快完成排班发布。")
                    .dedupKey("schedule:due:" + orgId + ":" + nextMonth)
                    .receiverIds(new ArrayList<>(receivers))
                    .build());
        }
    }

    /**
     * 应急人员资质到期提醒：涵盖「已过期」与「warnDays 天内到期」，按机构汇总提醒资源管理员与本人。
     *
     * @param now 当前时间
     */
    private void scanResourceCerts(LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        Map<Long, Integer> warnDays = new LinkedHashMap<>();
        jdbc.queryForList("SELECT org_id orgId, cert_warn_days warnDays FROM emg_resource_setting WHERE deleted=0",
                        new MapSqlParameterSource())
                .forEach(row -> warnDays.put(((Number) row.get("orgId")).longValue(),
                        ((Number) row.get("warnDays")).intValue()));
        // 联表人员表去孤儿：人员已删除或已转机构的资质不再提醒
        List<Long> orgIds = jdbc.queryForList(
                "SELECT DISTINCT c.org_id FROM emg_resource_staff_cert c"
                        + " INNER JOIN emg_resource_rescue_staff s"
                        + " ON s.staff_id=c.staff_id AND s.deleted=0"
                        + " WHERE c.deleted=0 AND c.expire_date IS NOT NULL",
                new MapSqlParameterSource(), Long.class);
        for (Long orgId : orgIds) {
            int days = warnDays.getOrDefault(orgId, 60);
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT COUNT(DISTINCT c.staff_id) certCount, MIN(c.expire_date) nearest"
                            + " FROM emg_resource_staff_cert c"
                            + " INNER JOIN emg_resource_rescue_staff s"
                            + " ON s.staff_id=c.staff_id AND s.deleted=0"
                            + " WHERE c.org_id=:orgId AND c.deleted=0 AND c.expire_date IS NOT NULL"
                            // 已过期（<= 今天）与即将到期统一纳入，避免过期后反而静默
                            + " AND c.expire_date <= :limit",
                    new MapSqlParameterSource("orgId", orgId)
                            .addValue("limit", today.plusDays(days)));
            if (rows.isEmpty() || ((Number) rows.get(0).get("certCount")).longValue() == 0) {
                continue;
            }
            Set<Long> receivers = new LinkedHashSet<>(
                    dutyNoticeService.receiversByPermission(orgId, "resource:staff:cert"));
            if (receivers.isEmpty()) {
                receivers.addAll(dutyNoticeService.receiversByPermission(orgId, "resource:staff:edit"));
            }
            // 同步通知资质本人：按人员手机号匹配本机构启用账号
            receivers.addAll(staffUserIdsByPhone(orgId, today.plusDays(days)));
            receivers.remove(null);
            if (receivers.isEmpty()) {
                continue;
            }
            long count = ((Number) rows.get(0).get("certCount")).longValue();
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("orgName", orgName(orgId));
            vars.put("count", String.valueOf(count));
            vars.put("nearest", String.valueOf(rows.get(0).get("nearest")));
            vars.put("warnDays", String.valueOf(days));
            String title = templateService.title(orgId, SCENE_RESOURCE_CERT, vars);
            String content = templateService.content(orgId, SCENE_RESOURCE_CERT, vars);
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_RESOURCE_CERT)
                    .orgId(orgId)
                    .bizType("RESOURCE_CERT")
                    .bizId(orgId)
                    .bizPath("/resource/ledger?tab=staff&subTab=person&certState=WARN")
                    .title(title == null ? "应急人员资质到期提醒：" + count + " 人" : title)
                    .content(content == null
                            ? "最近到期日期 " + rows.get(0).get("nearest") + "，请及时安排续期或补充人员" : content)
                    .dedupKey("RESOURCE_CERT_EXPIRING:" + orgId + ":" + today)
                    .receiverIds(new ArrayList<>(receivers))
                    .build());
        }
    }

    /**
     * 资质即将到期/已过期人员对应的本机构启用账号，用于把提醒同步发给本人。
     *
     * @param orgId 机构ID
     * @param limit 到期上限日期
     * @return 用户ID集合
     */
    private Set<Long> staffUserIdsByPhone(Long orgId, LocalDate limit) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT DISTINCT u.user_id userId FROM emg_resource_staff_cert c"
                        + " INNER JOIN emg_resource_rescue_staff s"
                        + " ON s.staff_id=c.staff_id AND s.deleted=0"
                        + " INNER JOIN sys_user u ON u.org_id=s.org_id AND u.deleted=0 AND u.status=1"
                        + " AND REPLACE(TRIM(s.phone),' ','')=REPLACE(TRIM(u.phone),' ','')"
                        + " WHERE c.org_id=:orgId AND c.deleted=0 AND c.expire_date IS NOT NULL"
                        + " AND s.phone IS NOT NULL AND TRIM(s.phone)<>'' AND c.expire_date <= :limit",
                new MapSqlParameterSource("orgId", orgId).addValue("limit", limit));
        Set<Long> ids = new LinkedHashSet<>();
        for (Map<String, Object> row : rows) {
            if (row.get("userId") != null) {
                ids.add(((Number) row.get("userId")).longValue());
            }
        }
        return ids;
    }

    private String orgName(Long orgId) {
        // 统一委托 BizScope，不再各写一套机构名查询
        String name = bizScope.orgName(orgId);
        return StringUtils.hasText(name) ? name : "本单位";
    }

    /**
     * 当天出现迟到、早退或缺勤时，提醒本人与机构考勤管理人员。
     * 仅对启用了“考勤提醒”的机构生效，已处理的异常不再提醒。
     *
     * @param now 当前时间
     */
    private void scanAttendance(LocalDateTime now) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT a.attendance_id attendanceId,a.org_id orgId,a.user_id userId,a.attendance_status status,"
                        + "a.late_minutes lateMinutes,a.early_minutes earlyMinutes,a.shift_name shiftName,u.nick_name userName"
                        + " FROM emg_duty_attendance a"
                        + " LEFT JOIN sys_user u ON u.user_id=a.user_id"
                        + " WHERE a.deleted=0 AND a.attendance_date IN (:today,:yesterday)"
                        + " AND a.attendance_status IN ('LATE','EARLY','ABSENT')"
                        + " AND (a.exception_handled IS NULL OR a.exception_handled=0)"
                        // 未单独配置提醒开关的机构默认启用，只有显式关闭（reminder_enabled=0）才跳过
                        + " AND NOT EXISTS (SELECT 1 FROM emg_duty_attendance_rule r"
                        + " WHERE r.org_id=a.org_id AND r.deleted=0 AND r.reminder_enabled=0)"
                        + " ORDER BY a.attendance_id LIMIT " + BATCH_LIMIT,
                new MapSqlParameterSource("today", now.toLocalDate())
                        .addValue("yesterday", now.toLocalDate().minusDays(1)));
        for (Map<String, Object> row : rows) {
            Long orgId = ((Number) row.get("orgId")).longValue();
            Long attendanceId = ((Number) row.get("attendanceId")).longValue();
            Set<Long> receivers = new LinkedHashSet<>(
                    dutyNoticeService.receiversByPermission(orgId, ATTENDANCE_PERMISSION));
            if (row.get("userId") != null) {
                receivers.add(((Number) row.get("userId")).longValue());
            }
            receivers.remove(null);
            if (receivers.isEmpty()) {
                continue;
            }
            String status = String.valueOf(row.get("status"));
            String label = switch (status) {
                case "LATE" -> "迟到";
                case "EARLY" -> "早退";
                default -> "缺勤";
            };
            String detail = switch (status) {
                case "LATE" -> "迟到 " + number(row.get("lateMinutes")) + " 分钟";
                case "EARLY" -> "早退 " + number(row.get("earlyMinutes")) + " 分钟";
                default -> "未签到";
            };
            String name = row.get("userName") == null ? "员工" : String.valueOf(row.get("userName"));
            String shift = row.get("shiftName") == null ? "当日班次" : String.valueOf(row.get("shiftName"));
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_ATTENDANCE_EXCEPTION)
                    .orgId(orgId)
                    .bizType("ATTENDANCE")
                    .bizId(attendanceId)
                    .bizPath("/duty/attendance?date=" + now.toLocalDate())
                    .title("考勤异常：" + name + " " + label)
                    .content(shift + " " + detail + "，请及时核实处理")
                    .dedupKey("ATTENDANCE_EXCEPTION:" + attendanceId)
                    .receiverIds(new ArrayList<>(receivers))
                    .build());
        }
    }

    private String number(Object value) {
        return value == null ? "0" : String.valueOf(value);
    }

    /**
     * 收发文提交审批超过两小时仍未处理，提醒有审批权限的人员。
     *
     * @param now 当前时间
     */
    private void scanDocumentApproval(LocalDateTime now) {
        List<Map<String, Object>> docs = jdbc.queryForList(
                "SELECT document_id documentId,org_id orgId,document_no documentNo,title,create_by createBy,update_time updateTime"
                        + " FROM emg_duty_document WHERE deleted=0 AND status='PENDING_APPROVAL'"
                        + " AND update_time < :deadline ORDER BY update_time LIMIT " + BATCH_LIMIT,
                new MapSqlParameterSource("deadline", now.minusHours(2)));
        for (Map<String, Object> doc : docs) {
            Long orgId = ((Number) doc.get("orgId")).longValue();
            Long docId = ((Number) doc.get("documentId")).longValue();
            Set<Long> receivers = new LinkedHashSet<>(
                    dutyNoticeService.receiversByPermission(orgId, "emg:duty:document:approve"));
            if (doc.get("createBy") != null) {
                receivers.remove(((Number) doc.get("createBy")).longValue());
            }
            receivers.remove(null);
            if (receivers.isEmpty()) {
                continue;
            }
            long hours = Math.max(2, Duration.between(toLocalDateTime(doc.get("updateTime")), now).toHours());
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_DOCUMENT_OVERDUE)
                    .orgId(orgId)
                    .bizType("DOCUMENT")
                    .bizId(docId)
                    .bizPath("/duty/records?documents=1&documentStatus=PENDING_APPROVAL")
                    .title("收发文 " + doc.get("documentNo") + " 待审批已超 " + hours + " 小时")
                    .content(String.valueOf(doc.get("title")) + " 已提交审批，请尽快处理")
                    .dedupKey("DOCUMENT_APPROVAL_OVERDUE:" + docId)
                    .receiverIds(new ArrayList<>(receivers))
                    .build());
        }
    }

    /**
     * 兼容不同 JDBC 驱动对 DATETIME 列的返回类型。
     *
     * @param value 数据库时间字段
     * @return 本地时间
     */
    private LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof LocalDateTime dateTime) {
            return dateTime;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        throw new IllegalArgumentException("无法解析更新时间：" + value);
    }

    /**
     * 交接单超过确认截止时间：先提醒经办人，达到规则升级时限后追加通知升级角色。
     *
     * @param now 当前时间
     */
    private void scanHandovers(LocalDateTime now) {
        List<DutyHandover> handovers = handoverMapper.selectList(new LambdaQueryWrapper<DutyHandover>()
                .in(DutyHandover::getHandoverStatus, List.of(STATUS_REVIEW, STATUS_PENDING))
                .isNotNull(DutyHandover::getDueAt)
                .lt(DutyHandover::getDueAt, now)
                .orderByAsc(DutyHandover::getDueAt)
                .last("LIMIT " + BATCH_LIMIT));
        for (DutyHandover handover : handovers) {
            notifyHandoverOverdue(handover, now);
        }
    }

    private void notifyHandoverOverdue(DutyHandover handover, LocalDateTime now) {
        long overdue = Math.max(1, Duration.between(handover.getDueAt(), now).toMinutes());
        Set<Long> receivers = new LinkedHashSet<>();
        if (STATUS_REVIEW.equals(handover.getHandoverStatus())) {
            receivers.addAll(dutyNoticeService.receiversByPermission(handover.getOrgId(), REVIEW_PERMISSION));
            receivers.remove(handover.getIncomingLeaderId());
        } else if (handover.getIncomingLeaderId() != null) {
            receivers.add(handover.getIncomingLeaderId());
        }
        receivers.remove(handover.getOutgoingLeaderId());
        receivers.remove(null);

        String title = "交接单 " + handover.getHandoverNo() + " 已逾期 " + overdue + " 分钟";
        boolean reviewing = STATUS_REVIEW.equals(handover.getHandoverStatus());
        String incomingName = handover.getIncomingLeaderName() == null
                ? "未指定" : handover.getIncomingLeaderName();
        String content = "交班人 " + safe(handover.getOutgoingLeaderName()) + " → 接班人 " + incomingName
                + "，当前等待" + (reviewing ? "审核" : "接班签字")
                + "，确认截止 " + handover.getDueAt().format(TIME_FORMAT);
        String path = "/duty/handovers?handoverId=" + handover.getHandoverId();
        if (!receivers.isEmpty()) {
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_HANDOVER_OVERDUE)
                    .orgId(handover.getOrgId())
                    .bizType("HANDOVER")
                    .bizId(handover.getHandoverId())
                    .bizPath(path)
                    .title(title)
                    .content(content)
                    .dedupKey("HANDOVER_OVERDUE:" + handover.getHandoverId())
                    .receiverIds(new ArrayList<>(receivers))
                    .build());
        }

        int escalateMinutes = dutyNoticeService.escalateMinutes(handover.getOrgId(), SCENE_HANDOVER_OVERDUE);
        if (escalateMinutes > 0 && overdue >= escalateMinutes) {
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_HANDOVER_OVERDUE)
                    .orgId(handover.getOrgId())
                    .bizType("HANDOVER")
                    .bizId(handover.getHandoverId())
                    .bizPath(path)
                    .title("交接单 " + handover.getHandoverNo() + " 逾期 " + overdue + " 分钟仍未处理")
                    .content((reviewing ? "审核人" : "接班人 " + incomingName)
                            + "仍未" + (reviewing ? "审核" : "签字")
                            + "，请督促处理；确认截止 " + handover.getDueAt().format(TIME_FORMAT))
                    .dedupKey("HANDOVER_OVERDUE_ESC:" + handover.getHandoverId())
                    .escalate(true)
                    .build());
        }
    }

    /**
     * 巡查任务超过计划时间仍未执行。
     *
     * @param now 当前时间
     */
    private void scanPatrolOverdue(LocalDateTime now) {
        List<DutyPatrolTask> tasks = patrolTaskMapper.selectList(new LambdaQueryWrapper<DutyPatrolTask>()
                .eq(DutyPatrolTask::getTaskStatus, "TODO")
                .and(wrapper -> wrapper.isNull(DutyPatrolTask::getPlanReviewStatus)
                        .or().eq(DutyPatrolTask::getPlanReviewStatus, "APPROVED"))
                .isNotNull(DutyPatrolTask::getPlanTime)
                .ge(DutyPatrolTask::getPlanTime, now.minusDays(2))
                .lt(DutyPatrolTask::getPlanTime, now.minusMinutes(PATROL_GRACE_MINUTES))
                .orderByAsc(DutyPatrolTask::getPlanTime)
                .last("LIMIT " + BATCH_LIMIT));
        for (DutyPatrolTask task : tasks) {
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_PATROL_OVERDUE)
                    .orgId(task.getOrgId())
                    .bizType("PATROL_TASK")
                    .bizId(task.getTaskId())
                    .bizPath(patrolPath(task))
                    .title("巡查任务已过计划时间")
                    .content(task.getPointName() + " · 计划 " + task.getPlanTime().format(TIME_FORMAT) + "，请尽快执行")
                    .dedupKey("PATROL_OVERDUE:" + task.getTaskId())
                    .receiverIds(task.getOwnerId() == null ? List.of() : List.of(task.getOwnerId()))
                    .build());
        }
    }

    /**
     * 巡查发现的问题超过整改时限。
     *
     * @param now 当前时间
     */
    private void scanRectifyDue(LocalDateTime now) {
        List<DutyPatrolTask> tasks = patrolTaskMapper.selectList(new LambdaQueryWrapper<DutyPatrolTask>()
                .eq(DutyPatrolTask::getTaskStatus, "RECTIFYING")
                .isNotNull(DutyPatrolTask::getDeadline)
                .lt(DutyPatrolTask::getDeadline, now)
                .ge(DutyPatrolTask::getDeadline, now.minusDays(7))
                .orderByAsc(DutyPatrolTask::getDeadline)
                .last("LIMIT " + BATCH_LIMIT));
        for (DutyPatrolTask task : tasks) {
            dutyNoticeService.push(NoticeMessage.builder()
                    .sceneCode(SCENE_PATROL_RECTIFY)
                    .orgId(task.getOrgId())
                    .bizType("PATROL_TASK")
                    .bizId(task.getTaskId())
                    .bizPath(patrolPath(task))
                    .title("巡查整改已到期")
                    .content(task.getPointName() + " 整改时限 " + task.getDeadline().format(TIME_FORMAT) + "，请尽快闭环")
                    .dedupKey("PATROL_RECTIFY_DUE:" + task.getTaskId())
                    .receiverIds(task.getOwnerId() == null ? List.of() : List.of(task.getOwnerId()))
                    .build());
        }
    }

    /**
     * 巡查通知跳转：带上任务发生日期与任务ID，点开就是那张任务。
     *
     * @param task 巡查任务
     * @return 前端路径
     */
    private String patrolPath(DutyPatrolTask task) {
        String date = task.getOccurrenceDate() != null
                ? task.getOccurrenceDate().toString()
                : task.getPlanTime().toLocalDate().toString();
        return "/duty/patrols?date=" + date + "&taskId=" + task.getTaskId();
    }

    /** 统一走 CsvExportUtils，防公式注入口径全平台一致。 */
    private String safe(String value) {
        return com.jtzn.emergency.common.export.CsvExportUtils.safe(value);
    }
}
