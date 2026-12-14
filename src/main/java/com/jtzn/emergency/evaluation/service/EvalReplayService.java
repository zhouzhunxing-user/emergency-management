package com.jtzn.emergency.evaluation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.mapper.DutyCallMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.evaluation.entity.EvalReplay;
import com.jtzn.emergency.evaluation.entity.EvalReplayNode;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalReplayMapper;
import com.jtzn.emergency.evaluation.mapper.EvalReplayNodeMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.entity.PlanEventLog;
import com.jtzn.emergency.plan.entity.PlanReview;
import com.jtzn.emergency.plan.mapper.PlanEventLogMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.plan.mapper.PlanReviewMapper;
import com.jtzn.emergency.resource.entity.ResourceMaterial;
import com.jtzn.emergency.resource.entity.ResourceStockMove;
import com.jtzn.emergency.resource.entity.ResourceTransfer;
import com.jtzn.emergency.resource.mapper.ResourceMaterialMapper;
import com.jtzn.emergency.resource.mapper.ResourceStockMoveMapper;
import com.jtzn.emergency.resource.mapper.ResourceTransferMapper;
import com.jtzn.emergency.visualization.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 过程再现：按事件时间线自动提取节点，支持人工维护、完成与重新打开。
 */
@Service
@RequiredArgsConstructor
public class EvalReplayService {

    /** 业务时区：统一北京时间记录提取与确认时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private static final Set<String> EVENT_TYPES = Set.of("EFFECT", "LOSS");
    private static final Set<String> STAGES = Set.of("REPORT", "TRANSFER", "DISPOSE", "COMMAND", "OTHER");
    private static final Set<String> MEDIA_TYPES = Set.of("TEXT", "AUDIO", "VIDEO", "IMAGE", "CHART");

    private static final Map<String, String> LOG_STAGE = Map.of(
            "CONFIRM", "TRANSFER", "GENERATE", "TRANSFER", "PUSH", "COMMAND",
            "START", "DISPOSE", "CLOSE", "DISPOSE");
    private static final Map<String, String> LOG_TITLE = Map.of(
            "CONFIRM", "确认事件级别", "GENERATE", "生成处置方案", "PUSH", "推送处置方案",
            "START", "开始处置", "CLOSE", "事件结束");

    private final EvalReplayMapper replayMapper;
    private final EvalReplayNodeMapper nodeMapper;
    private final EvalTaskMapper taskMapper;
    private final PlanEventMapper eventMapper;
    private final PlanEventLogMapper eventLogMapper;
    private final DutyRecordMapper dutyRecordMapper;
    private final DutyCallMapper dutyCallMapper;
    private final ResourceStockMoveMapper stockMoveMapper;
    private final ResourceTransferMapper transferMapper;
    private final ResourceMaterialMapper materialMapper;
    private final PlanReviewMapper reviewMapper;
    private final EventOutcomeMapper outcomeMapper;
    private final BizScope bizScope;
    private final ReportService reportService;
    /** 节点附件级联清理；单向依赖，无循环引用。 */
    private final com.jtzn.emergency.common.attachment.service.AttachmentService attachmentService;

    public record NodeRequest(Long taskId, String stage,
                              @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8") LocalDateTime nodeTime,
                              String title, String detail, String actor, String mediaType, String attachmentIds,
                              Integer isKey) {
    }

    // ------------------------------------------------------------------ 查询
    /**
     * 再现详情：任务、事件、再现与节点列表，未提取时再现为空。
     *
     * @param taskId 任务ID
     * @return 详情
     */
    public Map<String, Object> detail(Long taskId) {
        EvalTask task = requireTask(taskId);
        PlanEvent event = eventMapper.selectById(task.getEventId());
        EvalReplay replay = findByEvent(task.getEventId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("task", task);
        result.put("event", event);
        result.put("replay", replay);
        result.put("nodes", replay == null ? List.of() : nodesOf(replay.getReplayId()));
        boolean locked = hasLockedTask(task.getEventId());
        result.put("editable", editable(task) && !locked);
        // 供前端提示锁定原因
        result.put("lockedByTask", locked);
        return result;
    }

    // ------------------------------------------------------------------ 自动提取
    /**
     * 自动提取预览：只返回节点，不落库。
     *
     * @param taskId 任务ID
     * @return 预览节点
     */
    public List<EvalReplayNode> extract(Long taskId) {
        EvalTask task = requireEditableTask(taskId);
        assertReplayMutable(task.getEventId());
        return extractNodes(task.getEventId(), task.getOrgId());
    }

    /**
     * 统一写前校验：同事件任一任务已确认/出报告/归档即锁定，再现已确认必须先重新打开。
     *
     * @param eventId 事件ID
     */
    private void assertReplayMutable(Long eventId) {
        if (hasLockedTask(eventId)) {
            throw new ServiceException("同事件已有已确认或归档的评估任务，共享过程再现已锁定，请先撤回对应任务");
        }
        EvalReplay existing = findByEvent(eventId);
        if (existing != null && "CONFIRMED".equals(existing.getStatus())) {
            throw new ServiceException("过程再现已确认，如需重新提取请先点击「重新打开」");
        }
    }

    /**
     * 同事件是否存在已确认/已出报告/已归档的评估任务（共享再现的锁定判定）。
     *
     * @param eventId 事件ID
     * @return 是否锁定
     */
    private boolean hasLockedTask(Long eventId) {
        return taskMapper.selectCount(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getEventId, eventId)
                .in(EvalTask::getStatus, List.of("CONFIRMED", "REPORTED", "ARCHIVED"))) > 0;
    }

    /**
     * 确认使用提取结果：替换已有的自动节点，保留人工节点。
     *
     * @param taskId 任务ID
     * @return 再现详情
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> confirmExtract(Long taskId) {
        EvalTask task = requireEditableTask(taskId);
        assertReplayMutable(task.getEventId());
        List<EvalReplayNode> extracted = extractNodes(task.getEventId(), task.getOrgId());
        EvalReplay replay = findByEvent(task.getEventId());
        if (replay == null) {
            replay = new EvalReplay();
            replay.setEventId(task.getEventId());
            replay.setTaskId(taskId);
            replay.setOrgId(task.getOrgId());
            replay.setStatus("EXTRACTED");
            replayMapper.insert(replay);
        } else {
            // 重提前先级联清理旧自动节点已挂接的附件，再删节点
            List<EvalReplayNode> oldAuto = nodeMapper.selectList(new LambdaQueryWrapper<EvalReplayNode>()
                    .eq(EvalReplayNode::getReplayId, replay.getReplayId())
                    .eq(EvalReplayNode::getSourceType, "AUTO"));
            for (EvalReplayNode old : oldAuto) {
                attachmentService.deleteByBiz("EVAL_REPLAY", old.getNodeId());
            }
            nodeMapper.delete(new LambdaQueryWrapper<EvalReplayNode>()
                    .eq(EvalReplayNode::getReplayId, replay.getReplayId())
                    .eq(EvalReplayNode::getSourceType, "AUTO"));
        }
        for (EvalReplayNode node : extracted) {
            node.setReplayId(replay.getReplayId());
            nodeMapper.insert(node);
        }
        resort(replay.getReplayId());
        replayMapper.update(null, new LambdaUpdateWrapper<EvalReplay>()
                .eq(EvalReplay::getReplayId, replay.getReplayId())
                .set(EvalReplay::getStatus, "EXTRACTED")
                .set(EvalReplay::getExtractedAt, LocalDateTime.now(BUSINESS_ZONE))
                .set(EvalReplay::getExtractedBy, bizScope.userId())
                // 显式置空：重新提取后不能再保留上一次的确认时间
                .set(EvalReplay::getConfirmedAt, null));
        syncTaskStatus(task.getEventId(), "NONE");
        return detail(taskId);
    }

    // ------------------------------------------------------------------ 节点维护
    /**
     * 新增人工节点。
     *
     * @param request 节点内容
     * @return 节点ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createNode(NodeRequest request) {
        if (request.taskId() == null) {
            throw new ServiceException("请指定评估任务");
        }
        EvalTask task = requireEditableTask(request.taskId());
        if (hasLockedTask(task.getEventId())) {
            throw new ServiceException("同事件已有已确认或归档的评估任务，共享过程再现已锁定，请先撤回对应任务");
        }
        EvalReplay replay = findByEvent(task.getEventId());
        if (replay != null && "CONFIRMED".equals(replay.getStatus())) {
            throw new ServiceException("过程再现已确认，请先重新打开后再新增节点");
        }
        if (replay == null) {
            replay = new EvalReplay();
            replay.setEventId(task.getEventId());
            replay.setTaskId(task.getTaskId());
            replay.setOrgId(task.getOrgId());
            replay.setStatus("EXTRACTED");
            replayMapper.insert(replay);
        }
        EvalReplayNode node = new EvalReplayNode();
        node.setReplayId(replay.getReplayId());
        node.setSourceType("MANUAL");
        applyContent(node, request, true);
        node.setSortOrder(nodesOf(replay.getReplayId()).size() + 1);
        nodeMapper.insert(node);
        resort(replay.getReplayId());
        return node.getNodeId();
    }

    /**
     * 修改节点：自动节点只允许标记关键节点。
     *
     * @param nodeId  节点ID
     * @param request 节点内容
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateNode(Long nodeId, NodeRequest request) {
        EvalReplayNode node = requireNode(nodeId);
        EvalReplay replay = requireReplayById(node.getReplayId());
        requireEditableReplay(replay);
        boolean manual = "MANUAL".equals(node.getSourceType());
        applyContent(node, request, manual);
        // 显式 set 全列：删除最后一个附件、清空详情/操作人都能真正落库
        nodeMapper.update(null, new LambdaUpdateWrapper<EvalReplayNode>()
                .eq(EvalReplayNode::getNodeId, nodeId)
                .set(EvalReplayNode::getStage, node.getStage())
                .set(EvalReplayNode::getNodeTime, node.getNodeTime())
                .set(EvalReplayNode::getTitle, node.getTitle())
                .set(EvalReplayNode::getDetail, node.getDetail())
                .set(EvalReplayNode::getActor, node.getActor())
                .set(EvalReplayNode::getMediaType, node.getMediaType())
                .set(EvalReplayNode::getIsKey, node.getIsKey())
                .set(EvalReplayNode::getAttachmentIds, node.getAttachmentIds()));
        resort(replay.getReplayId());
    }

    /**
     * 删除人工节点。
     *
     * @param nodeId 节点ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteNode(Long nodeId) {
        EvalReplayNode node = requireNode(nodeId);
        EvalReplay replay = requireReplayById(node.getReplayId());
        requireEditableReplay(replay);
        if (!"MANUAL".equals(node.getSourceType())) {
            throw new ServiceException("自动提取的节点不能删除，可重新提取覆盖");
        }
        // 删除节点前级联清理其已挂接的附件，避免附件表与磁盘留孤儿
        attachmentService.deleteByBiz("EVAL_REPLAY", nodeId);
        nodeMapper.deleteById(nodeId);
        resort(replay.getReplayId());
    }

    // ------------------------------------------------------------------ 完成与重新打开
    /**
     * 完成再现：至少一个关键节点。
     *
     * @param taskId 任务ID
     * @return 再现详情
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> confirm(Long taskId) {
        EvalTask task = requireEditableTask(taskId);
        EvalReplay replay = requireReplay(task.getEventId());
        long keys = nodeMapper.selectCount(new LambdaQueryWrapper<EvalReplayNode>()
                .eq(EvalReplayNode::getReplayId, replay.getReplayId())
                .eq(EvalReplayNode::getIsKey, 1));
        if (keys == 0) {
            throw new ServiceException("请至少标记一个关键节点");
        }
        int updated = replayMapper.update(null, new LambdaUpdateWrapper<EvalReplay>()
                .eq(EvalReplay::getReplayId, replay.getReplayId())
                .ne(EvalReplay::getStatus, "CONFIRMED")
                .set(EvalReplay::getStatus, "CONFIRMED")
                .set(EvalReplay::getConfirmedAt, LocalDateTime.now(BUSINESS_ZONE)));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        syncTaskStatus(task.getEventId(), "REPLAYED");
        return detail(taskId);
    }

    /**
     * 重新打开已完成的再现，允许补充节点后再次完成。
     *
     * @param taskId 任务ID
     * @return 再现详情
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> reopen(Long taskId) {
        EvalTask task = requireEditableTask(taskId);
        if (hasLockedTask(task.getEventId())) {
            throw new ServiceException("同事件已有已确认或归档的评估任务，无法重新打开共享过程再现，请先撤回对应任务");
        }
        EvalReplay replay = requireReplay(task.getEventId());
        if (!"CONFIRMED".equals(replay.getStatus())) {
            throw new ServiceException("当前再现尚未完成，无需重新打开");
        }
        replayMapper.update(null, new LambdaUpdateWrapper<EvalReplay>()
                .eq(EvalReplay::getReplayId, replay.getReplayId())
                .eq(EvalReplay::getStatus, "CONFIRMED")
                .set(EvalReplay::getStatus, "EXTRACTED")
                .set(EvalReplay::getConfirmedAt, null));
        syncTaskStatus(task.getEventId(), "NONE");
        return detail(taskId);
    }

    /**
     * 生成事件流程再现报告草稿。
     *
     * @param taskId 任务ID
     * @return 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long generateReport(Long taskId) {
        return reportService.createForReplay(taskId);
    }

    // ------------------------------------------------------------------ 提取规则
    /**
     * 按 3.8.2 节规则从事件、值班记录、事件日志、出入库、调拨、专家评价与处置结果提取节点。
     *
     * @param eventId 事件ID
     * @param orgId   机构ID
     * @return 未落库的节点
     */
    private List<EvalReplayNode> extractNodes(Long eventId, Long orgId) {
        PlanEvent event = eventMapper.selectById(eventId);
        if (event == null) {
            throw new ServiceException("事件不存在");
        }
        List<EvalReplayNode> nodes = new ArrayList<>();
        LocalDateTime reportedAt = event.getReportedAt() == null ? event.getOccurredAt() : event.getReportedAt();
        add(nodes, "REPORT", reportedAt, "事件上报：" + event.getTitle(),
                event.getDescription(), event.getReporter(), 1, null);

        dutyRecordMapper.selectList(new LambdaQueryWrapper<DutyRecord>()
                        .eq(DutyRecord::getEventId, eventId)
                        .orderByAsc(DutyRecord::getHappenTime)).stream()
                .filter(record -> record.getHappenTime() != null)
                .forEach(record -> add(nodes, "REPORT", record.getHappenTime(),
                        "值班记录：" + safe(record.getRecordTitle()), record.getRecordContent(),
                        record.getOwnerName(), 0, null));

        // 融合通信语音通话：按事件关联的值守记录反查通话，补齐「指挥调度 / 语音通话」节点
        java.util.Set<Long> recordIds = dutyRecordMapper.selectList(new LambdaQueryWrapper<DutyRecord>()
                        .eq(DutyRecord::getEventId, eventId))
                .stream().map(DutyRecord::getRecordId).filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        if (!recordIds.isEmpty()) {
            dutyCallMapper.selectList(new LambdaQueryWrapper<DutyCall>()
                            .in(DutyCall::getRecordId, recordIds)
                            .isNotNull(DutyCall::getCallTime)
                            .orderByAsc(DutyCall::getCallTime)).stream()
                    .limit(50)
                    .forEach(call -> add(nodes, "COMMAND", call.getCallTime(),
                            "语音通话：" + safe(call.getCallerName()) + "（" + safe(call.getContactNumber()) + "）",
                            StringUtils.hasText(call.getCallSummary()) ? call.getCallSummary() : call.getAiSummary(),
                            call.getReceiverName(),
                            0, null));
        }

        eventLogMapper.selectList(new LambdaQueryWrapper<PlanEventLog>()
                        .eq(PlanEventLog::getEventId, eventId)
                        .orderByAsc(PlanEventLog::getLogTime)).stream()
                .filter(log -> LOG_STAGE.containsKey(log.getAction()) && log.getLogTime() != null)
                .forEach(log -> add(nodes, LOG_STAGE.get(log.getAction()), log.getLogTime(),
                        LOG_TITLE.get(log.getAction()), log.getContent(), log.getOperator(), 1, log.getLogId()));

        Map<Long, ResourceMaterial> materials = materialMapper.selectList(
                        new LambdaQueryWrapper<ResourceMaterial>().eq(ResourceMaterial::getOrgId, orgId)).stream()
                .collect(Collectors.toMap(ResourceMaterial::getMaterialId, item -> item, (a, b) -> a,
                        HashMap::new));
        stockMoveMapper.selectList(new LambdaQueryWrapper<ResourceStockMove>()
                        .eq(ResourceStockMove::getEventId, eventId)
                        .eq(ResourceStockMove::getMoveType, "OUT")
                        .eq(ResourceStockMove::getStatus, "ACCEPTED")
                        .orderByAsc(ResourceStockMove::getMoveTime)).stream()
                .filter(move -> move.getMoveTime() != null)
                .forEach(move -> {
                    ResourceMaterial material = materials.get(move.getMaterialId());
                    String name = material == null ? "物资" : material.getMaterialName();
                    add(nodes, "DISPOSE", move.getMoveTime(),
                            "物资出库：" + name + " " + quantity(move.getQuantity())
                                    + (material == null || !StringUtils.hasText(material.getUnit()) ? ""
                                    : material.getUnit()),
                            "出库单号：" + safe(move.getMoveNo()), move.getOperator(), 0, null);
                });

        transferMapper.selectList(new LambdaQueryWrapper<ResourceTransfer>()
                        .eq(ResourceTransfer::getEventId, eventId)
                        .in(ResourceTransfer::getStatus, List.of("OUTBOUND", "SIGNED", "RETURNED"))
                        .orderByAsc(ResourceTransfer::getTransferId)).forEach(transfer -> {
                    add(nodes, "DISPOSE", transfer.getOutTime(), "物资调拨：" + safe(transfer.getTransferNo()) + "（出库）",
                            transfer.getReason(), transfer.getApplicant(), 0, null);
                    add(nodes, "DISPOSE", transfer.getSignTime(), "物资调拨：" + safe(transfer.getTransferNo()) + "（签收）",
                            transfer.getReason(), transfer.getApplicant(), 0, null);
                    add(nodes, "DISPOSE", transfer.getReturnTime(), "物资调拨：" + safe(transfer.getTransferNo()) + "（归还）",
                            transfer.getReason(), transfer.getApplicant(), 0, null);
                });

        reviewMapper.selectList(new LambdaQueryWrapper<PlanReview>()
                        .eq(PlanReview::getEventId, eventId)
                        .orderByAsc(PlanReview::getReviewDate)).stream()
                .filter(review -> review.getReviewDate() != null)
                .forEach(review -> {
                    // reviewDate 是纯日期，直接 atStartOfDay 会以 00:00 抢到事件上报之前并篡改全程耗时
                    LocalDateTime reviewTime = reviewTimeOf(review.getReviewDate(), event);
                    add(nodes, "DISPOSE", reviewTime,
                            "专家评价" + (StringUtils.hasText(review.getExpertName()) ? "：" + review.getExpertName() : ""),
                            review.getOpinion(), review.getExpertName(), 0, null);
                });

        EventOutcome outcome = outcomeMapper.selectOne(new LambdaQueryWrapper<EventOutcome>()
                .eq(EventOutcome::getEventId, eventId).last("LIMIT 1"));
        if (outcome != null) {
            add(nodes, "DISPOSE", outcome.getArrivedAt(), "救援力量到场",
                    outcome.getDisposalSummary(), "现场处置", 1, null);
            add(nodes, "DISPOSE", outcome.getRecoveredAt(), "恢复通行",
                    outcome.getDisposalSummary(), "现场处置", 1, null);
        }

        nodes.sort(Comparator.comparing(EvalReplayNode::getNodeTime,
                Comparator.nullsLast(Comparator.naturalOrder())));
        LocalDateTime previous = null;
        for (int index = 0; index < nodes.size(); index++) {
            EvalReplayNode node = nodes.get(index);
            node.setSortOrder(index + 1);
            node.setDurationMinutes(previous == null ? null
                    : (int) Duration.between(previous, node.getNodeTime()).toMinutes());
            previous = node.getNodeTime();
        }
        return nodes;
    }

    /**
     * 专家评价节点时间：同事件结束日取结束时刻 +1 分钟（评价必然发生在收尾之后）；
     * 早于上报日取当日 23:59（防御脏数据）；其余同日无结束时间取 23:59，非同日取 18:00。
     *
     * @param reviewDate 评价日期
     * @param event      事件
     * @return 排序用时间
     */
    private LocalDateTime reviewTimeOf(java.time.LocalDate reviewDate, PlanEvent event) {
        LocalDateTime closedAt = event.getClosedAt();
        if (closedAt != null && reviewDate.equals(closedAt.toLocalDate())) {
            return closedAt.plusMinutes(1);
        }
        LocalDateTime reportedAt = event.getReportedAt() == null ? event.getOccurredAt() : event.getReportedAt();
        if (reportedAt != null && reviewDate.isBefore(reportedAt.toLocalDate())) {
            return reviewDate.atTime(23, 59, 0);
        }
        if (closedAt == null && reportedAt != null && reviewDate.equals(reportedAt.toLocalDate())) {
            return reviewDate.atTime(23, 59, 0);
        }
        return reviewDate.atTime(18, 0, 0);
    }

    private void add(List<EvalReplayNode> nodes, String stage, LocalDateTime time, String title, String detail,
                     String actor, int isKey, Long sourceLogId) {
        if (time == null) {
            return;
        }
        EvalReplayNode node = new EvalReplayNode();
        node.setStage(stage);
        node.setNodeTime(time);
        // 标题同样按列宽截断：事件标题接近 200 字时 "事件上报："+标题 会溢出 varchar(200)
        node.setTitle(trim(title, 200));
        node.setDetail(trim(detail, 1000));
        node.setActor(trim(actor, 100));
        node.setMediaType("TEXT");
        node.setIsKey(isKey);
        node.setSourceType("AUTO");
        node.setSourceLogId(sourceLogId);
        nodes.add(node);
    }

    // ------------------------------------------------------------------ 内部
    private void applyContent(EvalReplayNode node, NodeRequest request, boolean allowContent) {
        if (request.isKey() != null) {
            node.setIsKey(Integer.valueOf(1).equals(request.isKey()) ? 1 : 0);
        }
        if (!allowContent) {
            boolean changed = (request.stage() != null && !request.stage().equals(node.getStage()))
                    || (request.nodeTime() != null && !request.nodeTime().equals(node.getNodeTime()))
                    || (request.title() != null && !request.title().equals(node.getTitle()))
                    || (request.detail() != null && !Objects.equals(request.detail(), node.getDetail()))
                    || (request.actor() != null && !Objects.equals(request.actor(), node.getActor()))
                    || (request.mediaType() != null && !request.mediaType().equals(node.getMediaType()));
            if (changed) {
                throw new ServiceException("自动提取的节点只能标记关键节点或挂接材料，内容不能修改");
            }
            if (request.attachmentIds() != null) {
                node.setAttachmentIds(trim(request.attachmentIds(), 500));
            }
            return;
        }
        if (StringUtils.hasText(request.stage())) {
            if (!STAGES.contains(request.stage())) {
                throw new ServiceException("节点阶段不支持");
            }
            node.setStage(request.stage());
        } else if (node.getStage() == null) {
            throw new ServiceException("请选择节点阶段");
        }
        if (request.nodeTime() != null) {
            node.setNodeTime(request.nodeTime());
        } else if (node.getNodeTime() == null) {
            throw new ServiceException("请填写节点时间");
        }
        if (StringUtils.hasText(request.title())) {
            node.setTitle(trim(request.title().strip(), 200));
        } else if (!StringUtils.hasText(node.getTitle())) {
            throw new ServiceException("请填写节点标题");
        }
        node.setDetail(trim(request.detail(), 1000));
        node.setActor(trim(request.actor(), 100));
        if (StringUtils.hasText(request.mediaType())) {
            if (!MEDIA_TYPES.contains(request.mediaType())) {
                throw new ServiceException("展示形式不支持");
            }
            node.setMediaType(request.mediaType());
        } else if (!StringUtils.hasText(node.getMediaType())) {
            node.setMediaType("TEXT");
        }
        node.setAttachmentIds(trim(request.attachmentIds(), 500));
    }

    private void resort(Long replayId) {
        List<EvalReplayNode> nodes = nodesOf(replayId);
        LocalDateTime previous = null;
        for (int index = 0; index < nodes.size(); index++) {
            EvalReplayNode node = nodes.get(index);
            Integer minutes = previous == null || node.getNodeTime() == null ? null
                    : (int) Duration.between(previous, node.getNodeTime()).toMinutes();
            node.setSortOrder(index + 1);
            node.setDurationMinutes(minutes);
            // 显式 set：首节点时长必须能清空，否则重排后残留旧间隔
            nodeMapper.update(null, new LambdaUpdateWrapper<EvalReplayNode>()
                    .eq(EvalReplayNode::getNodeId, node.getNodeId())
                    .set(EvalReplayNode::getSortOrder, index + 1)
                    .set(EvalReplayNode::getDurationMinutes, minutes));
            if (node.getNodeTime() != null) {
                previous = node.getNodeTime();
            }
        }
    }

    private List<EvalReplayNode> nodesOf(Long replayId) {
        return nodeMapper.selectList(new LambdaQueryWrapper<EvalReplayNode>()
                .eq(EvalReplayNode::getReplayId, replayId)
                .orderByAsc(EvalReplayNode::getNodeTime)
                .orderByAsc(EvalReplayNode::getNodeId));
    }

    private void syncTaskStatus(Long eventId, String replayStatus) {
        EvalTask patch = new EvalTask();
        patch.setReplayStatus(replayStatus);
        // 只同步草稿任务，绝不篡改已确认/已出报告/已归档任务的 replayStatus
        taskMapper.update(patch, new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getEventId, eventId)
                .eq(EvalTask::getStatus, "DRAFT"));
    }

    private boolean editable(EvalTask task) {
        return "DRAFT".equals(task.getStatus())
                && !bizScope.includeChildren()
                && Objects.equals(bizScope.currentOrgId(), task.getOrgId());
    }

    private EvalTask requireTask(Long taskId) {
        EvalTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("评估任务不存在");
        }
        if (!EVENT_TYPES.contains(task.getEvalType()) || task.getEventId() == null) {
            throw new ServiceException("只有处置效果与灾害损失评估需要过程再现");
        }
        bizScope.assertReadable(task.getOrgId());
        return task;
    }

    private EvalTask requireEditableTask(Long taskId) {
        EvalTask task = requireTask(taskId);
        bizScope.assertLocalWrite();
        if (!Objects.equals(bizScope.currentOrgId(), task.getOrgId())) {
            throw new ServiceException("只能维护本机构的过程再现");
        }
        if (!"DRAFT".equals(task.getStatus())) {
            throw new ServiceException("评估任务已确认，不能修改过程再现");
        }
        return task;
    }

    /**
     * 按再现反查可写的评估任务：同一事件下至少有一个草稿任务。
     *
     * @param replay 再现
     */
    private void requireEditableReplay(EvalReplay replay) {
        bizScope.assertLocalWrite();
        if (!Objects.equals(bizScope.currentOrgId(), replay.getOrgId())) {
            throw new ServiceException("只能维护本机构的过程再现");
        }
        if (hasLockedTask(replay.getEventId())) {
            throw new ServiceException("同事件已有已确认或归档的评估任务，共享过程再现已锁定，请先撤回对应任务");
        }
        List<EvalTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getEventId, replay.getEventId())
                .ne(EvalTask::getStatus, "CANCELLED"));
        if (tasks.stream().noneMatch(task -> "DRAFT".equals(task.getStatus()))) {
            throw new ServiceException("评估任务已确认，不能修改过程再现");
        }
        if ("CONFIRMED".equals(replay.getStatus())) {
            throw new ServiceException("过程再现已确认，请先重新打开后再编辑");
        }
    }

    private EvalReplay findByEvent(Long eventId) {
        return replayMapper.selectOne(new LambdaQueryWrapper<EvalReplay>()
                .eq(EvalReplay::getEventId, eventId).last("LIMIT 1"));
    }

    private EvalReplay requireReplay(Long eventId) {
        EvalReplay replay = findByEvent(eventId);
        if (replay == null) {
            throw new ServiceException("请先自动提取事件过程节点");
        }
        return replay;
    }

    private EvalReplay requireReplayById(Long replayId) {
        EvalReplay replay = replayMapper.selectById(replayId);
        if (replay == null) {
            throw new ServiceException("过程再现不存在");
        }
        return replay;
    }

    private EvalReplayNode requireNode(Long nodeId) {
        EvalReplayNode node = nodeMapper.selectById(nodeId);
        if (node == null) {
            throw new ServiceException("再现节点不存在");
        }
        return node;
    }

    private String quantity(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private String trim(String value, int max) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String text = value.strip();
        return text.length() > max ? text.substring(0, max) : text;
    }

    /** 统一走 CsvExportUtils，防公式注入口径全平台一致。 */
    private String safe(String value) {
        return com.jtzn.emergency.common.export.CsvExportUtils.safe(value);
    }
}
