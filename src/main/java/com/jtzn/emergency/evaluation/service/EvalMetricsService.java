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
import com.jtzn.emergency.resource.entity.RescueTeam;
import com.jtzn.emergency.resource.entity.ResourceCategory;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceTransfer;
import com.jtzn.emergency.resource.entity.StaffCert;
import com.jtzn.emergency.resource.entity.TransportVehicle;
import com.jtzn.emergency.resource.mapper.RescueStaffMapper;
import com.jtzn.emergency.resource.mapper.RescueTeamMapper;
import com.jtzn.emergency.resource.mapper.ResourceCategoryMapper;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.mapper.ResourceTransferMapper;
import com.jtzn.emergency.resource.mapper.StaffCertMapper;
import com.jtzn.emergency.resource.mapper.TransportVehicleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.ZoneId;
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

    /** 业务时区：统一按北京时间判定期间与当日 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    /** 未配置或级别缺失时使用的默认事件级别 */
    private static final String DEFAULT_ARRIVE_LEVEL = "Ⅱ级";
    /** 目标到场分钟最终兜底值 */
    private static final int DEFAULT_ARRIVE_MINUTES = 30;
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

    @Autowired(required = false)
    private RescueTeamMapper teamMapper;
    @Autowired(required = false)
    private ResourceCategoryMapper categoryMapper;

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
        // 同一 (日期, 班次, 人员) 存在真实记录时剔除 DEMO 演示数据
        Map<String, Boolean> hasReal = new java.util.HashMap<>();
        for (DutyAttendance row : rows) {
            if (!"DEMO".equals(row.getDataSource())) {
                hasReal.merge(attendKey(row), Boolean.TRUE, Boolean::logicalOr);
            }
        }
        List<DutyAttendance> effective = rows.stream()
                .filter(row -> !"DEMO".equals(row.getDataSource()) || !hasReal.getOrDefault(attendKey(row), false))
                .toList();
        if (effective.isEmpty()) {
            return CalcResult.noData("暂无考勤数据");
        }
        // 分子与考勤管理、排班月汇总同口径：正常出勤或已补签/申诉通过
        long onDuty = effective.stream().filter(row -> "NORMAL".equals(row.getAttendanceStatus())
                || Integer.valueOf(1).equals(row.getMakeupFlag())
                || Integer.valueOf(1).equals(row.getAppealPassed())).count();
        BigDecimal rate = percent(onDuty, effective.size());
        return new CalcResult("到位 " + onDuty + "/" + effective.size() + " 人次，到位率 " + text(rate) + "%",
                rate, true);
    }

    private String attendKey(DutyAttendance row) {
        return row.getAttendanceDate() + "|" + row.getShiftName() + "|" + row.getUserId();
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
                // 半开区间 [start, end+1)，避免次日 00:00:00 被误计入本期
                .ge(range != null, DutyRecord::getHappenTime,
                        range == null ? null : range.start().atStartOfDay())
                .lt(range != null, DutyRecord::getHappenTime,
                        range == null ? null : range.end().plusDays(1).atStartOfDay()));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无值班记录");
        }
        // 分母 = 已办结 + 未办结但已逾期；分子 = 按期办结
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        List<DutyRecord> denominator = rows.stream()
                .filter(row -> row.getCompletedAt() != null
                        || (row.getCorrectionDeadline() != null && row.getCorrectionDeadline().isBefore(now)))
                .toList();
        if (denominator.isEmpty()) {
            return CalcResult.noData("暂无已办结或已逾期的值班记录");
        }
        long onTime = denominator.stream()
                .filter(row -> row.getCompletedAt() != null
                        && (row.getCorrectionDeadline() == null
                        || !row.getCompletedAt().isAfter(row.getCorrectionDeadline())))
                .count();
        BigDecimal rate = percent(onTime, denominator.size());
        return new CalcResult("按期办结 " + onTime + "/" + denominator.size() + " 条，按期率 " + text(rate) + "%",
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
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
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
        long teams = teamMapper == null ? 0 : teamMapper.selectCount(new LambdaQueryWrapper<RescueTeam>()
                .eq(RescueTeam::getOrgId, context.orgId())
                .eq(RescueTeam::getAuditStatus, "APPROVED"));
        BigDecimal rate = BigDecimal.valueOf(staff).multiply(HUNDRED)
                .divide(BigDecimal.valueOf(standard), 1, RoundingMode.HALF_UP).min(HUNDRED);
        String teamText = teamMapper == null ? "" : "已审队伍 " + teams + " 支，";
        return new CalcResult(teamText + "在职 " + staff + " 人，标准 " + standard + " 人，充足率 " + text(rate) + "%",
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
        BigDecimal rate = percent(rows.size() - warn, rows.size());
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
        // 只统计演练，不混入培训记录
        List<PlanDrill> rows = drillMapper.selectList(new LambdaQueryWrapper<PlanDrill>()
                .eq(PlanDrill::getOrgId, context.orgId())
                .eq(PlanDrill::getDrillType, "DRILL")
                .between(range != null, PlanDrill::getPlannedDate,
                        range == null ? null : range.start(), range == null ? null : range.end()));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无演练计划");
        }
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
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
        List<DutyPatrolCamera> detected = rows.stream()
                .filter(item -> "ONLINE".equals(item.getConnectionStatus())
                        || "OFFLINE".equals(item.getConnectionStatus()))
                .toList();
        if (detected.isEmpty()) {
            return CalcResult.noData("摄像机尚未接入在线状态监测，请人工评分");
        }
        long online = detected.stream().filter(item -> "ONLINE".equals(item.getConnectionStatus())).count();
        BigDecimal rate = percent(online, detected.size());
        return new CalcResult("在线 " + online + "/" + detected.size() + " 台，在线率 " + text(rate) + "%",
                rate, true);
    }

    /**
     * 装备完好率。
     *
     * @param context 上下文
     * @return 取数结果
     */
    public CalcResult equipmentIntactRate(EvalCalculatorContext context) {
        List<ResourceMaterial> materials = materialMapper.selectList(new LambdaQueryWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getOrgId, context.orgId())
                .eq(ResourceMaterial::getStatus, 1));
        if (materials != null && !materials.isEmpty()) {
            Set<Long> equipmentCategoryIds = Set.of();
            if (categoryMapper != null) {
                List<ResourceCategory> categories = categoryMapper.selectList(new LambdaQueryWrapper<ResourceCategory>()
                        .in(ResourceCategory::getOrgId, List.of(0L, context.orgId())));
                if (categories != null) {
                    equipmentCategoryIds = categories.stream()
                            .filter(cat -> isEquipmentKeyword(cat.getCategoryName()))
                            .map(ResourceCategory::getCategoryId)
                            .collect(Collectors.toSet());
                }
            }
            Set<Long> catIds = equipmentCategoryIds;
            List<ResourceMaterial> equipments = materials.stream()
                    .filter(item -> (item.getCategoryId() != null && catIds.contains(item.getCategoryId()))
                            || isEquipmentKeyword(item.getMaterialName()))
                    .toList();
            if (!equipments.isEmpty()) {
                long available = equipments.stream()
                        .filter(item -> item.getQuantity() != null
                                && (item.getWarnThreshold() == null
                                || item.getQuantity().compareTo(item.getWarnThreshold()) > 0))
                        .count();
                BigDecimal rate = percent(available, equipments.size());
                return new CalcResult("装备物资可用 " + available + "/" + equipments.size()
                        + " 项，完好率 " + text(rate) + "%", rate, true);
            }
        }
        List<TransportVehicle> rows = vehicleMapper.selectList(new LambdaQueryWrapper<TransportVehicle>()
                .eq(TransportVehicle::getOrgId, context.orgId())
                .eq(TransportVehicle::getAuditStatus, "APPROVED"));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无应急装备物资或已审核车辆台账");
        }
        // 回退口径：无独立装备物资时按已审核应急车辆在用/待命完好占比计算
        long intact = rows.stream()
                .filter(item -> Set.of("AVAILABLE", "IN_USE").contains(item.getVehicleStatus())).count();
        BigDecimal rate = percent(intact, rows.size());
        return new CalcResult("应急车辆完好 " + intact + "/" + rows.size() + " 台，完好率 " + text(rate) + "%",
                rate, true);
    }

    private boolean isEquipmentKeyword(String text) {
        if (!StringUtils.hasText(text)) {
            return false;
        }
        return text.contains("装备") || text.contains("设备") || text.contains("照明")
                || text.contains("破拆") || text.contains("抽水") || text.contains("发电")
                || text.contains("通信");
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
                .eq(EventOutcome::getConfirmed, 1)
                .isNotNull(EventOutcome::getArrivedAt)
                .isNotNull(EventOutcome::getReportedAt)
                .ge(range != null, EventOutcome::getReportedAt,
                        range == null ? null : range.start().atStartOfDay())
                .lt(range != null, EventOutcome::getReportedAt,
                        range == null ? null : range.end().plusDays(1).atStartOfDay()));
        // 只统计真实已闭环事件的到场记录
        Map<Long, String> levelByEvent = new java.util.HashMap<>();
        rows = rows.stream().filter(item -> Integer.valueOf(1).equals(item.getConfirmed()))
                .filter(item -> {
            PlanEvent event = eventMapper.selectById(item.getEventId());
            if (event == null || Integer.valueOf(1).equals(event.getIsHistory())
                    || "CANCELED".equals(event.getStatus())) {
                return false;
            }
            levelByEvent.put(item.getEventId(), event.getLevel());
            return true;
        }).toList();
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无已确认事件的到场时间记录");
        }
        double avg = rows.stream().mapToLong(item -> minutes(item.getReportedAt(), item.getArrivedAt()))
                .average().orElse(0);
        Map<String, Integer> targetMap = arriveTargetMap(context.orgId());
        double avgTarget = rows.stream()
                .mapToInt(item -> item.getTargetArriveMinutes() == null
                        ? resolveArriveTarget(targetMap, levelByEvent.get(item.getEventId()))
                        : item.getTargetArriveMinutes())
                .average().orElse(DEFAULT_ARRIVE_MINUTES);
        int target = (int) Math.round(avgTarget);
        BigDecimal score = penalty(avg, target, 5, 10);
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
                .filter(item -> "CLOSED".equals(item.getStatus())
                        && item.getPushedAt() != null && item.getClosedAt() != null).toList();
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
                .isNotNull(ResourceTransfer::getCreateTime)
                .ge(range != null, ResourceTransfer::getCreateTime,
                        range == null ? null : range.start().atStartOfDay())
                .lt(range != null, ResourceTransfer::getCreateTime,
                        range == null ? null : range.end().plusDays(1).atStartOfDay()));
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
        DateRange range = range(context.period());
        List<PlanDisposal> disposals = disposalMapper.selectList(new LambdaQueryWrapper<PlanDisposal>()
                .eq(PlanDisposal::getOrgId, context.orgId())
                .eq(PlanDisposal::getPlanId, context.planId())
                .in(PlanDisposal::getStatus, List.of("PUSHED", "CLOSED"))
                .ge(range != null, PlanDisposal::getCreateTime,
                        range == null ? null : range.start().atStartOfDay())
                .lt(range != null, PlanDisposal::getCreateTime,
                        range == null ? null : range.end().plusDays(1).atStartOfDay()));
        // 关联事件必须为真实闭环事件
        disposals = disposals.stream().filter(item -> {
            PlanEvent event = item.getEventId() == null ? null : eventMapper.selectById(item.getEventId());
            return event != null && !Integer.valueOf(1).equals(event.getIsHistory())
                    && !"CANCELED".equals(event.getStatus());
        }).toList();
        if (disposals.isEmpty()) {
            return CalcResult.noData("该预案暂无有效处置方案快照");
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
                .filter(item -> "CLOSED".equals(item.getStatus())
                        && context.planId().equals(item.getLinkedPlanId())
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
        // 期间内本机构已闭环真实事件的处置满意度均值（0-100）
        List<Long> eventIds = periodEvents(context).stream()
                .filter(item -> "CLOSED".equals(item.getStatus()))
                .filter(item -> context.planId() == null || context.planId().equals(item.getLinkedPlanId()))
                .map(PlanEvent::getEventId)
                .toList();
        if (eventIds.isEmpty()) {
            return CalcResult.noData("暂无事件处置满意度记录，请人工评分");
        }
        List<EventOutcome> rows = outcomeMapper.selectList(new LambdaQueryWrapper<EventOutcome>()
                .eq(EventOutcome::getOrgId, context.orgId())
                .eq(EventOutcome::getConfirmed, 1)
                .isNotNull(EventOutcome::getSatisfaction)
                .in(EventOutcome::getEventId, eventIds));
        if (rows.isEmpty()) {
            return CalcResult.noData("暂无事件处置满意度记录，请人工评分");
        }
        BigDecimal avg = BigDecimal.valueOf(rows.stream()
                .mapToDouble(item -> item.getSatisfaction() == null ? 0
                        : item.getSatisfaction().doubleValue())
                .average().orElse(0)).setScale(1, RoundingMode.HALF_UP);
        return new CalcResult("已回访 " + rows.size() + " 次事件，平均满意度 " + text(avg) + " 分", avg, true);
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
        if (outcome == null || !Integer.valueOf(1).equals(outcome.getConfirmed())) {
            return CalcResult.noData("处置结果尚未确认");
        }
        if (outcome.getArrivedAt() == null || outcome.getReportedAt() == null) {
            return CalcResult.noData("处置结果未登记到场时间");
        }
        long minutes = minutes(outcome.getReportedAt(), outcome.getArrivedAt());
        int target = outcome.getTargetArriveMinutes() == null
                ? arriveTargetMinutes(context.orgId(), eventLevel(context.eventId()))
                : outcome.getTargetArriveMinutes();
        BigDecimal score = penalty(minutes, target, 5, 10);
        return new CalcResult("到场 " + minutes + " 分钟，目标 " + target + " 分钟", score, true);
    }

    /**
     * 事件级别，用于按级别取到场时限目标。
     */
    private String eventLevel(Long eventId) {
        PlanEvent event = eventId == null ? null : eventMapper.selectById(eventId);
        return event == null ? null : event.getLevel();
    }

    private List<PlanEvent> periodEvents(EvalCalculatorContext context) {
        DateRange range = range(context.period());
        // 历史导入与作废事件永不污染指标
        return eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                .eq(PlanEvent::getOrgId, context.orgId())
                .eq(PlanEvent::getIsHistory, 0)
                .ne(PlanEvent::getStatus, "CANCELED")
                .ge(range != null, PlanEvent::getOccurredAt,
                        range == null ? null : range.start().atStartOfDay())
                .lt(range != null, PlanEvent::getOccurredAt,
                        range == null ? null : range.end().plusDays(1).atStartOfDay()));
    }

    /**
     * 解析本机构目标到场分钟：EvalSetting.arriveTargetMinutes 按事件级别配置
     * （形如 {"Ⅰ级":20,"Ⅱ级":30,"Ⅲ级":45,"Ⅳ级":60}），按级别取值。
     *
     * @param orgId      机构ID
     * @param eventLevel 事件级别
     * @return 目标分钟
     */
    private int arriveTargetMinutes(Long orgId, String eventLevel) {
        return resolveArriveTarget(arriveTargetMap(orgId), eventLevel);
    }

    /**
     * 读取本机构按级别配置的目标到场分钟；兼容历史纯数字配置。
     */
    private Map<String, Integer> arriveTargetMap(Long orgId) {
        EvalSetting setting = settingMapper.selectOne(new LambdaQueryWrapper<EvalSetting>()
                .eq(EvalSetting::getOrgId, orgId).last("LIMIT 1"));
        if (setting == null || !StringUtils.hasText(setting.getArriveTargetMinutes())) {
            return Map.of();
        }
        String raw = setting.getArriveTargetMinutes().strip();
        try {
            // 兼容历史单值配置：直接当作默认级别目标
            return Map.of(DEFAULT_ARRIVE_LEVEL, Integer.parseInt(raw));
        } catch (NumberFormatException ignored) {
            // 继续按 JSON 解析
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(raw, new TypeReference<Map<String, Object>>() {
            });
            Map<String, Integer> targets = new java.util.HashMap<>();
            parsed.forEach((level, value) -> {
                Integer minutes = intValue(value);
                if (StringUtils.hasText(level) && minutes != null) {
                    targets.put(level.strip(), minutes);
                }
            });
            return targets;
        } catch (Exception ex) {
            return Map.of();
        }
    }

    /**
     * 按事件级别取目标分钟：级别缺失或未配置时取「Ⅱ级」，再取各档均值，最终兜底 30。
     */
    private int resolveArriveTarget(Map<String, Integer> targets, String eventLevel) {
        if (targets.isEmpty()) {
            return DEFAULT_ARRIVE_MINUTES;
        }
        if (StringUtils.hasText(eventLevel)) {
            Integer hit = targets.get(eventLevel.strip());
            if (hit != null) {
                return hit;
            }
        }
        Integer fallback = targets.get(DEFAULT_ARRIVE_LEVEL);
        if (fallback != null) {
            return fallback;
        }
        return (int) Math.round(targets.values().stream()
                .mapToInt(Integer::intValue).average().orElse(DEFAULT_ARRIVE_MINUTES));
    }

    private Integer intValue(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(String.valueOf(value).strip());
        } catch (NumberFormatException ex) {
            return null;
        }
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
        // 前端文案为“第一季度”，与后端“一季度”按同一季度下标并存匹配
        String[] quarters = {"一季度", "二季度", "三季度", "四季度"};
        String[] quarterAliases = {"第一季度", "第二季度", "第三季度", "第四季度"};
        for (int i = 0; i < quarters.length; i++) {
            if (text.contains(quarters[i]) || text.contains(quarterAliases[i])) {
                int startMonth = i * 3 + 1;
                LocalDate start = LocalDate.of(y, startMonth, 1);
                return new DateRange(start, start.plusMonths(3).minusDays(1));
            }
        }
        return new DateRange(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31));
    }
}
