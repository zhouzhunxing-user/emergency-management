package com.jtzn.emergency.plan.service;

import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.event.EventClosedEvent;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.DispatchPushPort;
import com.jtzn.emergency.integration.service.IntegrationStatusService;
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
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.mapper.RescueStaffMapper;
import com.jtzn.emergency.resource.mapper.RescueTeamMapper;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.service.ResourceLedgerService;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 突发事件匹配预案、生成处置方案、推送协同调度与过程回溯。
 */
@Service
@RequiredArgsConstructor
public class PlanEventService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final String PUSH_TARGET = "协同指挥调度";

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
    private final ResourceLedgerService resourceLedgerService;
    private final PlanSupport support;
    private final EventOutcomeMapper outcomeMapper;
    private final DutyRecordMapper dutyRecordMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final DispatchPushPort dispatchPushPort;
    private final IntegrationStatusService integrationStatusService;
    private final OrgScopeService orgScopeService;

    public List<PlanEvent> list(String status, String category, String keyword) {
        String key = keyword == null ? "" : keyword.strip();
        List<PlanEvent> list = eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                .in(PlanEvent::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(status), PlanEvent::getStatus, status)
                .eq(StringUtils.hasText(category), PlanEvent::getCategory, category)
                .orderByDesc(PlanEvent::getOccurredAt)
                .orderByDesc(PlanEvent::getEventId));
        List<PlanEvent> rows = list.stream().filter(item -> key.isEmpty() || contains(item.getTitle(), key)
                        || contains(item.getLocation(), key) || contains(item.getKeywords(), key))
                .peek(item -> item.setOrgName(support.orgName(item.getOrgId())))
                .toList();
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
                .eq(PlanEvent::getOrgId, orgId));
        long childCount = orgIds.size() <= 1 ? 0 : eventMapper.selectCount(new LambdaQueryWrapper<PlanEvent>()
                .in(PlanEvent::getOrgId, orgIds)
                .ne(PlanEvent::getOrgId, orgId));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("localCount", localCount);
        result.put("childCount", childCount);
        result.put("includeChildren", support.includeChildren());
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
        request.setEventNo(nextEventNo());
        request.setStatus("PENDING");
        String sourceType = StringUtils.hasText(request.getSourceType()) ? request.getSourceType() : "MANUAL";
        request.setSourceType(sourceType);
        request.setDataSource(StringUtils.hasText(request.getDataSource()) ? request.getDataSource()
                : ("HISTORY_IMPORT".equals(sourceType) ? "HISTORY_IMPORT" : "MANUAL"));
        request.setIsHistory("HISTORY_IMPORT".equals(sourceType) ? 1 : 0);
        request.setOutcomeStatus("NONE");
        request.setOccurredAt(request.getOccurredAt() == null ? LocalDateTime.now() : request.getOccurredAt());
        request.setReportedAt(request.getReportedAt() == null ? LocalDateTime.now() : request.getReportedAt());
        request.setLevelSource(StringUtils.hasText(request.getLevel()) ? "上游推送" : "待人工确认");
        request.setImpactSource(StringUtils.hasText(request.getImpactDegree()) ? "上游推送" : "待人工确认");
        eventMapper.insert(request);
        addLog(request, "REPORT", "事件上报",
                "来源：" + safe(request.getSourceSystem()) + "；" + safe(request.getDescription()), "上游系统");
        return request.getEventId();
    }

    /**
     * 外部系统推送事件：按外部事件编号去重，重复推送按更新处理。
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
        PlanEvent existing = eventMapper.selectOne(new LambdaQueryWrapper<PlanEvent>()
                .eq(PlanEvent::getOrgId, request.getOrgId())
                .eq(PlanEvent::getExternalEventNo, request.getExternalEventNo())
                .last("LIMIT 1"));
        if (existing != null) {
            mergeExternal(existing, request);
            existing.setDataSource("EXTERNAL");
            eventMapper.updateById(existing);
            addLog(existing, "PUSH_UPDATE", "外部事件更新",
                    "外部编号 " + request.getExternalEventNo() + "，来源 " + safe(request.getSourceSystem()), "上游系统");
            return existing.getEventId();
        }
        request.setEventId(null);
        request.setEventNo(nextEventNo());
        request.setStatus("PENDING");
        request.setSourceType("SYSTEM_PUSH");
        request.setDataSource("EXTERNAL");
        request.setIsHistory(0);
        request.setOutcomeStatus("NONE");
        request.setOccurredAt(request.getOccurredAt() == null ? LocalDateTime.now() : request.getOccurredAt());
        request.setReportedAt(request.getReportedAt() == null ? LocalDateTime.now() : request.getReportedAt());
        request.setLevelSource(StringUtils.hasText(request.getLevel()) ? "上游推送" : "待人工确认");
        request.setImpactSource(StringUtils.hasText(request.getImpactDegree()) ? "上游推送" : "待人工确认");
        eventMapper.insert(request);
        addLog(request, "REPORT", "事件上报",
                "来源：外部推送（" + safe(request.getSourceSystem()) + "），外部编号 " + request.getExternalEventNo(),
                "上游系统");
        return request.getEventId();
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
        if (StringUtils.hasText(source.getLevel())) {
            target.setLevel(source.getLevel());
            target.setLevelSource("上游推送");
        }
        if (StringUtils.hasText(source.getImpactDegree())) {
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
        if (!"PENDING".equals(event.getStatus())) {
            throw new ServiceException("方案已生成，不能再次确认事件级别");
        }
        if (!StringUtils.hasText(level) && !StringUtils.hasText(impactDegree)) {
            throw new ServiceException("请填写事件级别或影响程度");
        }
        event.setLevel(StringUtils.hasText(level) ? level : event.getLevel());
        event.setImpactDegree(StringUtils.hasText(impactDegree) ? impactDegree : event.getImpactDegree());
        event.setLevelSource("人工确认");
        event.setImpactSource("人工确认");
        event.setConfirmedAt(LocalDateTime.now());
        eventMapper.updateById(event);
        addLog(event, "CONFIRM", "人工确认级别",
                "确认级别 " + safe(event.getLevel()) + "、影响程度 " + safe(event.getImpactDegree()), support.userName());
    }

    /**
     * 模板候选与人员物资匹配结果。
     */
    public Map<String, Object> matches(Long id) {
        PlanEvent event = require(id);
        if (!support.readableOrgIds().contains(event.getOrgId())) {
            throw new ServiceException("事件不存在或无权查看");
        }
        List<PlanTemplate> pool = templateService.publishedForMatch(event.getOrgId(), event.getCategory());
        List<Map<String, Object>> candidates = new ArrayList<>();
        int excluded = 0;
        for (PlanTemplate template : pool) {
            if (StringUtils.hasText(event.getLevel()) && !support.split(template.getLevels()).contains(event.getLevel())) {
                excluded++;
                continue;
            }
            int score = 20;
            if (StringUtils.hasText(event.getImpactDegree())
                    && support.split(template.getImpacts()).contains(event.getImpactDegree())) {
                score += 15;
            }
            if (contains(template.getRoads(), event.getRoad()) || contains(event.getRoad(), template.getRoads())) {
                score += 10;
            }
            if (contains(template.getRegion(), event.getRegion())) {
                score += 5;
            }
            long hits = support.split(template.getKeywords()).stream()
                    .filter(key -> contains(event.getTitle(), key) || contains(event.getDescription(), key))
                    .count();
            score += (int) Math.min(15, hits * 3);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("template", template);
            row.put("score", score);
            List<PlanNode> nodes = support.parseList(template.getNodesJson(), PlanNode.class);
            List<PlanTask> tasks = support.parseList(template.getTasksJson(), PlanTask.class);
            List<PlanResourceRef> refs = support.parseList(template.getResourcesJson(), PlanResourceRef.class);
            List<PlanStaffRule> rules = support.parseList(template.getStaffJson(), PlanStaffRule.class);
            row.put("nodes", nodes);
            row.put("tasks", tasks);
            row.put("resources", matchResources(event.getOrgId(), refs));
            row.put("staff", matchStaff(event.getOrgId(), event.getOrgId(), rules));
            row.put("staffGap", staffGap(row.get("staff"), rules));
            candidates.add(row);
        }
        candidates.sort((a, b) -> Integer.compare((int) b.get("score"), (int) a.get("score")));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("event", event);
        result.put("candidates", candidates);
        result.put("excluded", excluded);
        result.put("plans", planDocService.matchForEvent(event));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long generate(Long eventId, Long templateId) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if ("PUSHED".equals(event.getStatus()) || "HANDLING".equals(event.getStatus())
                || "CLOSED".equals(event.getStatus())) {
            throw new ServiceException("事件已推送或闭环，不能重新生成方案");
        }
        PlanTemplate template = templateMapper.selectById(templateId);
        if (template == null || !Objects.equals(event.getOrgId(), template.getOrgId())) {
            throw new ServiceException("模板不存在或不属于事件所属机构");
        }
        if (!"PUBLISHED".equals(template.getStatus())) {
            throw new ServiceException("只能使用已发布模板生成方案");
        }
        PlanDoc plan = planDocService.publishedByTemplate(event.getOrgId(), template.getTemplateId());
        List<PlanNode> nodes = plan == null ? support.parseList(template.getNodesJson(), PlanNode.class)
                : support.parseList(plan.getNodesJson(), PlanNode.class);
        List<PlanTask> tasks = plan == null ? support.parseList(template.getTasksJson(), PlanTask.class)
                : support.parseList(plan.getTasksJson(), PlanTask.class);
        List<PlanResourceRef> refs = plan == null ? support.parseList(template.getResourcesJson(), PlanResourceRef.class)
                : support.parseList(plan.getResourcesJson(), PlanResourceRef.class);
        List<PlanStaffRule> rules = plan == null ? support.parseList(template.getStaffJson(), PlanStaffRule.class)
                : support.parseList(plan.getStaffJson(), PlanStaffRule.class);

        PlanDisposal old = disposalByEvent(eventId);
        if (old != null && "DRAFT".equals(old.getStatus())) {
            disposalMapper.deleteById(old.getDisposalId());
        }
        PlanDisposal disposal = new PlanDisposal();
        disposal.setOrgId(event.getOrgId());
        disposal.setDisposalNo(support.nextNoByMaxId("DZ", maxDisposalId()));
        disposal.setEventId(eventId);
        disposal.setTemplateId(template.getTemplateId());
        disposal.setPlanId(plan == null ? null : plan.getPlanId());
        disposal.setPlanVersion(plan == null ? template.getVersion() : plan.getVersion());
        disposal.setStatus("DRAFT");
        disposal.setCreatedByName(support.userName());
        disposal.setNodesJson(support.toJson(toNodeMaps(nodes)));
        disposal.setTasksJson(support.toJson(toTaskMaps(tasks)));
        disposal.setResourcesJson(support.toJson(matchResources(event.getOrgId(), refs)));
        disposal.setStaffJson(support.toJson(matchStaff(event.getOrgId(), event.getOrgId(), rules)));
        disposal.setAdjustmentsJson("[]");
        disposalMapper.insert(disposal);

        event.setStatus("GENERATED");
        event.setLinkedPlanId(disposal.getPlanId());
        event.setLinkedTemplateId(template.getTemplateId());
        event.setGeneratedAt(LocalDateTime.now());
        eventMapper.updateById(event);
        addLog(event, "GENERATE", "生成处置方案",
                "匹配模板“" + template.getTemplateName() + "”，带入 " + nodes.size() + " 个节点、"
                        + tasks.size() + " 项任务，关联人员 " + support.parseMapList(disposal.getStaffJson()).size()
                        + " 名、物资 " + support.parseMapList(disposal.getResourcesJson()).size() + " 项",
                support.userName());
        return disposal.getDisposalId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void adjust(Long disposalId, String note) {
        support.assertLocalWrite();
        PlanDisposal disposal = requireDisposal(disposalId);
        if (!"DRAFT".equals(disposal.getStatus())) {
            throw new ServiceException("方案已推送，不能再调整");
        }
        if (!StringUtils.hasText(note)) {
            return;
        }
        List<Map<String, Object>> adjustments = support.parseMapList(disposal.getAdjustmentsJson());
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("time", LocalDateTime.now().format(TIME));
        row.put("user", support.userName());
        row.put("content", note.strip());
        adjustments.add(row);
        disposal.setAdjustmentsJson(support.toJson(adjustments));
        disposalMapper.updateById(disposal);
    }

    @Transactional(rollbackFor = Exception.class)
    public String push(Long eventId, String note) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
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
        List<Map<String, Object>> nodes = support.parseMapList(disposal.getNodesJson());
        List<Map<String, Object>> tasks = support.parseMapList(disposal.getTasksJson());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventNo", event.getEventNo());
        payload.put("title", event.getTitle());
        payload.put("level", event.getLevel());
        payload.put("taskCount", tasks.size());
        payload.put("nodeCount", nodes.size());
        PortResult portResult = dispatchPushPort.push(disposal.getDisposalId(), payload);
        if (portResult.isFailed()) {
            throw new ServiceException("推送失败：" + portResult.message());
        }
        String receipt = portResult.message();
        LocalDateTime now = LocalDateTime.now();
        disposal.setStatus("PUSHED");
        disposal.setPushedAt(now);
        disposal.setPushTarget(PUSH_TARGET);
        disposal.setPushTasks(tasks.size());
        disposal.setPushNodes(nodes.size());
        disposal.setReceipt(receipt);
        disposalMapper.updateById(disposal);

        PlanPush push = new PlanPush();
        push.setOrgId(event.getOrgId());
        push.setEventId(eventId);
        push.setDisposalId(disposal.getDisposalId());
        push.setTarget(PUSH_TARGET);
        push.setTasks(tasks.size());
        push.setNodes(nodes.size());
        push.setOperator(support.userName());
        push.setPushTime(now);
        push.setStatus(portResult.result());
        push.setReceipt(receipt);
        pushMapper.insert(push);

        event.setStatus("PUSHED");
        event.setPushedAt(now);
        event.setReceipt(receipt);
        eventMapper.updateById(event);
        occupyDisposalStaff(event, disposal);
        addLog(event, "PUSH", "推送协同调度", receipt, "系统");
        return receipt;
    }

    @Transactional(rollbackFor = Exception.class)
    public void startHandling(Long eventId) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if (!"PUSHED".equals(event.getStatus())) {
            throw new ServiceException("仅已推送事件可以开始处置");
        }
        event.setStatus("HANDLING");
        event.setStartedAt(LocalDateTime.now());
        eventMapper.updateById(event);
        occupyDisposalStaff(event, disposalByEvent(eventId));
        addLog(event, "START", "开始处置", "现场处置启动，进入处置跟踪", support.userName());
    }

    @Transactional(rollbackFor = Exception.class)
    public void close(Long eventId) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        if (!"PUSHED".equals(event.getStatus()) && !"HANDLING".equals(event.getStatus())) {
            throw new ServiceException("仅已推送或处置中的事件可以闭环");
        }
        if (outcomeByEvent(eventId) == null) {
            throw new ServiceException("请先登记事件处置结果再闭环");
        }
        LocalDateTime now = LocalDateTime.now();
        event.setStatus("CLOSED");
        event.setClosedAt(now);
        eventMapper.updateById(event);
        resourceLedgerService.releaseStaffForEvent(eventId, "COMPLETED");
        addLog(event, "CLOSE", "事件闭环", "处置完成，事件闭环", support.userName());
        publishClosed(event);
    }

    public List<PlanEventLog> timeline(Long eventId) {
        require(eventId);
        return logMapper.selectList(new LambdaQueryWrapper<PlanEventLog>()
                .eq(PlanEventLog::getEventId, eventId)
                .orderByAsc(PlanEventLog::getLogTime)
                .orderByAsc(PlanEventLog::getLogId));
    }

    public List<PlanReview> reviews(Long eventId) {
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
        PlanReview review = new PlanReview();
        review.setOrgId(event.getOrgId());
        review.setEventId(event.getEventId());
        PlanDisposal disposal = disposalByEvent(event.getEventId());
        review.setDisposalId(disposal == null ? null : disposal.getDisposalId());
        review.setExpertName(request.getExpertName());
        review.setExpertField(request.getExpertField());
        review.setScore(request.getScore());
        review.setOpinion(request.getOpinion());
        review.setReviewDate(request.getReviewDate() == null ? LocalDate.now() : request.getReviewDate());
        reviewMapper.insert(review);
        addLog(event, "REVIEW", "专家评价",
                request.getExpertName() + " 评价 " + (request.getScore() == null ? "" : request.getScore() + " 分：")
                        + request.getOpinion(), request.getExpertName());
        return review.getReviewId();
    }

    /**
     * 事件闭环后沉淀为历史案例。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long toCase(Long eventId) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        PlanDisposal disposal = disposalByEvent(eventId);
        if (disposal == null) {
            throw new ServiceException("事件尚无处置方案，不能生成案例");
        }
        List<PlanNode> nodes = toNodes(support.parseMapList(disposal.getNodesJson()));
        List<Map<String, Object>> resources = support.parseMapList(disposal.getResourcesJson());
        List<PlanReview> reviews = reviews(eventId);
        PlanCase planCase = new PlanCase();
        planCase.setOrgId(event.getOrgId());
        planCase.setTitle(event.getTitle());
        planCase.setEventType(event.getCategory());
        planCase.setLevel(event.getLevel());
        planCase.setCaseDate(event.getOccurredAt() == null ? LocalDate.now() : event.getOccurredAt().toLocalDate());
        planCase.setLocation(event.getLocation());
        planCase.setPlanId(event.getLinkedPlanId());
        planCase.setDuration(event.getClosedAt() == null || event.getOccurredAt() == null ? "—"
                : duration(event.getOccurredAt(), event.getClosedAt()));
        planCase.setSummary(event.getDescription());
        planCase.setResources(resources.stream().map(item -> safe(item.get("name")) + " " + safe(item.get("qty"))
                + safe(item.get("unit"))).reduce((a, b) -> a + "、" + b).orElse("—"));
        planCase.setEvaluation(reviews.isEmpty() ? "待补充复盘结论" : reviews.get(0).getOpinion());
        planCase.setKeywords(event.getKeywords());
        List<PlanCaseStep> steps = new ArrayList<>();
        int index = 1;
        for (PlanNode node : nodes) {
            PlanCaseStep step = new PlanCaseStep();
            step.setNo(index);
            step.setName(node.getName());
            step.setTime(event.getPushedAt() == null ? "" : event.getPushedAt().format(TIME));
            step.setAction(node.getStandard());
            step.setEffect(node.getOutput());
            step.setDiff("一致");
            steps.add(step);
            index++;
        }
        planCase.setStepsJson(support.toJson(steps));
        caseMapper.insert(planCase);
        addLog(event, "TO_CASE", "沉淀历史案例", "已生成案例：" + event.getTitle(), support.userName());
        return planCase.getCaseId();
    }

    /**
     * 事件处置过程沉淀为预案模板草稿。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long toTemplate(Long eventId) {
        support.assertLocalWrite();
        PlanEvent event = requireLocal(eventId);
        PlanDisposal disposal = disposalByEvent(eventId);
        if (disposal == null) {
            throw new ServiceException("事件尚无处置方案，不能生成模板");
        }
        List<Map<String, Object>> resources = support.parseMapList(disposal.getResourcesJson());
        List<Map<String, Object>> staff = support.parseMapList(disposal.getStaffJson());
        PlanTemplate template = new PlanTemplate();
        template.setTemplateName(event.getTitle() + "处置模板");
        template.setCategory("现场处置方案");
        template.setEventType(event.getCategory());
        template.setLevels(event.getLevel());
        template.setImpacts(event.getImpactDegree());
        template.setImpactScope("点位级");
        template.setRoads(event.getRoad());
        template.setDirection(event.getDirection());
        template.setRegion(event.getRegion());
        template.setKeywords(event.getKeywords());
        template.setDescription("由事件 " + event.getEventNo() + " 处置过程沉淀生成");
        template.setNodes(toNodes(support.parseMapList(disposal.getNodesJson())));
        template.setTasks(toTasks(support.parseMapList(disposal.getTasksJson())));
        List<PlanResourceRef> refs = new ArrayList<>();
        for (Map<String, Object> row : resources) {
            PlanResourceRef ref = new PlanResourceRef();
            ref.setName(safe(row.get("name")));
            ref.setQty(row.get("qty") == null ? null : new BigDecimal(String.valueOf(row.get("qty"))));
            ref.setUnit(safe(row.get("unit")));
            ref.setNote(safe(row.get("note")));
            refs.add(ref);
        }
        template.setResources(refs);
        Map<String, PlanStaffRule> rules = new LinkedHashMap<>();
        for (Map<String, Object> row : staff) {
            String role = safe(row.get("role"));
            PlanStaffRule rule = rules.computeIfAbsent(role, key -> {
                PlanStaffRule created = new PlanStaffRule();
                created.setRole(key);
                created.setCount(0);
                created.setPost(safe(row.get("post")));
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
     * 预案流程与历史案例逐节点比对。
     */
    public Map<String, Object> compare(Long eventId, Long caseId) {
        PlanEvent event = require(eventId);
        PlanDoc plan = event.getLinkedPlanId() == null ? null : planDocService.detail(event.getLinkedPlanId());
        PlanDisposal disposal = disposalByEvent(eventId);
        List<PlanNode> nodes = plan != null ? plan.getNodes()
                : disposal == null ? List.of() : toNodes(support.parseMapList(disposal.getNodesJson()));
        List<PlanCase> cases = caseMapper.selectList(new LambdaQueryWrapper<PlanCase>()
                .eq(PlanCase::getEventType, event.getCategory())
                .in(PlanCase::getOrgId, support.readableOrgIds())
                .orderByDesc(PlanCase::getCaseDate));
        PlanCase planCase = null;
        if (caseId != null) {
            planCase = cases.stream().filter(item -> Objects.equals(item.getCaseId(), caseId)).findFirst()
                    .orElse(caseMapper.selectById(caseId));
        } else if (!cases.isEmpty()) {
            planCase = cases.get(0);
        }
        List<PlanCaseStep> steps = planCase == null ? List.of()
                : support.parseList(planCase.getStepsJson(), PlanCaseStep.class);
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
            row.put("diff", step == null ? "缺失" : step.getDiff());
            rows.add(row);
        }
        if (planCase != null) {
            planCase.setSteps(steps);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("event", event);
        result.put("plan", plan);
        result.put("cases", cases);
        result.put("case", planCase);
        result.put("rows", rows);
        return result;
    }

    public String exportTrace(Long eventId) {
        Map<String, Object> detail = detail(eventId);
        PlanEvent event = (PlanEvent) detail.get("event");
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("事件编号", event.getEventNo(), "事件标题", event.getTitle(),
                    "状态", event.getStatus());
            csv.writeLine("时间", "节点", "说明", "操作人");
            List<PlanEventLog> logs = timeline(eventId);
            for (PlanEventLog log : logs) {
                csv.writeLine(log.getLogTime() == null ? "" : log.getLogTime().toString(),
                        safe(log.getTitle()), safe(log.getContent()), safe(log.getOperator()));
            }
            PlanDisposal disposal = disposalByEvent(eventId);
            if (disposal != null) {
                csv.writeLine("");
                csv.writeLine("流程节点", "责任岗位", "时限", "输出", "标准");
                for (Map<String, Object> row : support.parseMapList(disposal.getNodesJson())) {
                    csv.writeLine(safe(row.get("name")), safe(row.get("owner")), safe(row.get("duration")),
                            safe(row.get("output")), safe(row.get("standard")));
                }
                csv.writeLine("");
                csv.writeLine("任务", "责任单位", "时限", "标准");
                for (Map<String, Object> row : support.parseMapList(disposal.getTasksJson())) {
                    csv.writeLine(safe(row.get("task")), safe(row.get("owner")), safe(row.get("due")),
                            safe(row.get("standard")));
                }
            }
            csv.writeLine("");
            csv.writeLine("专家", "领域", "评分", "日期", "评价意见");
            for (PlanReview review : reviews(eventId)) {
                csv.writeLine(safe(review.getExpertName()), safe(review.getExpertField()),
                        review.getScore() == null ? "" : review.getScore().toString(),
                        review.getReviewDate() == null ? "" : review.getReviewDate().toString(),
                        safe(review.getOpinion()));
            }
        }
        return output.toString();
    }

    public Map<String, Object> stats() {
        List<PlanEvent> list = eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                .in(PlanEvent::getOrgId, support.readableOrgIds()));
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", list.size());
        stats.put("pending", list.stream().filter(item -> "PENDING".equals(item.getStatus())).count());
        stats.put("generated", list.stream().filter(item -> "GENERATED".equals(item.getStatus())).count());
        stats.put("pushed", list.stream().filter(item -> "PUSHED".equals(item.getStatus())
                || "HANDLING".equals(item.getStatus())).count());
        stats.put("closed", list.stream().filter(item -> "CLOSED".equals(item.getStatus())).count());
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
        Set<Long> used = new LinkedHashSet<>();
        for (PlanResourceRef ref : refs) {
            ResourceMaterial matched = ref.getMaterialId() == null ? null
                    : materials.stream()
                    .filter(item -> !used.contains(item.getMaterialId())
                            && ref.getMaterialId().equals(item.getMaterialId()))
                    .findFirst().orElse(null);
            if (matched == null) {
                matched = materials.stream()
                        .filter(item -> !used.contains(item.getMaterialId())
                                && contains(item.getMaterialName(), ref.getName()))
                        .findFirst().orElse(null);
            }
            if (matched == null) {
                matched = materials.stream()
                        .filter(item -> !used.contains(item.getMaterialId())
                                && contains(ref.getName(), item.getMaterialName()))
                        .findFirst().orElse(null);
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("materialId", matched == null ? ref.getMaterialId() : matched.getMaterialId());
            row.put("name", ref.getName());
            row.put("qty", ref.getQty());
            row.put("unit", StringUtils.hasText(ref.getUnit()) ? ref.getUnit() : (matched == null ? "" : matched.getUnit()));
            row.put("note", ref.getNote());
            row.put("stock", matched == null ? BigDecimal.ZERO : matched.getQuantity());
            BigDecimal need = ref.getQty() == null ? BigDecimal.ZERO : ref.getQty();
            BigDecimal stock = matched == null ? BigDecimal.ZERO : matched.getQuantity();
            row.put("gap", stock.compareTo(need) >= 0 ? BigDecimal.ZERO : need.subtract(stock));
            row.put("status", stock.compareTo(need) >= 0 ? "可满足" : "缺口");
            if (matched != null) {
                used.add(matched.getMaterialId());
            }
            rows.add(row);
        }
        return rows;
    }

    private List<Map<String, Object>> matchStaff(Long orgId, Long eventOrgId, List<PlanStaffRule> rules) {
        List<RescueStaff> pool = resourceLedgerService.availableStaffForOrg(orgId);
        Map<Long, RescueStaff> availableMap = pool.stream()
                .collect(java.util.stream.Collectors.toMap(RescueStaff::getStaffId, s -> s, (a, b) -> a));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (rules == null) {
            return rows;
        }
        Set<Long> used = new LinkedHashSet<>();
        for (PlanStaffRule rule : rules) {
            int need = rule.getCount() == null ? 1 : rule.getCount();
            int matched = 0;
            if (rule.getStaffId() != null) {
                RescueStaff fixed = availableMap.get(rule.getStaffId());
                if (fixed != null && !used.contains(fixed.getStaffId())) {
                    rows.add(staffRow(fixed, rule));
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
                rows.add(staffRow(staff, rule));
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

    private Map<String, Object> staffRow(RescueStaff staff, PlanStaffRule rule) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("staffId", staff.getStaffId());
        row.put("teamId", staff.getTeamId());
        row.put("name", staff.getStaffName());
        row.put("post", staff.getPost());
        row.put("role", rule.getRole());
        row.put("team", teamName(staff.getTeamId()));
        row.put("phone", maskPhone(staff.getPhone()));
        return row;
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
        disposal.setStaff(support.parseMapList(disposal.getStaffJson()));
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

    private Long maxDisposalId() {
        List<PlanDisposal> last = disposalMapper.selectList(new LambdaQueryWrapper<PlanDisposal>()
                .orderByDesc(PlanDisposal::getDisposalId)
                .last("LIMIT 1"));
        return last.isEmpty() ? null : last.get(0).getDisposalId();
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
        List<PlanEvent> last = eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                .orderByDesc(PlanEvent::getEventId)
                .last("LIMIT 1"));
        long next = (last.isEmpty() ? 0L : last.get(0).getEventId()) + 1;
        return "EV-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + "-"
                + String.format("%03d", next);
    }

    private void publishClosed(PlanEvent event) {
        EventClosedEvent payload = new EventClosedEvent(event.getEventId(), event.getOrgId(), event.getClosedAt());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    eventPublisher.publishEvent(payload);
                }
            });
        } else {
            eventPublisher.publishEvent(payload);
        }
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

    private void addLog(PlanEvent event, String action, String title, String content, String operator) {
        PlanEventLog log = new PlanEventLog();
        log.setOrgId(event.getOrgId());
        log.setEventId(event.getEventId());
        log.setAction(action);
        log.setTitle(title);
        log.setContent(content);
        log.setOperator(operator);
        log.setLogTime(LocalDateTime.now());
        logMapper.insert(log);
    }

    private String teamName(Long teamId) {
        if (teamId == null) {
            return "";
        }
        var team = teamMapper.selectById(teamId);
        return team == null ? "" : team.getTeamName();
    }

    private String maskPhone(String phone) {
        if (!StringUtils.hasText(phone) || phone.length() < 7) {
            return safe(phone);
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    private String duration(LocalDateTime start, LocalDateTime end) {
        long minutes = java.time.Duration.between(start, end).toMinutes();
        return "%d 小时 %02d 分".formatted(minutes / 60, minutes % 60);
    }

    private boolean contains(String source, String key) {
        return source != null && key != null && !key.isEmpty() && source.contains(key);
    }

    private String safe(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
