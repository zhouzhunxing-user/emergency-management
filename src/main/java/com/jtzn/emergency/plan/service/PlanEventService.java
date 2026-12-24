package com.jtzn.emergency.plan.service;

import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.event.EventClosedEvent;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.DispatchPushPort;
import com.jtzn.emergency.integration.service.IntegrationStatusService;
import com.jtzn.emergency.integration.service.IntegrationSyncLogService;
import com.jtzn.emergency.plan.entity.PlanCase;
import com.jtzn.emergency.plan.entity.PlanDisposal;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.entity.PlanEventLog;
import com.jtzn.emergency.plan.entity.PlanPush;
import com.jtzn.emergency.plan.entity.PlanReview;
import com.jtzn.emergency.plan.entity.PlanTemplate;
import com.jtzn.emergency.plan.mapper.PlanCaseMapper;
import com.jtzn.emergency.plan.mapper.PlanDisposalMapper;
import com.jtzn.emergency.plan.mapper.PlanEventLogMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.plan.mapper.PlanPushMapper;
import com.jtzn.emergency.plan.mapper.PlanReviewMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateMapper;
import com.jtzn.emergency.plan.pojo.PlanCaseStep;
import com.jtzn.emergency.plan.pojo.PlanNode;
import com.jtzn.emergency.plan.pojo.PlanResourceRef;
import com.jtzn.emergency.plan.pojo.PlanReviewRequest;
import com.jtzn.emergency.plan.pojo.PlanStaffRule;
import com.jtzn.emergency.plan.pojo.PlanTask;
import com.jtzn.emergency.resource.entity.RescueStaff;
import com.jtzn.emergency.resource.entity.RescueTeam;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceStockMove;
import com.jtzn.emergency.resource.entity.ResourceWarehouse;
import com.jtzn.emergency.resource.mapper.RescueStaffMapper;
import com.jtzn.emergency.resource.mapper.RescueTeamMapper;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.entity.EmergencyOrgLink;
import com.jtzn.emergency.resource.mapper.EmergencyOrgLinkMapper;
import com.jtzn.emergency.resource.mapper.ResourceStockMoveMapper;
import com.jtzn.emergency.resource.mapper.ResourceWarehouseMapper;
import com.jtzn.emergency.resource.service.ResourceLedgerService;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 突发事件匹配预案、生成处置方案、推送协同调度与过程回溯。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlanEventService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String PUSH_TARGET = "协同指挥调度";
    /** 业务时区：全平台统一按东八区记录业务时间 */
    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Shanghai");
    private static final Set<String> VALID_EXEC_STATUS = Set.of("PENDING", "IN_PROGRESS", "DONE", "ABNORMAL");

    private final PlanEventMapper eventMapper;
    private final PlanEventLogMapper logMapper;
    private final PlanDisposalMapper disposalMapper;
    private final PlanPushMapper pushMapper;
    private final PlanReviewMapper reviewMapper;
    private final PlanCaseMapper caseMapper;
    private final PlanTemplateMapper templateMapper;
    private final PlanDocService planDocService;
    private final PlanTemplateService templateService;
    private final RescueStaffMapper staffMapper;
    private final RescueTeamMapper teamMapper;
    private final ResourceMaterialMapper materialMapper;
    private final ResourceStockMoveMapper moveMapper;
    private final ResourceWarehouseMapper warehouseMapper;
    private final com.jtzn.emergency.resource.mapper.ResourceTransferMapper resourceTransferMapper;
    private final com.jtzn.emergency.resource.mapper.ResourceTransferLogMapper resourceTransferLogMapper;
    private final ResourceLedgerService resourceLedgerService;
    private final PlanSupport support;
    private final EventOutcomeMapper outcomeMapper;
    private final com.jtzn.emergency.resource.mapper.EmergencyExpertMapper expertMapper;
    private final com.jtzn.emergency.system.mapper.SysOrgMapper orgMapper;
    private final EmergencyOrgLinkMapper orgLinkMapper;
    private final DutyRecordMapper dutyRecordMapper;
    private final com.jtzn.emergency.duty.mapper.DutyRecordLogMapper dutyRecordLogMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final DispatchPushPort dispatchPushPort;
    private final IntegrationStatusService integrationStatusService;
    private final OrgScopeService orgScopeService;
    private final PlanAttachmentService attachmentService;
    private final com.jtzn.emergency.visualization.mapper.VisualRegionMapper visualRegionMapper;
    private final NamedParameterJdbcTemplate jdbc;
    private final IntegrationSyncLogService integrationSyncLogService;

    /** 是否开启开发/演示环境模拟外部推送（默认关闭，不改变生产行为） */
    @Value("${emergency.duty.demo-enabled:false}")
    private boolean demoEnabled;

    public List<PlanEvent> list(String status, String category, String keyword) {
        String key = keyword == null ? "" : keyword.strip();
        List<PlanEvent> list = eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                .in(PlanEvent::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(status), PlanEvent::getStatus, status)
                .eq(StringUtils.hasText(category), PlanEvent::getCategory, category)
                .orderByDesc(PlanEvent::getOccurredAt)
                .orderByDesc(PlanEvent::getEventId));
        List<PlanEvent> rows = list.stream().filter(item -> key.isEmpty() || contains(item.getTitle(), key)
                        || contains(item.getEventNo(), key)
                        || contains(item.getLocation(), key) || contains(item.getKeywords(), key))
                .toList();
        // 多机构视图下一次性批量查询机构名称，避免逐条查询造成 N+1
        Map<Long, String> orgNames = support.orgNames(rows.stream()
                .map(PlanEvent::getOrgId)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new)));
        rows.forEach(item -> item.setOrgName(orgNames.get(item.getOrgId())));
        fillRecordNo(rows);
        return rows;
    }

    /**
     * 事件数量范围摘要：本级数量与下级数量，用于空状态引导。
     *
     * @return 本级与下级事件数量
     */
    public Map<String, Object> scopeSummary() {
        Long orgId = support.currentOrgId();
        Set<Long> orgIds = orgScopeService.getOrgAndDescendantIds(orgId);
        long localCount = eventMapper.selectCount(new LambdaQueryWrapper<PlanEvent>()
                .eq(PlanEvent::getOrgId, orgId)
                .ne(PlanEvent::getStatus, "CANCELED"));
        long childCount = orgIds.size() <= 1 ? 0 : eventMapper.selectCount(new LambdaQueryWrapper<PlanEvent>()
                .in(PlanEvent::getOrgId, orgIds)
                .ne(PlanEvent::getOrgId, orgId)
                .ne(PlanEvent::getStatus, "CANCELED"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("localCount", localCount);
        result.put("childCount", childCount);
        result.put("includeChildren", support.includeChildren());
        result.put("demoEnabled", demoEnabled);
        return result;
    }

    public Map<String, Object> detail(Long id) {
        PlanEvent event = require(id);
        if (!support.readableOrgIds().contains(event.getOrgId())) {
            throw new ServiceException("事件不存在或无权查看");
        }
        event.setOrgName(support.orgName(event.getOrgId()));
        fillRecordNo(List.of(event));
        PlanDisposal disposal = disposalByEvent(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("event", event);
        result.put("disposal", disposal == null ? null : fill(disposal));
        result.put("timeline", timeline(id));
        result.put("reviews", reviews(id));
        result.put("pushes", pushMapper.selectList(new LambdaQueryWrapper<PlanPush>()
                .eq(PlanPush::getEventId, id)
                .orderByDesc(PlanPush::getPushId)));
        result.put("pushChannel", integrationStatusService.status().stream()
                .filter(item -> "DISPATCH_PUSH".equals(item.getCapability()))
                .findFirst().orElse(null));
        result.put("stockMoves", stockMovesForEvent(event));
        // 已沉淀的案例/模板ID，供前端置灰按钮而不是重复点击报错
        PlanCase depositedCase = caseMapper.selectOne(new LambdaQueryWrapper<PlanCase>()
                .eq(PlanCase::getSourceEventId, id).last("LIMIT 1"));
        PlanTemplate depositedTemplate = templateMapper.selectOne(new LambdaQueryWrapper<PlanTemplate>()
                .eq(PlanTemplate::getSourceEventId, id).last("LIMIT 1"));
        result.put("caseId", depositedCase == null ? null : depositedCase.getCaseId());
        result.put("templateId", depositedTemplate == null ? null : depositedTemplate.getTemplateId());
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(PlanEvent request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getTitle())) {
            throw new ServiceException("事件标题不能为空");
        }
        if (!StringUtils.hasText(request.getCategory())) {
            throw new ServiceException("请选择事件类别");
        }
        request.setEventId(null);
        request.setOrgId(support.currentOrgId());
        // 统一号段发号：原子递增，无需再锁机构行
        request.setEventNo(nextEventNo());
        request.setStatus("PENDING");
        String sourceType = StringUtils.hasText(request.getSourceType()) ? request.getSourceType() : "MANUAL";
        request.setSourceType(sourceType);
        request.setDataSource(StringUtils.hasText(request.getDataSource()) ? request.getDataSource()
                : ("HISTORY_IMPORT".equals(sourceType) ? "HISTORY_IMPORT" : "MANUAL"));
        request.setIsHistory("HISTORY_IMPORT".equals(sourceType) ? 1 : 0);
        request.setOutcomeStatus("NONE");
        request.setOccurredAt(request.getOccurredAt() == null ? LocalDateTime.now(BUSINESS_ZONE) : request.getOccurredAt());
        request.setReportedAt(request.getReportedAt() == null ? LocalDateTime.now(BUSINESS_ZONE) : request.getReportedAt());
        String sourceTag = switch (sourceType) {
            case "DUTY_RECORD" -> "值班转报";
            case "MANUAL" -> "人工录入";
            case "HISTORY_IMPORT" -> "历史导入";
            default -> "上游推送";
        };
        if (!StringUtils.hasText(request.getSourceSystem())) {
            request.setSourceSystem(switch (sourceType) {
                case "DUTY_RECORD" -> "应急值守";
                case "MANUAL" -> "人工登记";
                case "HISTORY_IMPORT" -> "历史导入";
                default -> "上游系统";
            });
        }
        request.setLevelSource(StringUtils.hasText(request.getLevel()) ? sourceTag : "待人工确认");
        request.setImpactSource(StringUtils.hasText(request.getImpactDegree()) ? sourceTag : "待人工确认");
        applyRegionAndCoordinate(request);
        String operator = "SYSTEM_PUSH".equals(sourceType) ? "上游系统" : support.userName();
        eventMapper.insert(request);
        addLog(request, "REPORT", "事件上报",
                "来源：" + safe(request.getSourceSystem()) + "；" + safe(request.getDescription()), operator);
        return request.getEventId();
    }

    /**
     * 编辑未闭环/未作废事件的基础信息并留痕。
     */
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, PlanEvent request) {
        support.assertLocalWrite();
        PlanEvent entity = requireLocal(id);
        if ("CLOSED".equals(entity.getStatus()) || "CANCELED".equals(entity.getStatus())) {
            throw new ServiceException("已闭环或已作废的事件不能编辑");
        }
        if (!StringUtils.hasText(request.getTitle())) {
            throw new ServiceException("事件标题不能为空");
        }
        if (!StringUtils.hasText(request.getCategory())) {
            throw new ServiceException("请选择事件类别");
        }
        entity.setTitle(request.getTitle().strip());
        entity.setCategory(request.getCategory().strip());
        entity.setEventType(request.getEventType());
        // 事件级别与影响程度允许清空：显式传空白串表示取消已确认级别，来源同步置空
        if (request.getLevel() != null && request.getLevel().isBlank()) {
            entity.setLevel(null);
            entity.setLevelSource(null);
        } else if (StringUtils.hasText(request.getLevel()) && !Objects.equals(request.getLevel(), entity.getLevel())) {
            entity.setLevel(request.getLevel());
            entity.setLevelSource("人工确认");
        }
        if (request.getImpactDegree() != null && request.getImpactDegree().isBlank()) {
            entity.setImpactDegree(null);
            entity.setImpactSource(null);
        } else if (StringUtils.hasText(request.getImpactDegree())
                && !Objects.equals(request.getImpactDegree(), entity.getImpactDegree())) {
            entity.setImpactDegree(request.getImpactDegree());
            entity.setImpactSource("人工确认");
        }
        entity.setImpactScope(request.getImpactScope());
        entity.setRoad(request.getRoad());
        entity.setDirection(request.getDirection());
        entity.setRegion(request.getRegion());
        entity.setRegionId(request.getRegionId());
        entity.setLongitude(request.getLongitude());
        entity.setLatitude(request.getLatitude());
        applyRegionAndCoordinate(entity);
        entity.setLocation(request.getLocation());
        if (request.getOccurredAt() != null) {
            EventOutcome outcome = outcomeMapper.selectOne(new LambdaQueryWrapper<EventOutcome>()
                    .eq(EventOutcome::getEventId, id).last("LIMIT 1"));
            if (outcome != null) {
                LocalDateTime occurred = request.getOccurredAt();
                if ((outcome.getArrivedAt() != null && occurred.isAfter(outcome.getArrivedAt()))
                        || (outcome.getRecoveredAt() != null && occurred.isAfter(outcome.getRecoveredAt()))
                        || (outcome.getClosedAt() != null && occurred.isAfter(outcome.getClosedAt()))) {
                    throw new ServiceException("事件发生时间不能晚于已登记的到场、恢复或闭环时间");
                }
            }
            entity.setOccurredAt(request.getOccurredAt());
        }
        entity.setSourceSystem(request.getSourceSystem());
        entity.setReporter(request.getReporter());
        entity.setDescription(request.getDescription());
        entity.setKeywords(request.getKeywords());
        entity.setCasualties(request.getCasualties());
        entity.setWeather(request.getWeather());
        entity.setVehicles(request.getVehicles());
        eventMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PlanEvent>()
                .eq(PlanEvent::getEventId, id)
                .set(PlanEvent::getTitle, entity.getTitle())
                .set(PlanEvent::getCategory, entity.getCategory())
                .set(PlanEvent::getEventType, entity.getEventType())
                .set(PlanEvent::getLevel, entity.getLevel())
                .set(PlanEvent::getLevelSource, entity.getLevelSource())
                .set(PlanEvent::getImpactDegree, entity.getImpactDegree())
                .set(PlanEvent::getImpactSource, entity.getImpactSource())
                .set(PlanEvent::getImpactScope, entity.getImpactScope())
                .set(PlanEvent::getRoad, entity.getRoad())
                .set(PlanEvent::getDirection, entity.getDirection())
                .set(PlanEvent::getRegion, entity.getRegion())
                .set(PlanEvent::getRegionId, entity.getRegionId())
                .set(PlanEvent::getLongitude, entity.getLongitude())
                .set(PlanEvent::getLatitude, entity.getLatitude())
                .set(PlanEvent::getLocation, entity.getLocation())
                .set(PlanEvent::getOccurredAt, entity.getOccurredAt())
                .set(PlanEvent::getSourceSystem, entity.getSourceSystem())
                .set(PlanEvent::getReporter, entity.getReporter())
                .set(PlanEvent::getDescription, entity.getDescription())
                .set(PlanEvent::getKeywords, entity.getKeywords())
                .set(PlanEvent::getCasualties, entity.getCasualties())
                .set(PlanEvent::getWeather, entity.getWeather())
                .set(PlanEvent::getVehicles, entity.getVehicles()));
        addLog(entity, "EDIT", "编辑事件信息",
                "更新事件信息：" + entity.getTitle() + "（" + entity.getCategory()
                        + (StringUtils.hasText(entity.getLevel()) ? " / " + entity.getLevel() : "") + "）",
                support.userName());
    }

    /**
     * 外部系统推送事件：按外部事件编号去重，首次入库后自动尝试匹配并生成处置方案初稿；
     * 重复推送仅在事件仍为 PENDING 且无方案时补生成，绝不覆盖值班员已修改或已推送的方案。
     * <p>
     * 注意：本方法走外部签名认证，没有登录用户 JWT 上下文，严禁调用依赖登录态的
     * {@code support.assertLocalWrite()}、{@code support.readableOrgIds()}、{@code support.userName()}。
     *
     * @param request 外部事件，orgId 与 externalEventNo 必填
     * @return 事件ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long pushExternal(PlanEvent request) {
        if (request.getOrgId() == null) {
            throw new ServiceException("事件归属机构不能为空");
        }
        if (!StringUtils.hasText(request.getExternalEventNo())) {
            throw new ServiceException("外部事件编号不能为空");
        }
        if (!StringUtils.hasText(request.getTitle())) {
            throw new ServiceException("事件标题不能为空");
        }
        if (!StringUtils.hasText(request.getCategory())) {
            throw new ServiceException("事件类别不能为空");
        }
        // P-11：先锁机构行，防同一外部事件并发重复插入
        if (orgMapper.lockDutyConfiguration(request.getOrgId()) == null) {
            throw new ServiceException("事件归属机构不存在");
        }
        PlanEvent existing = eventMapper.selectOne(new LambdaQueryWrapper<PlanEvent>()
                .eq(PlanEvent::getOrgId, request.getOrgId())
                .eq(PlanEvent::getExternalEventNo, request.getExternalEventNo())
                .last("LIMIT 1"));
        if (existing != null) {
            // 已闭环/已作废事件不再被外部重放覆盖，直接幂等返回
            if ("CLOSED".equals(existing.getStatus()) || "CANCELED".equals(existing.getStatus())) {
                return existing.getEventId();
            }
            mergeExternal(existing, request);
            existing.setDataSource("EXTERNAL");
            eventMapper.updateById(existing);
            addLog(existing, "PUSH_UPDATE", "外部事件更新",
                    "外部编号 " + request.getExternalEventNo() + "，来源 " + safe(request.getSourceSystem()), "上游系统");
            // 仅当仍待生成方案且确实没有方案时，才尝试补生成初稿；已生成/已推送/处置中绝不覆盖
            if ("PENDING".equals(existing.getStatus()) && disposalByEvent(existing.getEventId()) == null) {
                autoGenerateForExternal(existing);
            }
            return existing.getEventId();
        }
        request.setEventId(null);
        request.setEventNo(nextEventNo());
        request.setStatus("PENDING");
        request.setSourceType("SYSTEM_PUSH");
        request.setDataSource("EXTERNAL");
        request.setIsHistory(0);
        request.setOutcomeStatus("NONE");
        request.setOccurredAt(request.getOccurredAt() == null ? LocalDateTime.now(BUSINESS_ZONE) : request.getOccurredAt());
        request.setReportedAt(request.getReportedAt() == null ? LocalDateTime.now(BUSINESS_ZONE) : request.getReportedAt());
        request.setLevelSource(StringUtils.hasText(request.getLevel()) ? "上游推送" : "待人工确认");
        request.setImpactSource(StringUtils.hasText(request.getImpactDegree()) ? "上游推送" : "待人工确认");
        eventMapper.insert(request);
        addLog(request, "REPORT", "事件上报",
                "来源：外部推送（" + safe(request.getSourceSystem()) + "），外部编号 " + request.getExternalEventNo(),
                "上游系统");
        autoGenerateForExternal(request);
        return request.getEventId();
    }

    /**
     * 开发/演示环境模拟外部推送：复用真实入站逻辑（自动生成初稿 + 站内提醒），并写入 SIMULATED 来源的同步日志。
     *
     * @param request 可选的事件信息，为空时全部使用演示默认值
     * @return 模拟推送结果摘要
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> simulateExternalPush(PlanEvent request) {
        if (!demoEnabled) {
            throw new ServiceException("当前环境未开启模拟外部推送");
        }
        support.assertLocalWrite();
        PlanEvent external = request == null ? new PlanEvent() : request;
        String stamp = LocalDateTime.now(BUSINESS_ZONE).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        external.setOrgId(support.currentOrgId());
        if (!StringUtils.hasText(external.getExternalEventNo())) {
            external.setExternalEventNo("EXT-SIM-" + stamp + "-"
                    + String.format("%03d", java.util.concurrent.ThreadLocalRandom.current().nextInt(1000)));
        }
        if (!StringUtils.hasText(external.getCategory())) {
            external.setCategory("交通事故");
        }
        if (!StringUtils.hasText(external.getTitle())) {
            external.setTitle("模拟外部推送：G4京港澳高速发生" + external.getCategory());
        }
        if (!StringUtils.hasText(external.getLevel())) {
            external.setLevel("Ⅲ级");
        }
        if (!StringUtils.hasText(external.getImpactDegree())) {
            external.setImpactDegree("较严重");
        }
        if (!StringUtils.hasText(external.getImpactScope())) {
            external.setImpactScope("点位级");
        }
        if (!StringUtils.hasText(external.getSourceSystem())) {
            external.setSourceSystem("外部监测预警平台（模拟）");
        }
        Long eventId = pushExternal(external);
        integrationSyncLogService.record(ExternalCapability.EVENT_PUSH, "SIM-" + stamp, 1, 1, 0,
                "SUCCESS", "联调环境模拟外部事件推送", null, external.getOrgId(),
                IntegrationSyncLogService.SOURCE_SIMULATED);
        PlanEvent saved = eventMapper.selectById(eventId);
        if (saved == null) {
            saved = external;
        }
        PlanDisposal disposal = disposalByEvent(eventId);
        boolean autoGenerated = disposal != null && "DRAFT".equals(disposal.getStatus());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", eventId);
        result.put("eventNo", saved.getEventNo());
        result.put("externalEventNo", saved.getExternalEventNo());
        result.put("status", saved.getStatus());
        result.put("autoGenerated", autoGenerated);
        result.put("disposalId", disposal == null ? null : disposal.getDisposalId());
        result.put("disposalNo", disposal == null ? null : disposal.getDisposalNo());
        result.put("message", autoGenerated
                ? "已模拟外部推送，系统已自动生成处置方案初稿（" + disposal.getDisposalNo() + "），请核对确认后推送协同调度"
                : "已模拟外部推送，暂未自动匹配到本机构已发布预案或模板，请人工定级并生成处置方案");
        return result;
    }

    /**
     * 重复推送时更新事件的描述字段，不改动状态与处置结果。
     */
    private void mergeExternal(PlanEvent target, PlanEvent source) {
        target.setTitle(source.getTitle());
        target.setCategory(source.getCategory());
        if (StringUtils.hasText(source.getEventType())) {
            target.setEventType(source.getEventType());
        }
        if (StringUtils.hasText(source.getLevel()) && !"人工确认".equals(target.getLevelSource())) {
            target.setLevel(source.getLevel());
            target.setLevelSource("上游推送");
        }
        if (StringUtils.hasText(source.getImpactDegree()) && !"人工确认".equals(target.getImpactSource())) {
            target.setImpactDegree(source.getImpactDegree());
            target.setImpactSource("上游推送");
        }
        target.setImpactScope(source.getImpactScope() == null ? target.getImpactScope() : source.getImpactScope());
        target.setRoad(source.getRoad() == null ? target.getRoad() : source.getRoad());
        target.setDirection(source.getDirection() == null ? target.getDirection() : source.getDirection());
        target.setRegion(source.getRegion() == null ? target.getRegion() : source.getRegion());
        target.setLocation(source.getLocation() == null ? target.getLocation() : source.getLocation());
        target.setOccurredAt(source.getOccurredAt() == null ? target.getOccurredAt() : source.getOccurredAt());
        target.setReportedAt(source.getReportedAt() == null ? target.getReportedAt() : source.getReportedAt());
        target.setSourceSystem(source.getSourceSystem() == null ? target.getSourceSystem() : source.getSourceSystem());
        target.setReporter(source.getReporter() == null ? target.getReporter() : source.getReporter());
        target.setDescription(source.getDescription() == null ? target.getDescription() : source.getDescription());
        target.setCasualties(source.getCasualties() == null ? target.getCasualties() : source.getCasualties());
        target.setWeather(source.getWeather() == null ? target.getWeather() : source.getWeather());
        target.setVehicles(source.getVehicles() == null ? target.getVehicles() : source.getVehicles());
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirm(Long id, String level, String impactDegree) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(id);
        if ("CLOSED".equals(event.getStatus()) || "CANCELED".equals(event.getStatus())) {
            throw new ServiceException("已闭环或已作废的事件不能调整级别");
        }
        if (!StringUtils.hasText(level) && !StringUtils.hasText(impactDegree)) {
            throw new ServiceException("请填写事件级别或影响程度");
        }
        String oldLevel = safe(event.getLevel());
        String oldImpact = safe(event.getImpactDegree());
        boolean inProgress = !"PENDING".equals(event.getStatus());
        event.setLevel(StringUtils.hasText(level) ? level : event.getLevel());
        event.setImpactDegree(StringUtils.hasText(impactDegree) ? impactDegree : event.getImpactDegree());
        event.setLevelSource("人工确认");
        event.setImpactSource("人工确认");
        if (event.getConfirmedAt() == null) {
            event.setConfirmedAt(LocalDateTime.now(BUSINESS_ZONE));
        }
        eventMapper.updateById(event);
        if (inProgress) {
            addLog(event, "UPGRADE", "处置中调整事件级别",
                    "级别由 " + (oldLevel.isEmpty() ? "未定级" : oldLevel) + " 调整为 " + safe(event.getLevel())
                            + "；影响程度由 " + (oldImpact.isEmpty() ? "未确认" : oldImpact) + " 调整为 "
                            + safe(event.getImpactDegree()),
                    support.userName());
        } else {
            addLog(event, "CONFIRM", "人工确认级别",
                    "确认级别 " + safe(event.getLevel()) + "、影响程度 " + safe(event.getImpactDegree()),
                    support.userName());
        }
    }

    /**
     * 预案与模板候选及人员物资匹配结果：本机构已发布预案排在第一候选，其次为本机构已发布模板。
     */
    public Map<String, Object> matches(Long id) {
        PlanEvent event = require(id);
        if (!support.readableOrgIds().contains(event.getOrgId())) {
            throw new ServiceException("事件不存在或无权查看");
        }
        CandidateBuildResult built = buildCandidates(event);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("event", event);
        result.put("candidates", built.candidates());
        result.put("excluded", built.excluded());
        result.put("plans", built.matchedPlans());
        return result;
    }

    /**
     * 候选构建结果：候选列表、预案库命中的已发布预案、因适用级别排除的候选数量。
     */
    private record CandidateBuildResult(List<Map<String, Object>> candidates,
                                        List<Map<String, Object>> matchedPlans,
                                        int excluded) {
    }

    /**
     * 按事件属性匹配本机构已发布预案与本机构已发布模板并排序。
     * <p>
     * 不依赖登录态，供人工匹配与外部事件自动生成初稿共用：
     * 本机构已发布预案优先于本机构已发布模板 → 非总体预案优先于总体预案 → 分值降序 → 点位级现场处置方案优先于专项预案。
     *
     * @param event 事件
     * @return 候选列表、命中的已发布预案与排除数量
     */
    private CandidateBuildResult buildCandidates(PlanEvent event) {
        List<Map<String, Object>> candidates = new ArrayList<>();
        int excluded = 0;

        // 1. 本机构已发布预案（第一候选）
        List<Map<String, Object>> matchedPlans = planDocService.matchForEvent(event);
        for (Map<String, Object> entry : matchedPlans) {
            PlanDoc plan = (PlanDoc) entry.get("plan");
            List<String> planLevels = support.split(plan.getLevels());
            if (StringUtils.hasText(event.getLevel()) && !planLevels.isEmpty()
                    && !planLevels.contains(event.getLevel())) {
                excluded++;
                continue;
            }
            int score = (int) entry.get("score");
            List<PlanNode> nodes = support.parseList(plan.getNodesJson(), PlanNode.class);
            List<PlanTask> tasks = support.parseList(plan.getTasksJson(), PlanTask.class);
            List<PlanResourceRef> refs = support.parseList(plan.getResourcesJson(), PlanResourceRef.class);
            List<PlanStaffRule> rules = support.parseList(plan.getStaffJson(), PlanStaffRule.class);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("candidateKey", "PLAN:" + plan.getPlanId());
            row.put("sourceType", "PLAN");
            row.put("planId", plan.getPlanId());
            row.put("templateId", plan.getTemplateId());
            row.put("name", plan.getPlanName());
            row.put("category", plan.getCategory());
            row.put("code", plan.getPlanCode());
            row.put("version", plan.getVersion());
            row.put("eventType", plan.getEventType());
            row.put("levels", plan.getLevels());
            row.put("impacts", plan.getImpacts());
            row.put("roads", plan.getRoads());
            row.put("orgName", support.orgName(plan.getOrgId()));
            row.put("shared", false);
            row.put("plan", plan);
            row.put("score", score);
            row.put("nodes", nodes);
            row.put("tasks", tasks);
            row.put("resources", matchResources(event.getOrgId(), refs));
            row.put("staff", matchStaff(event.getOrgId(), rules, event.getEventType(), event.getCategory()));
            row.put("staffGap", staffGap(row.get("staff"), rules));
            candidates.add(row);
        }

        // 2. 本机构已发布模板（降级候选，严格机构隔离）
        List<PlanTemplate> pool = templateService.publishedForMatch(event.getOrgId(), event.getCategory());
        for (PlanTemplate template : pool) {
            List<String> templateLevels = support.split(template.getLevels());
            if (StringUtils.hasText(event.getLevel()) && !templateLevels.isEmpty()
                    && !templateLevels.contains(event.getLevel())) {
                excluded++;
                continue;
            }
            int score = 40;
            if (StringUtils.hasText(event.getLevel()) && templateLevels.contains(event.getLevel())) {
                score += 20;
            }
            if (StringUtils.hasText(event.getImpactDegree())
                    && support.split(template.getImpacts()).contains(event.getImpactDegree())) {
                score += 10;
            }
            if (StringUtils.hasText(event.getRoad())
                    && (contains(template.getRoads(), event.getRoad()) || contains(event.getRoad(), template.getRoads()))) {
                score += 10;
            }
            if (StringUtils.hasText(event.getRegion()) && contains(template.getRegion(), event.getRegion())) {
                score += 5;
            }
            long hits = support.split(template.getKeywords()).stream()
                    .filter(key -> contains(event.getTitle(), key) || contains(event.getDescription(), key)
                            || contains(event.getKeywords(), key))
                    .count();
            score += (int) Math.min(15, hits * 3);
            List<PlanNode> nodes = support.parseList(template.getNodesJson(), PlanNode.class);
            List<PlanTask> tasks = support.parseList(template.getTasksJson(), PlanTask.class);
            List<PlanResourceRef> refs = support.parseList(template.getResourcesJson(), PlanResourceRef.class);
            List<PlanStaffRule> rules = support.parseList(template.getStaffJson(), PlanStaffRule.class);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("candidateKey", "TEMPLATE:" + template.getTemplateId());
            row.put("sourceType", "TEMPLATE");
            row.put("planId", null);
            row.put("templateId", template.getTemplateId());
            row.put("name", template.getTemplateName());
            row.put("category", template.getCategory());
            row.put("code", template.getTemplateCode());
            row.put("version", template.getVersion());
            row.put("eventType", template.getEventType());
            row.put("levels", template.getLevels());
            row.put("impacts", template.getImpacts());
            row.put("roads", template.getRoads());
            row.put("orgName", template.getOrgName());
            row.put("shared", false);
            row.put("template", template);
            row.put("score", score);
            row.put("nodes", nodes);
            row.put("tasks", tasks);
            row.put("resources", matchResources(event.getOrgId(), refs));
            row.put("staff", matchStaff(event.getOrgId(), rules, event.getEventType(), event.getCategory()));
            row.put("staffGap", staffGap(row.get("staff"), rules));
            candidates.add(row);
        }

        // 排序优先级：① 本机构已发布预案优先于本机构模板 ② 非「总体预案」优先于「总体预案」作兜底
        // ③ 同层内按匹配分值降序 ④ 分数相同时，点位级事件「现场处置方案」优先于「专项预案」
        boolean pointLevel = StringUtils.hasText(event.getImpactScope())
                && "点位级".equals(event.getImpactScope().strip());
        candidates.sort((a, b) -> {
            int typeCmp = Boolean.compare("TEMPLATE".equals(a.get("sourceType")), "TEMPLATE".equals(b.get("sourceType")));
            if (typeCmp != 0) {
                return typeCmp;
            }
            String categoryA = candidateCategory(a);
            String categoryB = candidateCategory(b);
            boolean aOverall = "总体预案".equals(categoryA);
            boolean bOverall = "总体预案".equals(categoryB);
            if (aOverall != bOverall) {
                return Boolean.compare(aOverall, bOverall);
            }
            int scoreCmp = Integer.compare((int) b.get("score"), (int) a.get("score"));
            if (scoreCmp != 0) {
                return scoreCmp;
            }
            if (pointLevel) {
                int aOnsite = "现场处置方案".equals(categoryA) ? 0 : 1;
                int bOnsite = "现场处置方案".equals(categoryB) ? 0 : 1;
                return Integer.compare(aOnsite, bOnsite);
            }
            return 0;
        });

        return new CandidateBuildResult(candidates, matchedPlans, excluded);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long generate(Long eventId, Long templateId) {
        return generate(eventId, null, templateId);
    }

    /**
     * 基于所选已发布预案（优先）或已发布模板生成处置方案，保证预览与生成内容完全一致。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long generate(Long eventId, Long planId, Long templateId) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if ("PUSHED".equals(event.getStatus()) || "HANDLING".equals(event.getStatus())
                || "CLOSED".equals(event.getStatus()) || "CANCELED".equals(event.getStatus())) {
            throw new ServiceException("事件已推送、处置中、闭环或作废，不能重新生成方案");
        }
        if (planId == null && templateId == null) {
            throw new ServiceException("请选择匹配的已发布预案或模板");
        }
        // P-14：生成方案号前锁机构行，彻底避免重生成撞 disposalNo
        if (orgMapper.lockDutyConfiguration(event.getOrgId()) == null) {
            throw new ServiceException("事件归属机构不存在");
        }
        return generateInternal(event, planId, templateId, support.userName());
    }

    /**
     * 基于所选已发布预案（优先）或已发布模板生成处置方案，不依赖登录态，供人工生成与外部自动生成共用。
     *
     * @param event        事件
     * @param planId       预案ID，优先
     * @param templateId   模板ID
     * @param operatorName 操作人名称（写入方案编制人与事件日志）
     * @return 处置方案ID
     */
    private Long generateInternal(PlanEvent event, Long planId, Long templateId, String operatorName) {
        Long eventId = event.getEventId();
        List<PlanNode> nodes;
        List<PlanTask> tasks;
        List<PlanResourceRef> refs;
        List<PlanStaffRule> rules;
        Long resolvedPlanId = null;
        Long resolvedTemplateId = null;
        String version;
        String sourceDesc;

        if (planId != null) {
            PlanDoc plan = planDocService.require(planId);
            if (!Objects.equals(event.getOrgId(), plan.getOrgId())) {
                throw new ServiceException("预案不属于事件所属机构");
            }
            if (!"PUBLISHED".equals(plan.getStatus())) {
                throw new ServiceException("只能使用已发布预案生成方案");
            }
            resolvedPlanId = plan.getPlanId();
            resolvedTemplateId = plan.getTemplateId();
            version = plan.getVersion();
            sourceDesc = "预案“" + plan.getPlanName() + "”";
            nodes = support.parseList(plan.getNodesJson(), PlanNode.class);
            tasks = support.parseList(plan.getTasksJson(), PlanTask.class);
            refs = support.parseList(plan.getResourcesJson(), PlanResourceRef.class);
            rules = support.parseList(plan.getStaffJson(), PlanStaffRule.class);
        } else {
            PlanTemplate template = templateMapper.selectById(templateId);
            if (template == null || !support.isTemplateVisibleTo(template, event.getOrgId())) {
                throw new ServiceException("模板不存在或无权用于该事件");
            }
            if (!"PUBLISHED".equals(template.getStatus())) {
                throw new ServiceException("只能使用已发布模板生成方案");
            }
            resolvedTemplateId = template.getTemplateId();
            version = template.getVersion();
            sourceDesc = "模板“" + template.getTemplateName() + "”";
            nodes = support.parseList(template.getNodesJson(), PlanNode.class);
            tasks = support.parseList(template.getTasksJson(), PlanTask.class);
            refs = support.parseList(template.getResourcesJson(), PlanResourceRef.class);
            rules = support.parseList(template.getStaffJson(), PlanStaffRule.class);
            templateService.incrementUsage(template.getTemplateId());
        }

        PlanDisposal old = disposalByEvent(eventId);
        if (old != null && "DRAFT".equals(old.getStatus())) {
            disposalMapper.deleteById(old.getDisposalId());
        }
        PlanDisposal disposal = new PlanDisposal();
        disposal.setOrgId(event.getOrgId());
        disposal.setDisposalNo(support.nextNo("DZ"));
        disposal.setEventId(eventId);
        disposal.setTemplateId(resolvedTemplateId);
        disposal.setPlanId(resolvedPlanId);
        disposal.setPlanVersion(version);
        disposal.setStatus("DRAFT");
        disposal.setCreatedByName(operatorName);
        disposal.setNodesJson(support.toJson(toNodeMaps(nodes)));
        disposal.setTasksJson(support.toJson(toTaskMaps(tasks)));
        disposal.setResourcesJson(support.toJson(matchResources(event.getOrgId(), refs)));
        disposal.setStaffJson(support.toJson(matchStaff(event.getOrgId(), rules, event.getEventType(), event.getCategory())));
        disposal.setAdjustmentsJson("[]");
        disposalMapper.insert(disposal);

        event.setStatus("GENERATED");
        event.setLinkedPlanId(resolvedPlanId);
        event.setLinkedTemplateId(resolvedTemplateId);
        event.setGeneratedAt(LocalDateTime.now(BUSINESS_ZONE));
        // 切源时显式置空另一侧绑定，避免残留旧预案/旧模板
        eventMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PlanEvent>()
                .eq(PlanEvent::getEventId, eventId)
                .set(PlanEvent::getStatus, "GENERATED")
                .set(PlanEvent::getLinkedPlanId, resolvedPlanId)
                .set(PlanEvent::getLinkedTemplateId, resolvedTemplateId)
                .set(PlanEvent::getGeneratedAt, event.getGeneratedAt()));
        addLog(event, "GENERATE", "生成处置方案",
                "匹配" + sourceDesc + "，带入 " + nodes.size() + " 个节点、"
                        + tasks.size() + " 项任务，关联人员 " + support.parseMapList(disposal.getStaffJson()).size()
                        + " 名、物资 " + support.parseMapList(disposal.getResourcesJson()).size() + " 项",
                operatorName);
        return disposal.getDisposalId();
    }

    /**
     * 外部事件入站后自动匹配并生成处置方案初稿，同时投递站内提醒。
     * <p>
     * 运行在外部签名认证链路中，没有登录用户上下文，因此全部使用显式机构ID与系统操作人名称。
     *
     * @param event 已入库的事件
     */
    private void autoGenerateForExternal(PlanEvent event) {
        List<Map<String, Object>> candidates = buildCandidates(event).candidates();
        if (!candidates.isEmpty()) {
            Map<String, Object> first = candidates.get(0);
            Long planId = parseLong(first.get("planId"));
            Long templateId = parseLong(first.get("templateId"));
            String sourceType = safe(first.get("sourceType"));
            String sourceName = ("PLAN".equals(sourceType) ? "预案“" : "模板“") + safe(first.get("name")) + "”";
            Long disposalId = generateInternal(event, planId, templateId, "系统自动生成");
            PlanDisposal disposal = disposalMapper.selectById(disposalId);
            String disposalNo = disposal == null ? "" : safe(disposal.getDisposalNo());
            Map<String, String> vars = support.vars(
                    "orgName", safe(support.orgName(event.getOrgId())),
                    "title", safe(event.getTitle()),
                    "eventNo", safe(event.getEventNo()),
                    "category", safe(event.getCategory()),
                    "level", StringUtils.hasText(event.getLevel()) ? event.getLevel() : "待定级",
                    "sourceName", sourceName,
                    "disposalNo", disposalNo);
            try {
                support.notifyByPermissions(event.getOrgId(), "PLAN_EVENT_DISPOSAL_READY",
                        List.of("plan:event:push", "plan:event:generate"),
                        "PLAN_EVENT", event.getEventId(),
                        "/plan/generate?eventId=" + event.getEventId(),
                        "PLAN_EVENT_DISPOSAL_READY:" + event.getEventId(), vars);
            } catch (RuntimeException ex) {
                log.warn("外部事件 {} 自动生成方案后投递站内提醒失败：{}", event.getEventId(), ex.getMessage());
            }
            return;
        }
        addLog(event, "AUTO_MATCH_EMPTY", "自动匹配未命中",
                "未命中本机构已发布预案或模板，事件保留为待生成方案，等待人工定级并生成处置方案", "系统自动生成");
        Map<String, String> vars = support.vars(
                "orgName", safe(support.orgName(event.getOrgId())),
                "title", safe(event.getTitle()),
                "eventNo", safe(event.getEventNo()),
                "category", safe(event.getCategory()),
                "level", StringUtils.hasText(event.getLevel()) ? event.getLevel() : "待定级");
        try {
            support.notifyByPermissions(event.getOrgId(), "PLAN_EVENT_PENDING_HANDLE",
                    List.of("plan:event:confirm", "plan:event:generate", "plan:event:push"),
                    "PLAN_EVENT", event.getEventId(),
                    "/plan/generate?eventId=" + event.getEventId(),
                    "PLAN_EVENT_PENDING_HANDLE:" + event.getEventId(), vars);
        } catch (RuntimeException ex) {
            log.warn("外部事件 {} 未命中预案时投递站内提醒失败：{}", event.getEventId(), ex.getMessage());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void adjust(Long disposalId, String note) {
        PlanDisposal disposal = requireDisposal(disposalId);
        adjustContent(disposal.getEventId(), note, null, null, null, null);
    }

    /**
     * 调整草稿处置方案：支持实质调整流程节点、任务、物资数量、联动人员并记录调整说明。
     */
    @Transactional(rollbackFor = Exception.class)
    public void adjustContent(Long eventId, String note,
                              List<Map<String, Object>> nodes,
                              List<Map<String, Object>> tasks,
                              List<Map<String, Object>> resources,
                              List<Map<String, Object>> staff) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if (!"GENERATED".equals(event.getStatus())) {
            throw new ServiceException("当前事件状态不允许执行该操作");
        }
        PlanDisposal disposal = disposalByEvent(eventId);
        if (disposal == null) {
            throw new ServiceException("请先生成处置方案");
        }
        if (!"DRAFT".equals(disposal.getStatus())) {
            throw new ServiceException("方案已推送，不能再调整");
        }
        List<String> changes = new ArrayList<>();
        if (nodes != null) {
            List<Map<String, Object>> normalized = new ArrayList<>();
            int idx = 1;
            for (Map<String, Object> row : nodes) {
                String name = safe(row.get("name")).strip();
                if (name.isEmpty()) {
                    continue;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("no", idx++);
                item.put("name", name);
                item.put("duration", safe(row.get("duration")).strip());
                item.put("owner", safe(row.get("owner")).strip());
                item.put("output", safe(row.get("output")).strip());
                item.put("standard", safe(row.get("standard")).strip());
                normalized.add(item);
            }
            disposal.setNodesJson(support.toJson(normalized));
            changes.add("流程节点(" + normalized.size() + "项)");
        }
        if (tasks != null) {
            List<Map<String, Object>> normalized = new ArrayList<>();
            int idx = 1;
            for (Map<String, Object> row : tasks) {
                String taskText = safe(row.get("task")).strip();
                if (taskText.isEmpty()) {
                    continue;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("no", idx++);
                item.put("task", taskText);
                item.put("owner", safe(row.get("owner")).strip());
                item.put("due", safe(row.get("due")).strip());
                item.put("standard", safe(row.get("standard")).strip());
                normalized.add(item);
            }
            disposal.setTasksJson(support.toJson(normalized));
            changes.add("任务(" + normalized.size() + "项)");
        }
        if (resources != null) {
            List<PlanResourceRef> refs = new ArrayList<>();
            for (Map<String, Object> row : resources) {
                String name = safe(row.get("name")).strip();
                Long materialId = parseLong(row.get("materialId"));
                if (name.isEmpty() && materialId == null) {
                    continue;
                }
                BigDecimal qty = parseDecimal(row.get("qty"));
                if (qty.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new ServiceException("物资“" + (name.isEmpty() ? materialId : name) + "”需求数量须大于 0");
                }
                PlanResourceRef ref = new PlanResourceRef();
                ref.setMaterialId(materialId);
                ref.setName(name);
                ref.setQty(qty);
                ref.setUnit(safe(row.get("unit")).strip());
                ref.setNote(safe(row.get("note")).strip());
                refs.add(ref);
            }
            disposal.setResourcesJson(support.toJson(matchResources(event.getOrgId(), refs)));
            changes.add("联动物资(" + refs.size() + "项)");
        }
        if (staff != null) {
            List<Map<String, Object>> normalized = new ArrayList<>();
            List<Map<String, Object>> originalStaff = support.parseMapList(disposal.getStaffJson());
            for (int staffIndex = 0; staffIndex < staff.size(); staffIndex++) {
                Map<String, Object> row = staff.get(staffIndex);
                Long staffId = parseLong(row.get("staffId"));
                RescueStaff entity = staffId == null ? null : staffMapper.selectById(staffId);
                if (entity != null && !Objects.equals(event.getOrgId(), entity.getOrgId())) {
                    entity = null;
                }
                String name = safe(row.get("name")).strip();
                if (name.isEmpty() && entity != null) {
                    name = entity.getStaffName();
                }
                if (name.isEmpty()) {
                    continue;
                }
                String rawPhone = safe(row.get("phone")).strip();
                Long previousStaffId = staffIndex < originalStaff.size()
                        ? parseLong(originalStaff.get(staffIndex).get("staffId")) : null;
                Long currentStaffId = entity == null ? staffId : entity.getStaffId();
                boolean staffChanged = entity != null && !Objects.equals(previousStaffId, currentStaffId);
                // 换人或前端未填（含脱敏）手机号时，一律以新台账人员号码为准，避免残留前一个人的电话
                if (entity != null && (staffChanged || rawPhone.isEmpty() || rawPhone.contains("****"))) {
                    rawPhone = safe(entity.getPhone());
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("staffId", entity == null ? staffId : entity.getStaffId());
                item.put("teamId", entity == null ? parseLong(row.get("teamId")) : entity.getTeamId());
                item.put("name", name);
                item.put("post", safe(row.get("post")).isBlank() && entity != null ? entity.getPost() : safe(row.get("post")).strip());
                item.put("role", safe(row.get("role")).strip());
                item.put("team", safe(row.get("team")).isBlank() && entity != null ? teamName(entity.getTeamId()) : safe(row.get("team")).strip());
                item.put("phone", rawPhone);
                normalized.add(item);
            }
            disposal.setStaffJson(support.toJson(normalized));
            changes.add("联动人员(" + normalized.size() + "人)");
        }
        String cleanNote = note == null ? "" : note.strip();
        if (cleanNote.isEmpty() && changes.isEmpty()) {
            throw new ServiceException("请修改方案内容或填写调整说明");
        }
        String content = cleanNote.isEmpty()
                ? "调整方案内容：" + String.join("、", changes)
                : (changes.isEmpty() ? cleanNote : cleanNote + "（同步更新：" + String.join("、", changes) + "）");
        List<Map<String, Object>> adjustments = support.parseMapList(disposal.getAdjustmentsJson());
        Map<String, Object> logRow = new LinkedHashMap<>();
        logRow.put("time", LocalDateTime.now(BUSINESS_ZONE).format(TIME));
        logRow.put("user", support.userName());
        logRow.put("content", content);
        adjustments.add(logRow);
        disposal.setAdjustmentsJson(support.toJson(adjustments));
        disposalMapper.updateById(disposal);
        addLog(event, "ADJUST", "调整处置方案", content, support.userName());
    }

    @Transactional(rollbackFor = Exception.class)
    public String push(Long eventId, String note) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if (!"GENERATED".equals(event.getStatus())) {
            throw new ServiceException("当前事件状态不允许执行该操作");
        }
        PlanDisposal disposal = disposalByEvent(eventId);
        if (disposal == null) {
            throw new ServiceException("请先生成处置方案");
        }
        if (!"DRAFT".equals(disposal.getStatus())) {
            throw new ServiceException("该方案已推送");
        }
        if (StringUtils.hasText(note)) {
            adjust(disposal.getDisposalId(), note);
            disposal = requireDisposal(disposal.getDisposalId());
        }
        String operator = support.userName();
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        Map<String, Object> payload = buildPushPayload(event, disposal, operator, now);
        int nodeCount = ((List<?>) payload.get("nodes")).size();
        int taskCount = ((List<?>) payload.get("tasks")).size();
        // P-11：先占用人员并校验可用性，再调外部派单；外推失败随事务回滚占用，杜绝「外部已派单、本系统未推送」
        occupyDisposalStaff(event, disposal);
        PortResult portResult = dispatchPushPort.push(disposal.getDisposalId(), payload);
        if (portResult.isFailed()) {
            throw new ServiceException("推送失败：" + portResult.message());
        }
        String receipt = portResult.message();
        disposal.setStatus("PUSHED");
        disposal.setPushedAt(now);
        disposal.setPushTarget(PUSH_TARGET);
        disposal.setPushTasks(taskCount);
        disposal.setPushNodes(nodeCount);
        disposal.setReceipt(receipt);
        disposalMapper.updateById(disposal);

        PlanPush push = new PlanPush();
        push.setOrgId(event.getOrgId());
        push.setEventId(eventId);
        push.setDisposalId(disposal.getDisposalId());
        push.setTarget(PUSH_TARGET);
        push.setTasks(taskCount);
        push.setNodes(nodeCount);
        push.setOperator(operator);
        push.setPushTime(now);
        push.setStatus(portResult.result());
        push.setReceipt(receipt);
        push.setPayloadJson(support.toJson(payload));
        pushMapper.insert(push);

        event.setStatus("PUSHED");
        event.setPushedAt(now);
        event.setReceipt(receipt);
        eventMapper.updateById(event);
        addLog(event, "PUSH", "推送协同调度", receipt, "系统");
        return receipt;
    }

    /**
     * 构造推送协同指挥调度的完整结构化方案报文。
     *
     * @param event    事件
     * @param disposal 处置方案
     * @param operator 推送确认人（当前值班操作人）
     * @param pushedAt 推送时间（北京时间）
     * @return 完整结构化报文
     */
    private Map<String, Object> buildPushPayload(PlanEvent event, PlanDisposal disposal,
                                                 String operator, LocalDateTime pushedAt) {
        List<Map<String, Object>> nodes = support.parseMapList(disposal.getNodesJson());
        List<Map<String, Object>> tasks = support.parseMapList(disposal.getTasksJson());
        List<Map<String, Object>> staff = support.parseMapList(disposal.getStaffJson());
        List<Map<String, Object>> resources = support.parseMapList(disposal.getResourcesJson());
        List<Map<String, Object>> adjustments = support.parseMapList(disposal.getAdjustmentsJson());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("schemaVersion", "1.0");
        payload.put("disposalId", disposal.getDisposalId());
        payload.put("disposalNo", disposal.getDisposalNo());
        payload.put("eventId", event.getEventId());
        payload.put("eventNo", event.getEventNo());
        payload.put("externalEventNo", event.getExternalEventNo());
        payload.put("orgId", event.getOrgId());
        payload.put("orgName", support.orgName(event.getOrgId()));
        payload.put("confirmedBy", operator);
        payload.put("pushedAt", pushedAt == null ? null : pushedAt.format(DATE_TIME_FMT));
        payload.put("taskCount", tasks.size());
        payload.put("nodeCount", nodes.size());
        payload.put("staffCount", staff.size());
        payload.put("resourceCount", resources.size());

        Map<String, Object> eventInfo = new LinkedHashMap<>();
        eventInfo.put("title", event.getTitle());
        eventInfo.put("category", event.getCategory());
        eventInfo.put("eventType", event.getEventType());
        eventInfo.put("level", event.getLevel());
        eventInfo.put("impactDegree", event.getImpactDegree());
        eventInfo.put("impactScope", event.getImpactScope());
        eventInfo.put("road", event.getRoad());
        eventInfo.put("direction", event.getDirection());
        eventInfo.put("region", event.getRegion());
        eventInfo.put("location", event.getLocation());
        eventInfo.put("longitude", event.getLongitude());
        eventInfo.put("latitude", event.getLatitude());
        eventInfo.put("occurredAt", event.getOccurredAt() == null ? null : event.getOccurredAt().format(DATE_TIME_FMT));
        eventInfo.put("reportedAt", event.getReportedAt() == null ? null : event.getReportedAt().format(DATE_TIME_FMT));
        eventInfo.put("sourceType", event.getSourceType());
        eventInfo.put("sourceSystem", event.getSourceSystem());
        eventInfo.put("description", event.getDescription());
        eventInfo.put("casualties", event.getCasualties());
        eventInfo.put("weather", event.getWeather());
        eventInfo.put("vehicles", event.getVehicles());
        payload.put("event", eventInfo);

        Long planId = disposal.getPlanId();
        Long templateId = disposal.getTemplateId();
        String sourceType;
        String code = null;
        String name = null;
        String planCategory = null;
        if (planId != null) {
            sourceType = "PLAN";
            PlanDoc plan = planDocService.require(planId);
            code = plan.getPlanCode();
            name = plan.getPlanName();
            planCategory = plan.getCategory();
        } else if (templateId != null) {
            sourceType = "TEMPLATE";
            PlanTemplate template = templateMapper.selectById(templateId);
            if (template != null) {
                code = template.getTemplateCode();
                name = template.getTemplateName();
                planCategory = template.getCategory();
            }
        } else {
            sourceType = null;
        }
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("sourceType", sourceType);
        source.put("planId", planId);
        source.put("templateId", templateId);
        source.put("code", code);
        source.put("name", name);
        source.put("planCategory", planCategory);
        source.put("version", disposal.getPlanVersion());
        payload.put("source", source);

        payload.put("nodes", nodes);
        payload.put("tasks", tasks);
        payload.put("staff", staff);
        payload.put("resources", resources);
        payload.put("adjustments", adjustments);
        return payload;
    }

    @Transactional(rollbackFor = Exception.class)
    public void startHandling(Long eventId) {
        startHandling(eventId, null);
    }

    /**
     * 启动现场处置：
     * - PENDING：小微/无模板事件快速直处；
     * - GENERATED：外部调度未接入或推送失败时经线下确认转处置；
     * - PUSHED：正常启动现场处置。
     */
    @Transactional(rollbackFor = Exception.class)
    public void startHandling(Long eventId, String note) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        String status = event.getStatus();
        if (!Set.of("PENDING", "GENERATED", "PUSHED").contains(status)) {
            throw new ServiceException("仅待生成方案、已生成初稿或已推送的事件可以进入处置");
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        String cleanNote = note == null ? "" : note.strip();
        PlanDisposal disposal = disposalByEvent(eventId);
        if ("GENERATED".equals(status) && disposal != null && "DRAFT".equals(disposal.getStatus())) {
            List<Map<String, Object>> nodes = support.parseMapList(disposal.getNodesJson());
            List<Map<String, Object>> tasks = support.parseMapList(disposal.getTasksJson());
            String receipt = cleanNote.isEmpty() ? "线下确认启动现场处置" : "线下确认：" + cleanNote;
            disposal.setStatus("PUSHED");
            disposal.setPushedAt(now);
            disposal.setPushTarget("线下确认处置");
            disposal.setPushTasks(tasks.size());
            disposal.setPushNodes(nodes.size());
            disposal.setReceipt(receipt);
            disposalMapper.updateById(disposal);
            event.setPushedAt(now);
            event.setReceipt(receipt);
        }
        event.setStatus("HANDLING");
        event.setStartedAt(now);
        eventMapper.updateById(event);
        if (disposal != null) {
            occupyDisposalStaff(event, disposal);
        }
        String logTitle = switch (status) {
            case "PENDING" -> "快速直处";
            case "GENERATED" -> "线下确认处置";
            default -> "开始处置";
        };
        String logContent = !cleanNote.isEmpty() ? cleanNote : switch (status) {
            case "PENDING" -> "小微/无模板事件直接转入现场处置跟踪";
            case "GENERATED" -> "经线下确认调度，处置方案转入现场执行";
            default -> "现场处置启动，进入处置跟踪";
        };
        addLog(event, "START", logTitle, logContent, support.userName());
    }

    /**
     * 误报作废：将未闭环事件置为 CANCELED，释放已占用的救援人员并排除出统计与待办。
     */
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long eventId, String reason) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if ("CLOSED".equals(event.getStatus())) {
            throw new ServiceException("已闭环事件不能作废");
        }
        if ("CANCELED".equals(event.getStatus())) {
            throw new ServiceException("该事件已作废");
        }
        if (!StringUtils.hasText(reason)) {
            throw new ServiceException("请填写作废原因");
        }
        event.setStatus("CANCELED");
        eventMapper.updateById(event);
        // P-11：作废同时终结关联方案，避免方案侧继续可推/可闭环
        disposalMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PlanDisposal>()
                .eq(PlanDisposal::getEventId, eventId)
                .ne(PlanDisposal::getStatus, "CANCELED")
                .set(PlanDisposal::getStatus, "CANCELED"));
        cancelResourceDocsForEvent(event);
        resourceLedgerService.releaseStaffForEvent(eventId, "CANCELLED");
        addLog(event, "CANCEL", "误报作废", reason.strip(), support.userName());
        syncDutyRecords(event, false);
    }

    /**
     * 逻辑删除已作废（误报）事件；未作废或已产生实际物资流转/案例模板沉淀的事件禁止删除。
     *
     * @param eventId 事件ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long eventId) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if (!"CANCELED".equals(event.getStatus())) {
            throw new ServiceException("仅已作废的事件可删除");
        }
        long acceptedMoves = moveMapper.selectCount(new LambdaQueryWrapper<
                        com.jtzn.emergency.resource.entity.ResourceStockMove>()
                .eq(com.jtzn.emergency.resource.entity.ResourceStockMove::getEventId, eventId)
                .eq(com.jtzn.emergency.resource.entity.ResourceStockMove::getStatus, "ACCEPTED"));
        if (acceptedMoves > 0) {
            throw new ServiceException("该事件已关联生效的物资出入库单，不能删除");
        }
        long activeTransfers = resourceTransferMapper.selectCount(new LambdaQueryWrapper<
                        com.jtzn.emergency.resource.entity.ResourceTransfer>()
                .eq(com.jtzn.emergency.resource.entity.ResourceTransfer::getEventId, eventId)
                .in(com.jtzn.emergency.resource.entity.ResourceTransfer::getStatus,
                        List.of("OUTBOUND", "SIGNED", "RETURNED")));
        if (activeTransfers > 0) {
            throw new ServiceException("该事件已关联出库或签收的物资调拨单，不能删除");
        }
        long cases = caseMapper.selectCount(new LambdaQueryWrapper<PlanCase>()
                .eq(PlanCase::getSourceEventId, eventId));
        long templates = templateMapper.selectCount(new LambdaQueryWrapper<PlanTemplate>()
                .eq(PlanTemplate::getSourceEventId, eventId));
        if (cases + templates > 0) {
            throw new ServiceException("该事件已沉淀为案例或模板，不能删除");
        }
        Long activeEvals = jdbc.queryForObject(
                "SELECT COUNT(*) FROM emg_eval_task WHERE event_id = :eventId AND deleted = 0 AND status <> 'CANCELLED'",
                new MapSqlParameterSource("eventId", eventId),
                Long.class);
        if (activeEvals != null && activeEvals > 0) {
            throw new ServiceException("该事件已关联有效评估任务，不能删除");
        }
        List<PlanDisposal> disposals = disposalMapper.selectList(new LambdaQueryWrapper<PlanDisposal>()
                .eq(PlanDisposal::getEventId, eventId));
        for (PlanDisposal disposal : disposals) {
            attachmentService.deleteByBiz("DISPOSAL", disposal.getDisposalId());
        }
        attachmentService.deleteByBiz("EVENT", eventId);
        disposalMapper.delete(new LambdaQueryWrapper<PlanDisposal>()
                .eq(PlanDisposal::getEventId, eventId));
        outcomeMapper.delete(new LambdaQueryWrapper<EventOutcome>()
                .eq(EventOutcome::getEventId, eventId));
        reviewMapper.delete(new LambdaQueryWrapper<PlanReview>()
                .eq(PlanReview::getEventId, eventId));
        logMapper.delete(new LambdaQueryWrapper<PlanEventLog>()
                .eq(PlanEventLog::getEventId, eventId));
        pushMapper.delete(new LambdaQueryWrapper<PlanPush>()
                .eq(PlanPush::getEventId, eventId));
        eventMapper.deleteById(eventId);
    }

    /**
     * R-10：事件误报作废时联动止血在途资源单据，避免作废事件继续占用/消耗物资。
     * <p>① 待审批出入库单直接驳回；② 待审批/已审批未出库的调拨单取消并补一条流转日志。</p>
     *
     * @param event 已作废的事件
     */
    private void cancelResourceDocsForEvent(PlanEvent event) {
        Long eventId = event.getEventId();
        moveMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<
                        com.jtzn.emergency.resource.entity.ResourceStockMove>()
                .eq(com.jtzn.emergency.resource.entity.ResourceStockMove::getEventId, eventId)
                .eq(com.jtzn.emergency.resource.entity.ResourceStockMove::getStatus, "PENDING")
                .set(com.jtzn.emergency.resource.entity.ResourceStockMove::getStatus, "REJECTED")
                .setSql("note = CONCAT(COALESCE(note, ''), '；关联应急事件已误报作废，自动驳回')"));
        List<com.jtzn.emergency.resource.entity.ResourceTransfer> transfers =
                resourceTransferMapper.selectList(new LambdaQueryWrapper<
                                com.jtzn.emergency.resource.entity.ResourceTransfer>()
                        .eq(com.jtzn.emergency.resource.entity.ResourceTransfer::getEventId, eventId)
                        .in(com.jtzn.emergency.resource.entity.ResourceTransfer::getStatus,
                                List.of("PENDING", "APPROVED")));
        for (com.jtzn.emergency.resource.entity.ResourceTransfer transfer : transfers) {
            resourceTransferMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<
                            com.jtzn.emergency.resource.entity.ResourceTransfer>()
                    .eq(com.jtzn.emergency.resource.entity.ResourceTransfer::getTransferId, transfer.getTransferId())
                    .in(com.jtzn.emergency.resource.entity.ResourceTransfer::getStatus,
                            List.of("PENDING", "APPROVED"))
                    .set(com.jtzn.emergency.resource.entity.ResourceTransfer::getStatus, "CANCELLED")
                    .set(com.jtzn.emergency.resource.entity.ResourceTransfer::getRejectReason,
                            "关联应急事件已误报作废，自动取消"));
            com.jtzn.emergency.resource.entity.ResourceTransferLog log =
                    new com.jtzn.emergency.resource.entity.ResourceTransferLog();
            log.setOrgId(transfer.getFromOrgId() == null ? transfer.getOrgId() : transfer.getFromOrgId());
            log.setTransferId(transfer.getTransferId());
            log.setAction("CANCEL");
            log.setOperator(support.userName());
            log.setRemark("关联应急事件已误报作废，自动取消");
            resourceTransferLogMapper.insert(log);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void close(Long eventId) {
        close(eventId, false);
    }

    /**
     * 事件闭环：
     * - 要求处置结果已确认；若 confirmOutcome=true 且当前账号具备 event:outcome:edit，支持一步「确认结果并闭环」；
     * - 闭环时间优先取处置结果的实际结束时间 outcome.closedAt；
     * - 同步将关联处置方案置为 CLOSED 并释放占用人员。
     */
    @Transactional(rollbackFor = Exception.class)
    public void close(Long eventId, boolean confirmOutcome) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if (!"PUSHED".equals(event.getStatus()) && !"HANDLING".equals(event.getStatus())) {
            throw new ServiceException("仅已推送或处置中的事件可以闭环");
        }
        EventOutcome outcome = outcomeByEvent(eventId);
        if (outcome == null) {
            throw new ServiceException("请先登记事件处置结果再闭环");
        }
        // 闭环前必须先结清关联资源单据：待审批出入库、未签收调拨都还在途，
        // 直接闭环会让单据悬空挂在已关闭事件上，事后既无法归集成本也无法追责。
        // 已签收（SIGNED）的调拨允许闭环：物资已送达现场并计入台班成本，可回收物资在事后归还。
        long pendingMoves = moveMapper.selectCount(new LambdaQueryWrapper<
                        com.jtzn.emergency.resource.entity.ResourceStockMove>()
                .eq(com.jtzn.emergency.resource.entity.ResourceStockMove::getEventId, eventId)
                .eq(com.jtzn.emergency.resource.entity.ResourceStockMove::getStatus, "PENDING"));
        long activeTransfers = resourceTransferMapper.selectCount(new LambdaQueryWrapper<
                        com.jtzn.emergency.resource.entity.ResourceTransfer>()
                .eq(com.jtzn.emergency.resource.entity.ResourceTransfer::getEventId, eventId)
                .in(com.jtzn.emergency.resource.entity.ResourceTransfer::getStatus,
                        List.of("PENDING", "APPROVED", "OUTBOUND")));
        if (pendingMoves > 0 || activeTransfers > 0) {
            throw new ServiceException("该事件仍有未完结的关联资源单据（待审批出入库 " + pendingMoves
                    + " 笔、未签收调拨 " + activeTransfers + " 笔），请先完成审批/签收或取消后再闭环");
        }
        if (!Integer.valueOf(1).equals(outcome.getConfirmed())) {
            if (!confirmOutcome) {
                throw new ServiceException("处置结果尚未确认，请先确认处置结果或点击「确认结果并闭环」");
            }
            if (!support.hasPermission("event:outcome:edit")) {
                throw new ServiceException("当前账号没有确认处置结果权限，请先由有权限人员确认处置结果");
            }
            outcome.setConfirmed(1);
            outcome.setConfirmedBy(support.userId());
            outcome.setConfirmedAt(LocalDateTime.now(BUSINESS_ZONE));
            outcomeMapper.updateById(outcome);
            addLog(event, "OUTCOME_CONFIRM", "确认处置结果", "闭环时同步确认处置结果，可用于评估与统计", support.userName());
        }
        LocalDateTime closedAt = outcome.getClosedAt() != null ? outcome.getClosedAt() : LocalDateTime.now(BUSINESS_ZONE);
        event.setStatus("CLOSED");
        event.setClosedAt(closedAt);
        event.setOutcomeStatus("CONFIRMED");
        eventMapper.updateById(event);
        PlanDisposal disposal = disposalByEvent(eventId);
        if (disposal != null && !"CLOSED".equals(disposal.getStatus())) {
            disposal.setStatus("CLOSED");
            disposalMapper.updateById(disposal);
        }
        resourceLedgerService.releaseStaffForEvent(eventId, "COMPLETED");
        addLog(event, "CLOSE", "事件闭环", "处置完成，事件闭环（结束时间：" + closedAt + "）", support.userName());
        syncDutyRecords(event, true);
        publishClosed(event);
    }

    /**
     * 事件闭环/作废后自动回写关联的值班信息记录，避免记录长期挂在「处理中」无法进入交接与归档。
     *
     * @param event  事件
     * @param closed true=闭环，false=作废
     */
    private void syncDutyRecords(PlanEvent event, boolean closed) {
        List<DutyRecord> records = dutyRecordMapper.selectList(new LambdaQueryWrapper<DutyRecord>()
                .eq(DutyRecord::getEventId, event.getEventId())
                .notIn(DutyRecord::getRecordStatus, List.of("COMPLETED", "ARCHIVED")));
        if (records.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        String remark = "关联应急事件已" + (closed ? "闭环" : "作废") + "，自动同步办结";
        for (DutyRecord record : records) {
            dutyRecordMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<DutyRecord>()
                    .eq(DutyRecord::getRecordId, record.getRecordId())
                    .set(DutyRecord::getRecordStatus, "COMPLETED")
                    .set(DutyRecord::getCompletedAt, now)
                    .set(DutyRecord::getUpdateTime, now));
            com.jtzn.emergency.duty.entity.DutyRecordLog log =
                    new com.jtzn.emergency.duty.entity.DutyRecordLog();
            log.setRecordId(record.getRecordId());
            log.setAction(closed ? "事件闭环同步办结" : "事件作废同步办结");
            log.setOperatorId(support.userId());
            log.setOperatorName(support.userName());
            log.setRemark(remark);
            log.setCreateTime(now);
            dutyRecordLogMapper.insert(log);
        }
    }

    public List<PlanEventLog> timeline(Long eventId) {
        requireReadable(eventId);
        return logMapper.selectList(new LambdaQueryWrapper<PlanEventLog>()
                .eq(PlanEventLog::getEventId, eventId)
                .orderByAsc(PlanEventLog::getLogTime)
                .orderByAsc(PlanEventLog::getLogId));
    }

    public List<PlanReview> reviews(Long eventId) {
        requireReadable(eventId);
        return reviewMapper.selectList(new LambdaQueryWrapper<PlanReview>()
                .eq(PlanReview::getEventId, eventId)
                .orderByDesc(PlanReview::getReviewId));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long addReview(PlanReviewRequest request) {
        support.assertLocalWrite();
        if (request.getEventId() == null || !StringUtils.hasText(request.getExpertName())
                || !StringUtils.hasText(request.getOpinion())) {
            throw new ServiceException("请填写专家姓名与评价意见");
        }
        PlanEvent event = requireLocal(request.getEventId());
        if ("CANCELED".equals(event.getStatus())) {
            throw new ServiceException("已作废事件不能提交专家评价");
        }
        if (request.getScore() != null && (request.getScore().compareTo(java.math.BigDecimal.ZERO) < 0
                || request.getScore().compareTo(new java.math.BigDecimal("100")) > 0)) {
            throw new ServiceException("评分需在 0—100 之间");
        }
        PlanReview review = new PlanReview();
        review.setOrgId(event.getOrgId());
        review.setEventId(event.getEventId());
        PlanDisposal disposal = disposalByEvent(event.getEventId());
        review.setDisposalId(disposal == null ? null : disposal.getDisposalId());
        review.setExpertId(resolveExpertId(event.getOrgId(), request.getExpertId()));
        review.setExpertName(request.getExpertName());
        review.setExpertField(request.getExpertField());
        review.setScore(request.getScore());
        review.setOpinion(request.getOpinion());
        review.setReviewDate(request.getReviewDate() == null ? LocalDate.now(BUSINESS_ZONE) : request.getReviewDate());
        reviewMapper.insert(review);
        addLog(event, "REVIEW", "专家评价",
                request.getExpertName() + " 评价 " + (request.getScore() == null ? "" : request.getScore() + " 分：")
                        + request.getOpinion(), request.getExpertName());
        return review.getReviewId();
    }

    /**
     * 区域与坐标收口：经纬度必须成对且在有效范围内；命中标准区域时兜底区域名与路线。
     *
     * @param event 事件
     */
    private void applyRegionAndCoordinate(PlanEvent event) {
        BigDecimal lng = event.getLongitude();
        BigDecimal lat = event.getLatitude();
        if ((lng == null) != (lat == null)) {
            throw new ServiceException("经纬度须成对填写");
        }
        if (lng != null && (lng.abs().compareTo(BigDecimal.valueOf(180)) > 0
                || lat.abs().compareTo(BigDecimal.valueOf(90)) > 0)) {
            throw new ServiceException("经纬度超出有效范围");
        }
        if (event.getRegionId() == null) {
            return;
        }
        var region = visualRegionMapper.selectById(event.getRegionId());
        if (region == null || !visibleRegion(region)) {
            throw new ServiceException("所选标准区域不存在或无权使用");
        }
        if (!StringUtils.hasText(event.getRegion())) {
            event.setRegion(region.getRegionName());
        }
        if (!StringUtils.hasText(event.getRoad())) {
            event.setRoad(region.getRoad());
        }
    }

    /** 标准区域可见性：全省通用、本机构或当前可读下级机构 */
    private boolean visibleRegion(com.jtzn.emergency.visualization.entity.VisualRegion region) {
        if (region.getOrgId() == null || Objects.equals(region.getOrgId(), 0L)) {
            return true;
        }
        return support.readableOrgIds().contains(region.getOrgId());
    }

    /**
     * 校验专家库关联：有值时必须是本机构存在的专家，手工录入姓名时返回 null。
     *
     * @param orgId    事件归属机构
     * @param expertId 专家库ID
     * @return 可持久化的专家库ID
     */
    private Long resolveExpertId(Long orgId, Long expertId) {
        if (expertId == null) {
            return null;
        }
        var expert = expertMapper.selectById(expertId);
        if (expert == null || !Objects.equals(expert.getOrgId(), orgId)) {
            throw new ServiceException("所选专家不在本机构专家库中");
        }
        return expertId;
    }

    /**
     * 事件闭环后沉淀为历史案例（按 sourceEventId 防重，并自动带入处置结果摘要、伤亡损失与实际时长）。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long toCase(Long eventId) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if (!"CLOSED".equals(event.getStatus())) {
            throw new ServiceException("仅已闭环事件可以沉淀为历史案例");
        }
        long existingCount = caseMapper.selectCount(new LambdaQueryWrapper<PlanCase>()
                .eq(PlanCase::getOrgId, event.getOrgId())
                .eq(PlanCase::getSourceEventId, eventId));
        if (existingCount > 0) {
            throw new ServiceException("该事件已沉淀为历史案例，请勿重复沉淀");
        }
        PlanDisposal disposal = disposalByEvent(eventId);
        EventOutcome outcome = outcomeByEvent(eventId);
        List<Map<String, Object>> nodeRows = disposal == null ? List.of()
                : support.parseMapList(disposal.getNodesJson());
        List<Map<String, Object>> resources = disposal == null ? List.of()
                : support.parseMapList(disposal.getResourcesJson());
        List<PlanReview> reviews = reviews(eventId);
        PlanCase planCase = new PlanCase();
        planCase.setOrgId(event.getOrgId());
        planCase.setSourceEventId(eventId);
        planCase.setTitle(event.getTitle());
        planCase.setEventType(event.getCategory());
        planCase.setLevel(event.getLevel());
        planCase.setCaseDate(event.getOccurredAt() == null ? LocalDate.now(BUSINESS_ZONE) : event.getOccurredAt().toLocalDate());
        planCase.setLocation(event.getLocation());
        planCase.setPlanId(event.getLinkedPlanId());
        LocalDateTime endTime = outcome != null && outcome.getClosedAt() != null
                ? outcome.getClosedAt() : event.getClosedAt();
        planCase.setDuration(endTime == null || event.getOccurredAt() == null ? "—"
                : duration(event.getOccurredAt(), endTime));
        planCase.setSummary(truncate(buildCaseSummary(event, outcome), 2000));
        planCase.setResources(truncate(resources.stream().map(item -> safe(item.get("name")) + " "
                + safe(item.get("qty")) + safe(item.get("unit")))
                .reduce((a, b) -> a + "、" + b).orElse("—"), 500));
        String evaluationText = !reviews.isEmpty() ? reviews.get(0).getOpinion()
                : (outcome != null && StringUtils.hasText(outcome.getCauseInvestigated())
                ? "认定原因：" + outcome.getCauseInvestigated()
                : (outcome != null && StringUtils.hasText(outcome.getCauseJudged())
                ? "初判原因：" + outcome.getCauseJudged() : "待补充复盘结论"));
        planCase.setEvaluation(truncate(evaluationText, 2000));
        planCase.setKeywords(event.getKeywords());
        // 直接基于处置节点行构造步骤，保留实战登记的更新时间、执行反馈与执行状态差异
        List<PlanCaseStep> steps = new ArrayList<>();
        int index = 1;
        for (Map<String, Object> row : nodeRows) {
            PlanCaseStep step = new PlanCaseStep();
            step.setNo(index);
            step.setName(safe(row.get("name")));
            String updatedAt = safe(row.get("updatedAt")).strip();
            step.setTime(!updatedAt.isEmpty() ? extractTimeText(updatedAt)
                    : (event.getPushedAt() == null ? "" : event.getPushedAt().format(TIME)));
            step.setAction(safe(row.get("standard")));
            String feedback = safe(row.get("feedback")).strip();
            String output = safe(row.get("output")).strip();
            if (!feedback.isEmpty()) {
                step.setEffect(truncate(output.isEmpty() ? feedback : output + "；反馈：" + feedback, 500));
            } else {
                step.setEffect(output);
            }
            step.setDiff(switch (safe(row.get("execStatus")).strip()) {
                case "ABNORMAL" -> "执行异常";
                case "PENDING" -> "未执行";
                case "IN_PROGRESS" -> "执行中";
                case "DONE" -> "已完成";
                default -> "一致";
            });
            steps.add(step);
            index++;
        }
        planCase.setStepsJson(support.toJson(steps));
        caseMapper.insert(planCase);
        addLog(event, "TO_CASE", "沉淀历史案例", "已生成案例：" + event.getTitle(), support.userName());
        return planCase.getCaseId();
    }

    /**
     * 已闭环事件处置过程沉淀为预案模板草稿（按 sourceEventId 防重）。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long toTemplate(Long eventId) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if (!"CLOSED".equals(event.getStatus())) {
            throw new ServiceException("仅已闭环事件可以沉淀为预案模板");
        }
        long existingCount = templateMapper.selectCount(new LambdaQueryWrapper<PlanTemplate>()
                .eq(PlanTemplate::getOrgId, event.getOrgId())
                .eq(PlanTemplate::getSourceEventId, eventId));
        if (existingCount > 0) {
            throw new ServiceException("该事件已沉淀为预案模板，请勿重复沉淀");
        }
        PlanDisposal disposal = disposalByEvent(eventId);
        if (disposal == null) {
            throw new ServiceException("事件尚无处置方案，不能生成模板");
        }
        List<PlanNode> templateNodes = toNodes(support.parseMapList(disposal.getNodesJson()));
        if (templateNodes.isEmpty()) {
            throw new ServiceException("当前处置方案缺少流程节点，无法沉淀为预案模板");
        }
        List<Map<String, Object>> resources = support.parseMapList(disposal.getResourcesJson());
        List<Map<String, Object>> staff = support.parseMapList(disposal.getStaffJson());
        PlanTemplate template = new PlanTemplate();
        template.setSourceEventId(eventId);
        template.setTemplateName(truncate(event.getTitle(), 192) + "处置模板");
        template.setCategory("现场处置方案");
        template.setEventType(event.getCategory());
        template.setLevels(event.getLevel());
        template.setImpacts(event.getImpactDegree());
        template.setImpactScope(StringUtils.hasText(event.getImpactScope()) ? event.getImpactScope() : "点位级");
        template.setRoads(event.getRoad());
        template.setDirection(event.getDirection());
        template.setRegion(event.getRegion());
        template.setKeywords(event.getKeywords());
        template.setDescription("由事件 " + event.getEventNo() + " 处置过程沉淀生成");
        template.setNodes(templateNodes);
        template.setTasks(toTasks(support.parseMapList(disposal.getTasksJson())));
        List<PlanResourceRef> refs = new ArrayList<>();
        for (Map<String, Object> row : resources) {
            PlanResourceRef ref = new PlanResourceRef();
            ref.setMaterialId(parseLong(row.get("materialId")));
            ref.setName(safe(row.get("name")));
            ref.setQty(row.get("qty") == null ? null : parseDecimal(row.get("qty")));
            ref.setUnit(safe(row.get("unit")));
            ref.setNote(safe(row.get("note")));
            refs.add(ref);
        }
        template.setResources(refs);
        Map<String, PlanStaffRule> rules = new LinkedHashMap<>();
        for (Map<String, Object> row : staff) {
            String role = safe(row.get("role"));
            String post = safe(row.get("post"));
            // 角色为空时按岗位区分，避免不同岗位的空角色人员被合并成一条
            String key = (StringUtils.hasText(role) ? role
                    : (StringUtils.hasText(post) ? post : "处置人员")) + "|" + post;
            PlanStaffRule rule = rules.computeIfAbsent(key, ignored -> {
                PlanStaffRule created = new PlanStaffRule();
                created.setRole(StringUtils.hasText(role) ? role : (StringUtils.hasText(post) ? post : "处置人员"));
                created.setCount(0);
                created.setPost(post);
                created.setNote("事件处置沉淀");
                return created;
            });
            rule.setCount(rule.getCount() + 1);
        }
        template.setStaff(new ArrayList<>(rules.values()));
        template.setDataSource("MANUAL");
        Long id = templateService.save(template);
        addLog(event, "TO_TEMPLATE", "沉淀预案模板", "已生成模板：" + template.getTemplateName(), support.userName());
        return id;
    }

    /**
     * 登记处置方案单个流程节点或处置任务的执行反馈，并写入事件时间线。
     */
    @Transactional(rollbackFor = Exception.class)
    public void recordExecutionFeedback(Long eventId, String targetType, Integer no,
                                        String execStatus, String feedback) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if (!"PUSHED".equals(event.getStatus()) && !"HANDLING".equals(event.getStatus())) {
            throw new ServiceException("仅已推送或处置中的事件允许登记执行反馈");
        }
        PlanDisposal disposal = disposalByEvent(eventId);
        if (disposal == null) {
            throw new ServiceException("请先生成处置方案");
        }
        String type = targetType == null ? "" : targetType.strip().toUpperCase();
        if (!"NODE".equals(type) && !"TASK".equals(type)) {
            throw new ServiceException("反馈对象类型仅支持 NODE 或 TASK");
        }
        if (no == null || no <= 0) {
            throw new ServiceException("请指定有效的序号");
        }
        String status = execStatus == null ? "" : execStatus.strip().toUpperCase();
        if (!VALID_EXEC_STATUS.contains(status)) {
            throw new ServiceException("执行状态仅支持 PENDING/IN_PROGRESS/DONE/ABNORMAL");
        }
        String cleanFeedback = feedback == null ? "" : feedback.strip();
        if (cleanFeedback.length() > 500) {
            throw new ServiceException("执行反馈说明不能超过 500 字");
        }
        boolean isNode = "NODE".equals(type);
        List<Map<String, Object>> items = support.parseMapList(isNode ? disposal.getNodesJson() : disposal.getTasksJson());
        Map<String, Object> target = null;
        for (Map<String, Object> item : items) {
            Integer itemNo = parseInt(item.get("no"));
            if (Objects.equals(itemNo, no)) {
                target = item;
                break;
            }
        }
        if (target == null) {
            throw new ServiceException("未找到序号为 " + no + " 的" + (isNode ? "流程节点" : "处置任务"));
        }
        String nowStr = DATE_TIME_FMT.format(LocalDateTime.now(BUSINESS_ZONE));
        String operator = support.userName();
        target.put("execStatus", status);
        target.put("feedback", cleanFeedback);
        target.put("updatedAt", nowStr);
        target.put("updatedBy", operator);
        if (isNode) {
            disposal.setNodesJson(support.toJson(items));
        } else {
            disposal.setTasksJson(support.toJson(items));
        }
        disposalMapper.updateById(disposal);
        String itemName = safe(target.get(isNode ? "name" : "task"));
        String title = isNode ? "流程节点执行反馈" : "处置任务执行反馈";
        String content = "#" + no + " " + itemName + " [" + execStatusLabel(status) + "]"
                + (cleanFeedback.isEmpty() ? "" : "：" + cleanFeedback);
        if (content.length() > 500) {
            content = content.substring(0, 497) + "...";
        }
        addLog(event, "EXEC_FEEDBACK", title, content, operator);
    }

    /**
     * 预案流程与历史案例逐节点真实比对（节点名称与顺序比对，并对已删除历史预案容错）。
     */
    public Map<String, Object> compare(Long eventId, Long caseId) {
        PlanEvent event = requireReadable(eventId);
        PlanDoc plan = event.getLinkedPlanId() == null ? null : planDocService.findDetailOrNull(event.getLinkedPlanId());
        PlanDisposal disposal = disposalByEvent(eventId);
        List<PlanNode> nodes = plan != null && plan.getNodes() != null ? plan.getNodes()
                : disposal == null ? List.of() : toNodes(support.parseMapList(disposal.getNodesJson()));
        Set<Long> readable = support.readableOrgIds();
        List<PlanCase> cases = caseMapper.selectList(new LambdaQueryWrapper<PlanCase>()
                .eq(PlanCase::getEventType, event.getCategory())
                .in(PlanCase::getOrgId, readable)
                .orderByDesc(PlanCase::getCaseDate));
        PlanCase planCase = null;
        if (caseId != null) {
            planCase = cases.stream().filter(item -> Objects.equals(item.getCaseId(), caseId)).findFirst()
                    .orElseGet(() -> {
                        PlanCase found = caseMapper.selectById(caseId);
                        if (found != null && !readable.contains(found.getOrgId())) {
                            throw new ServiceException("案例不存在或无权查看");
                        }
                        return found;
                    });
        } else if (!cases.isEmpty()) {
            planCase = cases.get(0);
        }
        List<PlanCaseStep> steps = planCase == null ? List.of()
                : support.parseList(planCase.getStepsJson(), PlanCaseStep.class);
        List<Map<String, Object>> rows = buildCompareRows(nodes, steps);
        if (planCase != null) {
            planCase.setSteps(steps);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("event", event);
        result.put("plan", plan);
        result.put("cases", cases);
        result.put("case", planCase);
        result.put("rows", rows);
        result.put("resourceCompare", buildResourceCompare(plan, planCase));
        result.put("effectivenessCompare", buildEffectivenessCompare(plan, nodes, planCase));
        return result;
    }

    /**
     * 预案与历史案例独立比对（不依赖突发事件）：含流程节点差异、资源调配与措施有效性对比。
     */
    public Map<String, Object> compareDirect(Long planId, Long caseId) {
        if (planId == null || caseId == null) {
            throw new ServiceException("请同时选择应急预案与历史案例");
        }
        Set<Long> readable = support.readableOrgIds();
        PlanDoc plan = planDocService.findDetailOrNull(planId);
        if (plan == null || !readable.contains(plan.getOrgId())) {
            throw new ServiceException("预案不存在或无权查看");
        }
        PlanCase planCase = caseMapper.selectById(caseId);
        if (planCase == null || !readable.contains(planCase.getOrgId())) {
            throw new ServiceException("案例不存在或无权查看");
        }
        List<PlanNode> nodes = plan.getNodes() == null ? List.of() : plan.getNodes();
        List<PlanCaseStep> steps = support.parseList(planCase.getStepsJson(), PlanCaseStep.class);
        planCase.setSteps(steps);
        planCase.setOrgName(support.orgName(planCase.getOrgId()));
        List<Map<String, Object>> rows = buildCompareRows(nodes, steps);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("plan", plan);
        result.put("planCase", planCase);
        result.put("rows", rows);
        result.put("resourceCompare", buildResourceCompare(plan, planCase));
        result.put("effectivenessCompare", buildEffectivenessCompare(plan, nodes, planCase));
        return result;
    }

    /**
     * 导出预案与案例独立比对 CSV（UTF-8 带 BOM）。
     */
    @SuppressWarnings("unchecked")
    public String exportCompareDirect(Long planId, Long caseId) {
        Map<String, Object> data = compareDirect(planId, caseId);
        PlanDoc plan = (PlanDoc) data.get("plan");
        PlanCase planCase = (PlanCase) data.get("planCase");
        List<Map<String, Object>> rows = (List<Map<String, Object>>) data.get("rows");
        Map<String, Object> resourceCompare = (Map<String, Object>) data.get("resourceCompare");
        Map<String, Object> effectivenessCompare = (Map<String, Object>) data.get("effectivenessCompare");
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("比对项", "预案信息", "案例信息");
            csv.writeLine("名称", com.jtzn.emergency.common.export.CsvExportUtils.safe(plan.getPlanName()),
                    com.jtzn.emergency.common.export.CsvExportUtils.safe(planCase.getTitle()));
            csv.writeLine("事件类别", com.jtzn.emergency.common.export.CsvExportUtils.safe(plan.getEventType()),
                    com.jtzn.emergency.common.export.CsvExportUtils.safe(planCase.getEventType()));
            csv.writeLine("适用级别/事件级别", com.jtzn.emergency.common.export.CsvExportUtils.safe(plan.getLevels()),
                    com.jtzn.emergency.common.export.CsvExportUtils.safe(planCase.getLevel()));
            csv.writeLine("");
            csv.writeLine("序号", "预案流程节点", "预案责任岗位", "案例处置步骤", "案例时间", "案例处置动作", "差异结论");
            for (Map<String, Object> row : rows) {
                csv.writeLine(String.valueOf(row.get("no")),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("planName")),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("planOwner")),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("caseName")),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("caseTime")),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("caseAction")),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("diff")));
            }
            csv.writeLine("");
            csv.writeLine("维度", "预案配置", "案例实际");
            csv.writeLine("资源与人员调配",
                    com.jtzn.emergency.common.export.CsvExportUtils.safe(resourceCompare.get("planResources"))
                            + "；联动人员："
                            + com.jtzn.emergency.common.export.CsvExportUtils.safe(resourceCompare.get("planStaff")),
                    com.jtzn.emergency.common.export.CsvExportUtils.safe(resourceCompare.get("caseResources")));
            csv.writeLine("执行标准与时长", com.jtzn.emergency.common.export.CsvExportUtils.safe(effectivenessCompare.get("planStandards")),
                    com.jtzn.emergency.common.export.CsvExportUtils.safe(effectivenessCompare.get("caseDuration")));
            csv.writeLine("处置总结与评价", "—",
                    com.jtzn.emergency.common.export.CsvExportUtils.safe(effectivenessCompare.get("caseSummary"))
                            + " / " + com.jtzn.emergency.common.export.CsvExportUtils.safe(effectivenessCompare.get("caseEvaluation")));
        }
        return "\uFEFF" + output;
    }

    private List<Map<String, Object>> buildCompareRows(List<PlanNode> nodes, List<PlanCaseStep> steps) {
        List<Map<String, Object>> rows = new ArrayList<>();
        int total = Math.max(nodes.size(), steps.size());
        for (int i = 0; i < total; i++) {
            PlanNode node = i < nodes.size() ? nodes.get(i) : null;
            PlanCaseStep step = i < steps.size() ? steps.get(i) : null;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("no", i + 1);
            row.put("planName", node == null ? "—" : node.getName());
            row.put("planOwner", node == null ? "—" : node.getOwner());
            row.put("caseName", step == null ? "—" : step.getName());
            row.put("caseTime", step == null ? "—" : step.getTime());
            row.put("caseAction", step == null ? "—" : step.getAction());
            row.put("diff", computeNodeDiff(node, step, nodes, steps, i));
            rows.add(row);
        }
        return rows;
    }

    private Map<String, Object> buildResourceCompare(PlanDoc plan, PlanCase planCase) {
        String planResources = "未配置联动物资";
        String planStaff = "未配置联动人员规则";
        if (plan != null) {
            if (plan.getResources() != null && !plan.getResources().isEmpty()) {
                planResources = plan.getResources().stream()
                        .map(r -> safe(r.getName())
                                + (r.getQty() == null ? "" : " " + r.getQty().stripTrailingZeros().toPlainString())
                                + safe(r.getUnit()))
                        .filter(StringUtils::hasText)
                        .collect(java.util.stream.Collectors.joining("；"));
            }
            if (plan.getStaff() != null && !plan.getStaff().isEmpty()) {
                planStaff = plan.getStaff().stream()
                        .map(s -> safe(s.getRole())
                                + (s.getCount() == null ? "" : " " + s.getCount() + "人")
                                + (StringUtils.hasText(s.getPost()) ? "(" + s.getPost() + ")" : ""))
                        .filter(StringUtils::hasText)
                        .collect(java.util.stream.Collectors.joining("；"));
            }
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("planResources", planResources);
        map.put("planStaff", planStaff);
        map.put("caseResources", planCase != null && StringUtils.hasText(planCase.getResources())
                ? planCase.getResources() : "未记录实际资源调配");
        return map;
    }

    private Map<String, Object> buildEffectivenessCompare(PlanDoc plan, List<PlanNode> nodes, PlanCase planCase) {
        String planStandards = "未配置执行标准";
        if (nodes != null && !nodes.isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (PlanNode node : nodes) {
                StringBuilder sb = new StringBuilder(safe(node.getName()));
                if (StringUtils.hasText(node.getDuration())) {
                    sb.append("[").append(node.getDuration().strip()).append("]");
                }
                if (StringUtils.hasText(node.getStandard())) {
                    sb.append("：").append(node.getStandard().strip());
                }
                if (!sb.isEmpty()) {
                    parts.add(sb.toString());
                }
            }
            if (!parts.isEmpty()) {
                planStandards = String.join("；", parts);
            }
        } else if (plan != null && StringUtils.hasText(plan.getDescription())) {
            planStandards = plan.getDescription().strip();
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("planStandards", planStandards);
        map.put("caseDuration", planCase != null && StringUtils.hasText(planCase.getDuration())
                ? planCase.getDuration() : "未记录");
        map.put("caseSummary", planCase != null && StringUtils.hasText(planCase.getSummary())
                ? planCase.getSummary() : "未记录");
        map.put("caseEvaluation", planCase != null && StringUtils.hasText(planCase.getEvaluation())
                ? planCase.getEvaluation() : "未记录");
        return map;
    }

    private Integer parseInt(Object value) {
        if (value instanceof Number n) {
            return n.intValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Integer.parseInt(value.toString().strip());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String execStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "IN_PROGRESS" -> "执行中";
            case "DONE" -> "已完成";
            case "ABNORMAL" -> "异常";
            default -> "待执行";
        };
    }

    private String computeNodeDiff(PlanNode node, PlanCaseStep step,
                                   List<PlanNode> nodes, List<PlanCaseStep> steps, int index) {
        if (node != null && step == null) {
            return "缺失";
        }
        if (node == null && step != null) {
            return "新增";
        }
        if (node == null) {
            return "一致";
        }
        if (sameNodeName(node.getName(), step.getName())) {
            return "一致";
        }
        boolean stepAppearsElsewhere = false;
        for (int j = 0; j < nodes.size(); j++) {
            if (j != index && sameNodeName(nodes.get(j).getName(), step.getName())) {
                stepAppearsElsewhere = true;
                break;
            }
        }
        boolean nodeAppearsElsewhere = false;
        for (int j = 0; j < steps.size(); j++) {
            if (j != index && sameNodeName(node.getName(), steps.get(j).getName())) {
                nodeAppearsElsewhere = true;
                break;
            }
        }
        if (stepAppearsElsewhere || nodeAppearsElsewhere) {
            return "顺序偏移";
        }
        return "节点调整";
    }

    private boolean sameNodeName(String a, String b) {
        String na = a == null ? "" : a.strip();
        String nb = b == null ? "" : b.strip();
        if (na.isEmpty() || nb.isEmpty()) {
            return false;
        }
        return na.equals(nb) || na.contains(nb) || nb.contains(na);
    }

    private String buildCaseSummary(PlanEvent event, EventOutcome outcome) {
        StringBuilder sb = new StringBuilder();
        if (outcome != null && StringUtils.hasText(outcome.getDisposalSummary())) {
            sb.append(outcome.getDisposalSummary().strip());
        } else if (StringUtils.hasText(event.getDescription())) {
            sb.append(event.getDescription().strip());
        }
        if (outcome != null) {
            List<String> metrics = new ArrayList<>();
            int deaths = outcome.getDeathCount() == null ? 0 : outcome.getDeathCount();
            int injuries = outcome.getInjuryCount() == null ? 0 : outcome.getInjuryCount();
            metrics.add("死亡 " + deaths + " 人、受伤 " + injuries + " 人");
            if (outcome.getDirectLoss() != null) {
                metrics.add("直接损失 " + outcome.getDirectLoss().stripTrailingZeros().toPlainString() + " 万元");
            }
            if (outcome.getCongestionKm() != null) {
                metrics.add("拥堵 " + outcome.getCongestionKm().stripTrailingZeros().toPlainString() + " 公里");
            }
            if (!metrics.isEmpty()) {
                if (!sb.isEmpty()) {
                    sb.append("；");
                }
                sb.append("处置结果：").append(String.join("，", metrics));
            }
        }
        String text = sb.toString();
        return text.length() > 1000 ? text.substring(0, 1000) : text;
    }

    private PlanEvent requireReadable(Long id) {
        PlanEvent event = require(id);
        if (!support.readableOrgIds().contains(event.getOrgId())) {
            throw new ServiceException("事件不存在或无权查看");
        }
        return event;
    }

    /**
     * 机构协同联动参考：按事件类别/类型匹配已启用的应急机构协同台账，
     * 命中项排在最前，供处置方案页展示「协同联动参考」卡片。
     *
     * @param eventId 事件ID
     * @return 协同关系列表
     */
    public List<Map<String, Object>> synergyLinks(Long eventId) {
        PlanEvent event = requireReadable(eventId);
        List<Long> orgIds = new ArrayList<>(support.readableOrgIds());
        if (!orgIds.contains(event.getOrgId())) {
            orgIds.add(event.getOrgId());
        }
        List<EmergencyOrgLink> links = orgLinkMapper.selectList(new LambdaQueryWrapper<EmergencyOrgLink>()
                .in(EmergencyOrgLink::getOrgId, orgIds)
                .eq(EmergencyOrgLink::getEnabled, 1)
                .orderByAsc(EmergencyOrgLink::getLinkId));
        List<Long> relatedOrgIds = links.stream()
                .flatMap(link -> java.util.stream.Stream.of(link.getFromOrgId(), link.getToOrgId()))
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, String> orgNames = new LinkedHashMap<>();
        if (!relatedOrgIds.isEmpty()) {
            orgMapper.selectList(new LambdaQueryWrapper<com.jtzn.emergency.system.entity.SysOrg>()
                            .in(com.jtzn.emergency.system.entity.SysOrg::getOrgId, relatedOrgIds))
                    .forEach(org -> orgNames.put(org.getOrgId(), org.getOrgName()));
        }
        String category = event.getCategory() == null ? "" : event.getCategory();
        String eventType = event.getEventType() == null ? "" : event.getEventType();
        List<Map<String, Object>> matched = new ArrayList<>();
        List<Map<String, Object>> others = new ArrayList<>();
        for (EmergencyOrgLink link : links) {
            String condition = link.getTriggerCondition() == null ? "" : link.getTriggerCondition();
            boolean hit = (!category.isEmpty() && condition.contains(category))
                    || (!eventType.isEmpty() && condition.contains(eventType));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("linkId", link.getLinkId());
            row.put("linkName", link.getLinkName());
            row.put("fromOrgId", link.getFromOrgId());
            row.put("fromOrgName", orgNames.getOrDefault(link.getFromOrgId(), "—"));
            row.put("toOrgId", link.getToOrgId());
            row.put("toOrgName", orgNames.getOrDefault(link.getToOrgId(), "—"));
            row.put("triggerCondition", link.getTriggerCondition());
            row.put("actionDesc", link.getActionDesc());
            row.put("matched", hit);
            if (hit) {
                matched.add(row);
            } else {
                others.add(row);
            }
        }
        List<Map<String, Object>> result = new ArrayList<>(matched);
        result.addAll(others);
        return result;
    }

    public String exportTrace(Long eventId) {
        Map<String, Object> detail = detail(eventId);
        PlanEvent event = (PlanEvent) detail.get("event");
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("事件编号", com.jtzn.emergency.common.export.CsvExportUtils.safe(event.getEventNo()),
                    "事件标题", com.jtzn.emergency.common.export.CsvExportUtils.safe(event.getTitle()),
                    "状态", eventStatusLabel(event.getStatus()));
            csv.writeLine("时间", "节点", "说明", "操作人");
            List<PlanEventLog> logs = timeline(eventId);
            for (PlanEventLog log : logs) {
                csv.writeLine(log.getLogTime() == null ? "" : log.getLogTime().toString(),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(log.getTitle()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(log.getContent()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(log.getOperator()));
            }
            PlanDisposal disposal = disposalByEvent(eventId);
            if (disposal != null) {
                csv.writeLine("");
                csv.writeLine("流程节点", "责任岗位", "时限", "执行状态", "执行反馈", "反馈人/时间", "输出", "标准");
                for (Map<String, Object> row : support.parseMapList(disposal.getNodesJson())) {
                    csv.writeLine(com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("name")),
                            com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("owner")),
                            com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("duration")),
                            execStatusLabel(safe(row.get("execStatus"))),
                            com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("feedback")),
                            com.jtzn.emergency.common.export.CsvExportUtils.safe(feedbackStamp(row)),
                            com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("output")),
                            com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("standard")));
                }
                csv.writeLine("");
                csv.writeLine("任务", "责任单位", "时限", "执行状态", "执行反馈", "反馈人/时间", "标准");
                for (Map<String, Object> row : support.parseMapList(disposal.getTasksJson())) {
                    csv.writeLine(com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("task")),
                            com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("owner")),
                            com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("due")),
                            execStatusLabel(safe(row.get("execStatus"))),
                            com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("feedback")),
                            com.jtzn.emergency.common.export.CsvExportUtils.safe(feedbackStamp(row)),
                            com.jtzn.emergency.common.export.CsvExportUtils.safe(row.get("standard")));
                }
            }
            csv.writeLine("");
            csv.writeLine("专家", "领域", "评分", "日期", "评价意见");
            for (PlanReview review : reviews(eventId)) {
                csv.writeLine(com.jtzn.emergency.common.export.CsvExportUtils.safe(review.getExpertName()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(review.getExpertField()),
                        review.getScore() == null ? "" : review.getScore().toString(),
                        review.getReviewDate() == null ? "" : review.getReviewDate().toString(),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(review.getOpinion()));
            }
        }
        // 前置 BOM，Windows Excel 直接打开中文不乱码
        return "\uFEFF" + output;
    }

    public Map<String, Object> stats() {
        List<PlanEvent> list = eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                .in(PlanEvent::getOrgId, support.readableOrgIds()));
        List<PlanEvent> active = list.stream().filter(item -> !"CANCELED".equals(item.getStatus())).toList();
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", active.size());
        stats.put("pending", active.stream().filter(item -> "PENDING".equals(item.getStatus())).count());
        stats.put("generated", active.stream().filter(item -> "GENERATED".equals(item.getStatus())).count());
        stats.put("pushed", active.stream().filter(item -> "PUSHED".equals(item.getStatus())
                || "HANDLING".equals(item.getStatus())).count());
        stats.put("closed", active.stream().filter(item -> "CLOSED".equals(item.getStatus())).count());
        stats.put("canceled", list.size() - active.size());
        return stats;
    }

    private List<Map<String, Object>> matchResources(Long orgId, List<PlanResourceRef> refs) {
        List<ResourceMaterial> materials = materialMapper.selectList(new LambdaQueryWrapper<ResourceMaterial>()
                .eq(ResourceMaterial::getOrgId, orgId)
                .eq(ResourceMaterial::getStatus, 1));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (refs == null) {
            return rows;
        }
        // P-11：可用量 = 库存 - 本机构在途待审出库占用，同物资多行共享并递减
        Map<Long, BigDecimal> pendingOut = new HashMap<>();
        moveMapper.selectList(new LambdaQueryWrapper<ResourceStockMove>()
                        .eq(ResourceStockMove::getOrgId, orgId)
                        .eq(ResourceStockMove::getMoveType, "OUT")
                        .eq(ResourceStockMove::getStatus, "PENDING")
                        .isNotNull(ResourceStockMove::getMaterialId))
                .forEach(move -> pendingOut.merge(move.getMaterialId(),
                        move.getQuantity() == null ? BigDecimal.ZERO : move.getQuantity(), BigDecimal::add));
        Map<Long, BigDecimal> remainingStock = new LinkedHashMap<>();
        for (ResourceMaterial item : materials) {
            BigDecimal stock = item.getQuantity() == null ? BigDecimal.ZERO : item.getQuantity();
            BigDecimal occupied = pendingOut.getOrDefault(item.getMaterialId(), BigDecimal.ZERO);
            remainingStock.put(item.getMaterialId(), stock.subtract(occupied).max(BigDecimal.ZERO));
        }
        for (PlanResourceRef ref : refs) {
            ResourceMaterial matched = ref.getMaterialId() == null ? null
                    : materials.stream()
                    .filter(item -> ref.getMaterialId().equals(item.getMaterialId()))
                    .findFirst().orElse(null);
            if (matched == null && StringUtils.hasText(ref.getName())) {
                matched = materials.stream()
                        .filter(item -> contains(item.getMaterialName(), ref.getName()))
                        .findFirst().orElse(null);
            }
            if (matched == null && StringUtils.hasText(ref.getName())) {
                matched = materials.stream()
                        .filter(item -> contains(ref.getName(), item.getMaterialName()))
                        .findFirst().orElse(null);
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("materialId", matched == null ? ref.getMaterialId() : matched.getMaterialId());
            // 需求行未写名称时用匹配到的台账物资名兜底，避免方案页出现空白物资
            row.put("name", StringUtils.hasText(ref.getName()) ? ref.getName()
                    : (matched == null ? "" : matched.getMaterialName()));
            row.put("qty", ref.getQty());
            row.put("unit", StringUtils.hasText(ref.getUnit()) ? ref.getUnit() : (matched == null ? "" : matched.getUnit()));
            row.put("note", ref.getNote());
            BigDecimal need = ref.getQty() == null ? BigDecimal.ZERO : ref.getQty();
            BigDecimal available = matched == null ? BigDecimal.ZERO
                    : remainingStock.getOrDefault(matched.getMaterialId(), BigDecimal.ZERO);
            row.put("stock", available);
            row.put("gap", available.compareTo(need) >= 0 ? BigDecimal.ZERO : need.subtract(available));
            row.put("status", available.compareTo(need) >= 0 ? "可满足" : "缺口");
            if (matched != null) {
                remainingStock.put(matched.getMaterialId(), available.subtract(need).max(BigDecimal.ZERO));
            }
            rows.add(row);
        }
        return rows;
    }

    private List<Map<String, Object>> matchStaff(Long orgId, List<PlanStaffRule> rules,
                                                 String eventType, String category) {
        List<RescueStaff> pool = resourceLedgerService.availableStaffForOrg(orgId);
        // 必备资质按细类与标准大类取并集，避免只按 eventType 过滤时漏掉按大类配置的资质
        Set<Long> expired = new java.util.HashSet<>(resourceLedgerService.expiredRequiredCertStaffIds(orgId, eventType));
        if (StringUtils.hasText(category)) {
            expired.addAll(resourceLedgerService.expiredRequiredCertStaffIds(orgId, category));
        }
        if (!expired.isEmpty()) {
            pool = pool.stream().filter(staff -> !expired.contains(staff.getStaffId())).toList();
        }
        Map<Long, RescueStaff> availableMap = pool.stream()
                .collect(java.util.stream.Collectors.toMap(RescueStaff::getStaffId, s -> s, (a, b) -> a));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (rules == null) {
            return rows;
        }
        // 一次性批量查询候选人员所在队伍名称，避免循环内逐条查库
        Set<Long> teamIds = pool.stream().map(RescueStaff::getTeamId)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        Map<Long, String> teamNames = new HashMap<>();
        if (!teamIds.isEmpty()) {
            for (RescueTeam team : teamMapper.selectBatchIds(teamIds)) {
                if (team != null && team.getTeamId() != null && team.getTeamName() != null) {
                    teamNames.put(team.getTeamId(), team.getTeamName());
                }
            }
        }
        Set<Long> used = new LinkedHashSet<>();
        for (PlanStaffRule rule : rules) {
            int need = rule.getCount() == null ? 1 : rule.getCount();
            int matched = 0;
            if (rule.getStaffId() != null) {
                RescueStaff fixed = availableMap.get(rule.getStaffId());
                if (fixed != null && !used.contains(fixed.getStaffId())) {
                    rows.add(staffRow(fixed, rule, teamNames));
                    used.add(fixed.getStaffId());
                    matched++;
                }
            }
            for (RescueStaff staff : pool) {
                if (matched >= need || used.contains(staff.getStaffId())) {
                    continue;
                }
                if (rule.getTeamId() != null && !rule.getTeamId().equals(staff.getTeamId())) {
                    continue;
                }
                if (!staffMatches(staff.getPost(), rule)) {
                    continue;
                }
                rows.add(staffRow(staff, rule, teamNames));
                used.add(staff.getStaffId());
                matched++;
            }
        }
        return rows;
    }

    private void occupyDisposalStaff(PlanEvent event, PlanDisposal disposal) {
        if (disposal == null) {
            return;
        }
        List<Long> staffIds = new ArrayList<>();
        for (Map<String, Object> row : support.parseMapList(disposal.getStaffJson())) {
            Object raw = row.get("staffId");
            if (raw instanceof Number number) {
                staffIds.add(number.longValue());
            } else if (raw != null && StringUtils.hasText(String.valueOf(raw))) {
                try {
                    staffIds.add(Long.parseLong(String.valueOf(raw).strip()));
                } catch (NumberFormatException ignored) {
                    // ignore invalid staffId
                }
            }
        }
        resourceLedgerService.occupyStaffForEvent(event.getOrgId(), event.getEventId(),
                event.getCategory(), event.getTitle(), staffIds);
    }

    private Map<String, Object> staffRow(RescueStaff staff, PlanStaffRule rule, Map<Long, String> teamNames) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("staffId", staff.getStaffId());
        row.put("teamId", staff.getTeamId());
        row.put("name", staff.getStaffName());
        row.put("post", staff.getPost());
        row.put("role", rule.getRole());
        row.put("team", staff.getTeamId() == null ? "" : teamNames.getOrDefault(staff.getTeamId(), ""));
        row.put("phone", safe(staff.getPhone()));
        return row;
    }

    private List<Map<String, Object>> stockMovesForEvent(PlanEvent event) {
        List<ResourceStockMove> moves = moveMapper.selectList(new LambdaQueryWrapper<ResourceStockMove>()
                .eq(ResourceStockMove::getOrgId, event.getOrgId())
                .eq(ResourceStockMove::getEventId, event.getEventId())
                .eq(ResourceStockMove::getMoveType, "OUT")
                .orderByDesc(ResourceStockMove::getCreateTime));
        if (moves.isEmpty()) {
            return List.of();
        }
        Set<Long> materialIds = moves.stream().map(ResourceStockMove::getMaterialId)
                .filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        Map<Long, ResourceMaterial> materialMap = materialIds.isEmpty() ? Collections.emptyMap()
                : materialMapper.selectBatchIds(materialIds).stream()
                .collect(java.util.stream.Collectors.toMap(ResourceMaterial::getMaterialId, m -> m, (a, b) -> a));
        Set<Long> warehouseIds = moves.stream().map(ResourceStockMove::getWarehouseId)
                .filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        Map<Long, String> warehouseMap = warehouseIds.isEmpty() ? Collections.emptyMap()
                : warehouseMapper.selectBatchIds(warehouseIds).stream()
                .collect(java.util.stream.Collectors.toMap(ResourceWarehouse::getWarehouseId,
                        ResourceWarehouse::getWarehouseName, (a, b) -> a));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ResourceStockMove move : moves) {
            ResourceMaterial mat = materialMap.get(move.getMaterialId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("moveId", move.getMoveId());
            row.put("moveNo", move.getMoveNo());
            row.put("materialId", move.getMaterialId());
            row.put("materialName", mat == null ? "—" : mat.getMaterialName());
            row.put("unit", mat == null ? "" : safe(mat.getUnit()));
            row.put("quantity", move.getQuantity());
            row.put("warehouseName", warehouseMap.getOrDefault(move.getWarehouseId(), "—"));
            row.put("status", move.getStatus());
            row.put("operator", move.getOperator());
            row.put("moveTime", move.getMoveTime());
            row.put("note", move.getNote());
            rows.add(row);
        }
        return rows;
    }

    private boolean staffMatches(String post, PlanStaffRule rule) {
        if (!StringUtils.hasText(post)) {
            return false;
        }
        if (StringUtils.hasText(rule.getPost()) && (post.contains(rule.getPost()) || rule.getPost().contains(post))) {
            return true;
        }
        String role = rule.getRole() == null ? "" : rule.getRole();
        if (role.contains("抢险") || role.contains("养护") || role.contains("施工")) {
            return post.contains("抢险");
        }
        if (role.contains("调度") || role.contains("通信") || role.contains("机电") || role.contains("收费")) {
            return post.contains("指挥");
        }
        return false;
    }

    private int staffGap(Object staffRows, List<PlanStaffRule> rules) {
        int need = rules == null ? 0 : rules.stream().mapToInt(item -> item.getCount() == null ? 1 : item.getCount()).sum();
        int actual = staffRows instanceof List<?> list ? list.size() : 0;
        return Math.max(0, need - actual);
    }

    private List<Map<String, Object>> toNodeMaps(List<PlanNode> nodes) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (nodes == null) {
            return rows;
        }
        int index = 1;
        for (PlanNode node : nodes) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("no", index++);
            row.put("name", node.getName());
            row.put("duration", node.getDuration());
            row.put("owner", node.getOwner());
            row.put("output", node.getOutput());
            row.put("standard", node.getStandard());
            rows.add(row);
        }
        return rows;
    }

    private List<Map<String, Object>> toTaskMaps(List<PlanTask> tasks) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (tasks == null) {
            return rows;
        }
        int index = 1;
        for (PlanTask task : tasks) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("no", index++);
            row.put("task", task.getTask());
            row.put("owner", task.getOwner());
            row.put("due", task.getDue());
            row.put("standard", task.getStandard());
            rows.add(row);
        }
        return rows;
    }

    private List<PlanNode> toNodes(List<Map<String, Object>> rows) {
        List<PlanNode> nodes = new ArrayList<>();
        int index = 1;
        for (Map<String, Object> row : rows) {
            PlanNode node = new PlanNode();
            node.setNo(index++);
            node.setName(safe(row.get("name")));
            node.setDuration(safe(row.get("duration")));
            node.setOwner(safe(row.get("owner")));
            node.setOutput(safe(row.get("output")));
            node.setStandard(safe(row.get("standard")));
            nodes.add(node);
        }
        return nodes;
    }

    private List<PlanTask> toTasks(List<Map<String, Object>> rows) {
        List<PlanTask> tasks = new ArrayList<>();
        int index = 1;
        for (Map<String, Object> row : rows) {
            PlanTask task = new PlanTask();
            task.setNo(index++);
            task.setTask(safe(row.get("task")));
            task.setOwner(safe(row.get("owner")));
            task.setDue(safe(row.get("due")));
            task.setStandard(safe(row.get("standard")));
            tasks.add(task);
        }
        return tasks;
    }

    private PlanDisposal fill(PlanDisposal disposal) {
        disposal.setNodes(support.parseMapList(disposal.getNodesJson()));
        disposal.setTasks(support.parseMapList(disposal.getTasksJson()));
        disposal.setResources(support.parseMapList(disposal.getResourcesJson()));
        List<Map<String, Object>> staffRows = support.parseMapList(disposal.getStaffJson());
        // 兼容老数据中已写入的掩码手机号：若有 staffId 则回查台账明文
        Set<Long> needLookup = new LinkedHashSet<>();
        for (Map<String, Object> row : staffRows) {
            String phone = safe(row.get("phone"));
            Long staffId = parseLong(row.get("staffId"));
            if (staffId != null && (phone.isEmpty() || phone.contains("****"))) {
                needLookup.add(staffId);
            }
        }
        Map<Long, String> phones = needLookup.isEmpty() ? Collections.emptyMap()
                : staffMapper.selectBatchIds(needLookup).stream()
                .collect(java.util.stream.Collectors.toMap(RescueStaff::getStaffId,
                        s -> safe(s.getPhone()), (a, b) -> a));
        for (Map<String, Object> row : staffRows) {
            Long staffId = parseLong(row.get("staffId"));
            if (staffId != null && phones.containsKey(staffId) && !phones.get(staffId).isEmpty()) {
                row.put("phone", phones.get(staffId));
            }
        }
        disposal.setStaff(staffRows);
        disposal.setAdjustments(support.parseMapList(disposal.getAdjustmentsJson()));
        return disposal;
    }

    private PlanDisposal disposalByEvent(Long eventId) {
        List<PlanDisposal> list = disposalMapper.selectList(new LambdaQueryWrapper<PlanDisposal>()
                .eq(PlanDisposal::getEventId, eventId)
                .orderByDesc(PlanDisposal::getDisposalId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    private PlanDisposal requireDisposal(Long id) {
        PlanDisposal disposal = disposalMapper.selectById(id);
        if (disposal == null) {
            throw new ServiceException("处置方案不存在");
        }
        return disposal;
    }


    private PlanEvent require(Long id) {
        PlanEvent event = eventMapper.selectById(id);
        if (event == null) {
            throw new ServiceException("事件不存在");
        }
        return event;
    }

    private PlanEvent requireLocal(Long id) {
        PlanEvent event = require(id);
        if (!Objects.equals(support.currentOrgId(), event.getOrgId())) {
            throw new ServiceException("只能办理本机构的事件");
        }
        return event;
    }

    private EventOutcome outcomeByEvent(Long eventId) {
        List<EventOutcome> rows = outcomeMapper.selectList(new LambdaQueryWrapper<EventOutcome>()
                .eq(EventOutcome::getEventId, eventId)
                .last("LIMIT 1"));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private String nextEventNo() {
        // P-14：取含已删记录的最大主键递增，避免删除事件后重号
        Long maxId = eventMapper.selectMaxId();
        long next = (maxId == null ? 0L : maxId) + 1;
        return "EV-" + LocalDate.now(BUSINESS_ZONE).format(DateTimeFormatter.BASIC_ISO_DATE)
                + "-" + String.format("%03d", next);
    }

    private void publishClosed(PlanEvent event) {
        eventPublisher.publishEvent(new EventClosedEvent(event.getEventId(), event.getOrgId(), event.getClosedAt()));
    }

    private void fillRecordNo(List<PlanEvent> events) {
        Set<Long> ids = events.stream().map(PlanEvent::getRecordId).filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, String> numbers = dutyRecordMapper.selectBatchIds(ids).stream()
                .collect(java.util.stream.Collectors.toMap(DutyRecord::getRecordId, DutyRecord::getRecordNo));
        events.forEach(item -> item.setRecordNo(numbers.get(item.getRecordId())));
    }

    /**
     * 从节点更新时间文本中提取 HH:mm，无法提取时原样保留时间文本。
     */
    private String extractTimeText(String raw) {
        String text = raw == null ? "" : raw.strip();
        if (text.isEmpty()) {
            return "";
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(\\d{2}:\\d{2})").matcher(text);
        return matcher.find() ? matcher.group(1) : text;
    }

    /**
     * 反馈人/时间：反馈人与更新时间拼接，均缺失时返回空串。
     */
    private String feedbackStamp(Map<String, Object> row) {
        String operator = safe(row.get("updatedBy")).strip();
        String updatedAt = safe(row.get("updatedAt")).strip();
        if (operator.isEmpty()) {
            return updatedAt;
        }
        return updatedAt.isEmpty() ? operator : operator + " " + updatedAt;
    }

    /**
     * 安全截断文本，超长末尾补省略号，避免 varchar 溢出导致 SQL 500。
     *
     * @param text 原文
     * @param max  最大长度
     * @return 截断后的文本
     */
    private String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    private void addLog(PlanEvent event, String action, String title, String content, String operator) {
        PlanEventLog log = new PlanEventLog();
        log.setOrgId(event.getOrgId());
        log.setEventId(event.getEventId());
        log.setAction(action);
        log.setTitle(truncate(title, 200));
        log.setContent(truncate(content, 500));
        log.setOperator(operator);
        log.setLogTime(LocalDateTime.now(BUSINESS_ZONE));
        logMapper.insert(log);
    }

    private String teamName(Long teamId) {
        if (teamId == null) {
            return "";
        }
        var team = teamMapper.selectById(teamId);
        return team == null ? "" : team.getTeamName();
    }

    private String duration(LocalDateTime start, LocalDateTime end) {
        long minutes = java.time.Duration.between(start, end).toMinutes();
        return "%d 小时 %02d 分".formatted(minutes / 60, minutes % 60);
    }

    private boolean contains(String source, String key) {
        return source != null && key != null && !key.isEmpty() && source.contains(key);
    }

    /** 事件状态中文名称，导出留痕不再直出英文枚举。 */
    private String eventStatusLabel(String status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "PENDING" -> "待生成方案";
            case "GENERATED" -> "已生成初稿";
            case "PUSHED" -> "已推送";
            case "HANDLING" -> "处置中";
            case "CLOSED" -> "已闭环";
            case "CANCELED" -> "已作废";
            default -> status;
        };
    }

    private Long parseLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            String raw = String.valueOf(value).strip();
            return raw.isEmpty() ? null : Long.parseLong(raw);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private BigDecimal parseDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(String.valueOf(value).strip());
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    /** 纯文本转换：写库、拼标题、拼 JSON、审核备注不套用 CSV 公式转义前缀。 */
    private String safe(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /**
     * 读取候选行对应预案/模板的预案类型（总体预案/专项预案/现场处置方案），用于匹配排序。
     */
    private String candidateCategory(Map<String, Object> row) {
        Object source = "PLAN".equals(row.get("sourceType")) ? row.get("plan") : row.get("template");
        if (source instanceof PlanDoc plan) {
            return plan.getCategory();
        }
        if (source instanceof PlanTemplate template) {
            return template.getCategory();
        }
        return null;
    }
}
