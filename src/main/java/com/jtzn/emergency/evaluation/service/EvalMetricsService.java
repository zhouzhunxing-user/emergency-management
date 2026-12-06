package com.jtzn.emergency.evaluation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.duty.entity.DutyAttendance;
import com.jtzn.emergency.duty.entity.DutyPatrolCamera;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.mapper.DutyAttendanceMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolCameraMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.evaluation.calculator.CalcResult;
import com.jtzn.emergency.evaluation.calculator.EvalCalculatorContext;
import com.jtzn.emergency.evaluation.entity.EvalSetting;
import com.jtzn.emergency.evaluation.mapper.EvalSettingMapper;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.plan.entity.PlanDisposal;
import com.jtzn.emergency.plan.entity.PlanDrill;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.mapper.PlanDisposalMapper;
import com.jtzn.emergency.plan.mapper.PlanDrillMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.resource.entity.RescueStaff;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceTransfer;
import com.jtzn.emergency.resource.entity.StaffCert;
import com.jtzn.emergency.resource.entity.TransportVehicle;
import com.jtzn.emergency.resource.mapper.RescueStaffMapper;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.mapper.ResourceTransferMapper;
import com.jtzn.emergency.resource.mapper.StaffCertMapper;
import com.jtzn.emergency.resource.mapper.TransportVehicleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 自动取数的业务数据查询与计算。
 */
@Service
@RequiredArgsConstructor
public class EvalMetricsService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final Set<String> ATTEND_STATUSES = Set.of("NORMAL", "LATE", "EARLY", "ABSENT");

    private final DutyAttendanceMapper attendanceMapper;
    private final DutyRecordMapper recordMapper;
    private final StaffCertMapper certMapper;
    private final RescueStaffMapper staffMapper;
    private final ResourceMaterialMapper materialMapper;
    private final PlanDrillMapper drillMapper;
    private final DutyPatrolCameraMapper cameraMapper;
    private final TransportVehicleMapper vehicleMapper;
    private final EventOutcomeMapper outcomeMapper;
    private final PlanEventMapper eventMapper;
    private final ResourceTransferMapper transferMapper;
    private final PlanDisposalMapper disposalMapper;
    private final EvalSettingMapper settingMapper;
    private final ObjectMapper objectMapper;

    /**
     * 值守到位率。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult dutyAttendRate(EvalCalculatorContext context) {
        DateRange range = range(context.period());
        List<DutyAttendance> rows = attendanceMapper.selectList(new LambdaQueryWrapper<DutyAttendance>()
                .eq(DutyAttendance::getOrgId, context.orgId())
                .in(DutyAttendance::getAttendanceStatus, ATTEND_STATUSES)
                .between(range != null, DutyAttendance::getAttendanceDate,
                        range == null ? null : range.start(), range == null ? null : range.end()));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无考勤数据");
        }
        long normal = rows.stream().filter(row -> "NORMAL".equals(row.getAttendanceStatus())).count();
        BigDecimal rate = percent(normal, rows.size());
        return new CalcResult("正常出勤 " + normal + "/" + rows.size() + " 人次，到位率 " + text(rate) + "%",
                rate, true);
    }

    /**
     * 值班记录按期办结率。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult recordOnTimeRate(EvalCalculatorContext context) {
        DateRange range = range(context.period());
        List<DutyRecord> rows = recordMapper.selectList(new LambdaQueryWrapper<DutyRecord>()
                .eq(DutyRecord::getOrgId, context.orgId())
                .isNotNull(DutyRecord::getCompletedAt)
                .between(range != null, DutyRecord::getCompletedAt,
                        range == null ? null : range.start().atStartOfDay(),
                        range == null ? null : range.end().atTime(23, 59, 59)));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无已办结值班记录");
        }
        long onTime = rows.stream().filter(row -> row.getCorrectionDeadline() == null
                || !row.getCompletedAt().isAfter(row.getCorrectionDeadline())).count();
        BigDecimal rate = percent(onTime, rows.size());
        return new CalcResult("按期办结 " + onTime + "/" + rows.size() + " 条，按期率 " + text(rate) + "%",
                rate, true);
    }

    /**
     * 人员持证率。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult staffCertRate(EvalCalculatorContext context) {
        List<RescueStaff> staff = staffMapper.selectList(new LambdaQueryWrapper<RescueStaff>()
                .eq(RescueStaff::getOrgId, context.orgId())
                .eq(RescueStaff::getAuditStatus, "APPROVED"));
        if (staff.isEmpty()) {
            return CalcResult.noData("暂无在册救援人员");
        }
        List<StaffCert> certs = certMapper.selectList(new LambdaQueryWrapper<StaffCert>()
                .eq(StaffCert::getOrgId, context.orgId()));
        LocalDate today = LocalDate.now();
        Map<Long, List<StaffCert>> byStaff = certs.stream().collect(Collectors.groupingBy(StaffCert::getStaffId));
        long certified = staff.stream().filter(item -> byStaff.getOrDefault(item.getStaffId(), List.of()).stream()
                .anyMatch(cert -> cert.getExpireDate() == null || !cert.getExpireDate().isBefore(today))).count();
        BigDecimal rate = percent(certified, staff.size());
        return new CalcResult("持有效证书 " + certified + "/" + staff.size() + " 人，持证率 " + text(rate) + "%",
                rate, true);
    }

    /**
     * 人员数量充足率。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult staffSufficiency(EvalCalculatorContext context) {
        EvalSetting setting = settingMapper.selectOne(new LambdaQueryWrapper<EvalSetting>()
                .eq(EvalSetting::getOrgId, context.orgId()).last("LIMIT 1"));
        int standard = setting == null || setting.getStaffStandardCount() == null ? 0 : setting.getStaffStandardCount();
        if (standard <= 0) {
            return CalcResult.noData("未配置人员标准数");
        }
        long staff = staffMapper.selectCount(new LambdaQueryWrapper<RescueStaff>()
                .eq(RescueStaff::getOrgId, context.orgId())
                .eq(RescueStaff::getAuditStatus, "APPROVED"));
        BigDecimal rate = BigDecimal.valueOf(staff * 100.0 / standard).min(HUNDRED).setScale(1, RoundingMode.HALF_UP);
        return new CalcResult("在职 " + staff + " 人，标准 " + standard + " 人，充足率 " + text(rate) + "%",
                rate, true);
    }

    /**
     * 物资储备达标率。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult materialWarnRate(EvalCalculatorContext context) {
        List<ResourceMaterial> rows = materialMapper.selectList(new LambdaQueryWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getOrgId, context.orgId())
                .eq(ResourceMaterial::getStatus, 1));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无启用物资");
        }
        long warn = rows.stream().filter(item -> item.getQuantity() != null && item.getWarnThreshold() != null
                && item.getQuantity().compareTo(item.getWarnThreshold()) <= 0).count();
        BigDecimal rate = BigDecimal.valueOf(100).subtract(percent(warn, rows.size()))
                .setScale(1, RoundingMode.HALF_UP);
        return new CalcResult("预警 " + warn + "/" + rows.size() + " 项，储备达标率 " + text(rate) + "%",
                rate, true);
    }

    /**
     * 演练计划完成率。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult drillCompletionRate(EvalCalculatorContext context) {
        DateRange range = range(context.period());
        List<PlanDrill> rows = drillMapper.selectList(new LambdaQueryWrapper<PlanDrill>()
                .eq(PlanDrill::getOrgId, context.orgId())
                .between(range != null, PlanDrill::getPlannedDate,
                        range == null ? null : range.start(), range == null ? null : range.end()));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无演练计划");
        }
        LocalDate today = LocalDate.now();
        long done = rows.stream().filter(item -> "DONE".equals(item.getStatus())).count();
        long overdue = rows.stream().filter(item -> "PLANNED".equals(item.getStatus())
                && item.getPlannedDate() != null && item.getPlannedDate().isBefore(today)).count();
        long base = done + overdue;
        if (base == 0) {
            return CalcResult.noData("暂无已完成或逾期演练");
        }
        BigDecimal rate = percent(done, base);
        return new CalcResult("已完成 " + done + " 项，逾期 " + overdue + " 项，完成率 " + text(rate) + "%",
                rate, true);
    }

    /**
     * 摄像机在线率。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult cameraOnlineRate(EvalCalculatorContext context) {
        List<DutyPatrolCamera> rows = cameraMapper.selectList(new LambdaQueryWrapper<DutyPatrolCamera>()
                .eq(DutyPatrolCamera::getOrgId, context.orgId()));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无摄像机台账");
        }
        long online = rows.stream().filter(item -> "ONLINE".equals(item.getConnectionStatus())).count();
        BigDecimal rate = percent(online, rows.size());
        return new CalcResult("在线 " + online + "/" + rows.size() + " 台，在线率 " + text(rate) + "%",
                rate, true);
    }

    /**
     * 装备完好率。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult equipmentIntactRate(EvalCalculatorContext context) {
        List<TransportVehicle> rows = vehicleMapper.selectList(new LambdaQueryWrapper<TransportVehicle>()
                .eq(TransportVehicle::getOrgId, context.orgId()));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无车辆台账");
        }
        long available = rows.stream().filter(item -> "AVAILABLE".equals(item.getVehicleStatus())).count();
        BigDecimal rate = percent(available, rows.size());
        return new CalcResult("可用 " + available + "/" + rows.size() + " 台，完好率 " + text(rate) + "%",
                rate, true);
    }

    /**
     * 队伍到场速度。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult teamArriveSpeed(EvalCalculatorContext context) {
        DateRange range = range(context.period());
        List<EventOutcome> rows = outcomeMapper.selectList(new LambdaQueryWrapper<EventOutcome>()
                .eq(EventOutcome::getOrgId, context.orgId())
                .isNotNull(EventOutcome::getArrivedAt)
                .isNotNull(EventOutcome::getReportedAt)
                .between(range != null, EventOutcome::getReportedAt,
                        range == null ? null : range.start().atStartOfDay(),
                        range == null ? null : range.end().atTime(23, 59, 59)));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无到场时间记录");
        }
        double avg = rows.stream().mapToLong(item -> minutes(item.getReportedAt(), item.getArrivedAt()))
                .average().orElse(0);
        int target = (int) Math.round(rows.stream()
                .filter(item -> item.getTargetArriveMinutes() != null)
                .mapToInt(EventOutcome::getTargetArriveMinutes).average().orElse(30));
        BigDecimal score = penalty(avg, target, 1, 4);
        return new CalcResult("平均到场 " + text(avg) + " 分钟，目标 " + target + " 分钟", score, true);
    }

    /**
     * 指令到完成时间。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult teamCommandTime(EvalCalculatorContext context) {
        List<PlanEvent> events = periodEvents(context);
        List<PlanEvent> rows = events.stream()
                .filter(item -> item.getPushedAt() != null && item.getClosedAt() != null).toList();
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无推送至闭环的完整记录");
        }
        double avg = rows.stream().mapToLong(item -> minutes(item.getPushedAt(), item.getClosedAt()))
                .average().orElse(0);
        BigDecimal score = penalty(avg, 120, 10, 5);
        return new CalcResult("平均 " + text(avg) + " 分钟，目标 120 分钟", score, true);
    }

    /**
     * 调拨响应时间。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult dispatchResponseTime(EvalCalculatorContext context) {
        DateRange range = range(context.period());
        List<ResourceTransfer> rows = transferMapper.selectList(new LambdaQueryWrapper<ResourceTransfer>()
                .eq(ResourceTransfer::getOrgId, context.orgId())
                .in(ResourceTransfer::getStatus, List.of("OUTBOUND", "SIGNED", "RETURNED"))
                .isNotNull(ResourceTransfer::getOutTime)
                .between(range != null, ResourceTransfer::getCreateTime,
                        range == null ? null : range.start().atStartOfDay(),
                        range == null ? null : range.end().atTime(23, 59, 59)));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无调拨记录");
        }
        double avg = rows.stream().filter(item -> item.getCreateTime() != null)
                .mapToLong(item -> minutes(item.getCreateTime(), item.getOutTime()))
                .average().orElse(0);
        BigDecimal score = penalty(avg, 20, 5, 10);
        return new CalcResult("平均 " + text(avg) + " 分钟，目标 20 分钟", score, true);
    }

    /**
     * 方案生成时效。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult schemeGenerateTime(EvalCalculatorContext context) {
        List<PlanEvent> rows = periodEvents(context).stream()
                .filter(item -> item.getGeneratedAt() != null && item.getReportedAt() != null).toList();
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无方案生成记录");
        }
        double avg = rows.stream().mapToLong(item -> minutes(item.getReportedAt(), item.getGeneratedAt()))
                .average().orElse(0);
        BigDecimal score = penalty(avg, 10, 2, 10);
        return new CalcResult("平均 " + text(avg) + " 分钟，目标 10 分钟", score, true);
    }

    /**
     * 预案资源匹配度。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult planResGapRate(EvalCalculatorContext context) {
        if (context.planId() == null) {
            return CalcResult.noData("未关联预案");
        }
        List<PlanDisposal> disposals = disposalMapper.selectList(new LambdaQueryWrapper<PlanDisposal>()
                .eq(PlanDisposal::getOrgId, context.orgId())
                .eq(PlanDisposal::getPlanId, context.planId()));
        if (disposals.isEmpty()) {
            return CalcResult.noData("该预案暂无处置方案快照");
        }
        BigDecimal need = BigDecimal.ZERO;
        BigDecimal gap = BigDecimal.ZERO;
        for (PlanDisposal disposal : disposals) {
            for (Map<String, Object> row : resources(disposal.getResourcesJson())) {
                need = need.add(decimal(row.get("qty")));
                gap = gap.add(decimal(row.get("gap")));
            }
        }
        if (need.compareTo(BigDecimal.ZERO) <= 0) {
            return CalcResult.noData("方案未配置资源需求");
        }
        BigDecimal rate = BigDecimal.valueOf(100)
                .subtract(gap.multiply(HUNDRED).divide(need, 1, RoundingMode.HALF_UP))
                .max(BigDecimal.ZERO).setScale(1, RoundingMode.HALF_UP);
        return new CalcResult("需求 " + text(need) + "，缺口 " + text(gap) + "，匹配度 " + text(rate) + "%",
                rate, true);
    }

    /**
     * 预案处置效率。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult planDisposeEfficiency(EvalCalculatorContext context) {
        if (context.planId() == null) {
            return CalcResult.noData("未关联预案");
        }
        List<PlanEvent> rows = periodEvents(context).stream()
                .filter(item -> context.planId().equals(item.getLinkedPlanId())
                        && item.getPushedAt() != null && item.getClosedAt() != null).toList();
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无使用该预案的处置记录");
        }
        double avg = rows.stream().mapToLong(item -> minutes(item.getPushedAt(), item.getClosedAt()))
                .average().orElse(0);
        BigDecimal score = penalty(avg, 120, 10, 5);
        return new CalcResult("平均处置 " + text(avg) + " 分钟，目标 120 分钟", score, true);
    }

    /**
     * 公众满意度：当前工单表未保存回访评分。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult complaintSatisfaction(EvalCalculatorContext context) {
        return CalcResult.noData("投诉回访满意度尚未采集，请人工评分");
    }

    /**
     * 救援及时性。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult arrivePunctuality(EvalCalculatorContext context) {
        if (context.eventId() == null) {
            return CalcResult.noData("未关联事件");
        }
        EventOutcome outcome = outcomeMapper.selectOne(new LambdaQueryWrapper<EventOutcome>()
                .eq(EventOutcome::getEventId, context.eventId()).last("LIMIT 1"));
        if (outcome == null || outcome.getArrivedAt() == null || outcome.getReportedAt() == null) {
            return CalcResult.noData("处置结果未登记到场时间");
        }
        long minutes = minutes(outcome.getReportedAt(), outcome.getArrivedAt());
        int target = outcome.getTargetArriveMinutes() == null ? 30 : outcome.getTargetArriveMinutes();
        BigDecimal score = penalty(minutes, target, 5, 10);
        return new CalcResult("到场 " + minutes + " 分钟，目标 " + target + " 分钟", score, true);
    }

    private List<PlanEvent> periodEvents(EvalCalculatorContext context) {
        DateRange range = range(context.period());
        return eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                .eq(PlanEvent::getOrgId, context.orgId())
                .between(range != null, PlanEvent::getOccurredAt,
                        range == null ? null : range.start().atStartOfDay(),
                        range == null ? null : range.end().atTime(23, 59, 59)));
    }

    private List<Map<String, Object>> resources(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (Exception ex) {
            return List.of();
        }
    }

    private BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private long minutes(LocalDateTime from, LocalDateTime to) {
        return Math.max(0, Duration.between(from, to).toMinutes());
    }

    private BigDecimal percent(long part, long total) {
        if (total <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(part * 100.0 / total).setScale(1, RoundingMode.HALF_UP);
    }

    /**
     * 时效类指标：目标值内满分，超出后按步长扣分，最低 0。
     */
    private BigDecimal penalty(double actual, double target, int stepMinutes, int stepScore) {
        if (actual <= target) {
            return BigDecimal.valueOf(100).setScale(1, RoundingMode.HALF_UP);
        }
        double steps = Math.ceil((actual - target) / stepMinutes);
        BigDecimal score = BigDecimal.valueOf(100 - steps * stepScore).max(BigDecimal.ZERO);
        return score.setScale(1, RoundingMode.HALF_UP);
    }

    private String text(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private String text(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private record DateRange(LocalDate start, LocalDate end) {
    }

    private DateRange range(String period) {
        if (!StringUtils.hasText(period)) {
            return null;
        }
        String text = period.strip();
        // 纯年份与年度写法都按整年区间处理，避免前端传 "2026" 时取数落空
        java.util.regex.Matcher whole = java.util.regex.Pattern.compile("^(\\d{4})(?:年度)?$").matcher(text);
        if (whole.matches()) {
            int onlyYear = Integer.parseInt(whole.group(1));
            return new DateRange(LocalDate.of(onlyYear, 1, 1), LocalDate.of(onlyYear, 12, 31));
        }
        java.util.regex.Matcher year = java.util.regex.Pattern.compile("(\\d{4})年").matcher(text);
        if (!year.find()) {
            return null;
        }
        int y = Integer.parseInt(year.group(1));
        if (text.contains("上半年")) {
            return new DateRange(LocalDate.of(y, 1, 1), LocalDate.of(y, 6, 30));
        }
        if (text.contains("下半年")) {
            return new DateRange(LocalDate.of(y, 7, 1), LocalDate.of(y, 12, 31));
        }
        String[] quarters = {"一季度", "二季度", "三季度", "四季度"};
        for (int i = 0; i < quarters.length; i++) {
            if (text.contains(quarters[i])) {
                int startMonth = i * 3 + 1;
                LocalDate start = LocalDate.of(y, startMonth, 1);
                return new DateRange(start, start.plusMonths(3).minusDays(1));
            }
        }
        return new DateRange(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31));
    }
}
