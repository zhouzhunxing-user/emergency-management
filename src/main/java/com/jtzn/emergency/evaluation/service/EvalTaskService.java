package com.jtzn.emergency.evaluation.service;

import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.duty.service.DutyNoticeService;
import com.jtzn.emergency.common.approval.ApprovalCommand;
import com.jtzn.emergency.common.approval.ApprovalPort;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.sequence.BizNoGenerator;
import com.jtzn.emergency.evaluation.calculator.CalcResult;
import com.jtzn.emergency.evaluation.calculator.EvalCalculatorContext;
import com.jtzn.emergency.evaluation.calculator.IndicatorCalculator;
import com.jtzn.emergency.evaluation.entity.EvalIndicator;
import com.jtzn.emergency.evaluation.entity.EvalIndicatorSystem;
import com.jtzn.emergency.evaluation.entity.EvalLossItem;
import com.jtzn.emergency.evaluation.entity.EvalScore;
import com.jtzn.emergency.evaluation.entity.EvalSetting;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalIndicatorMapper;
import com.jtzn.emergency.evaluation.mapper.EvalIndicatorSystemMapper;
import com.jtzn.emergency.evaluation.mapper.EvalLossItemMapper;
import com.jtzn.emergency.evaluation.mapper.EvalScoreMapper;
import com.jtzn.emergency.evaluation.mapper.EvalSettingMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.utils.PageUtils;
import com.jtzn.emergency.visualization.entity.Report;
import com.jtzn.emergency.visualization.mapper.ReportMapper;
import com.jtzn.emergency.visualization.service.ReportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 评估任务：创建、评分、计分、确认、撤回、取消与查询。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EvalTaskService {

    /** 业务时区：统一按北京时间组装单号与截止日期 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");
    private static final Map<String, String> TYPE_LABELS = Map.of(
            "SYSTEM", "应急体系评估", "CAPABILITY", "应急能力评估", "PLAN", "预案评估",
            "EFFECT", "处置效果评估", "LOSS", "灾害损失评估");
    private static final Map<String, String> TYPE_PREFIX = Map.of(
            "SYSTEM", "TX", "CAPABILITY", "NL", "PLAN", "YA", "EFFECT", "XG", "LOSS", "SS");
    private static final Map<String, String> SCORE_TYPE_LABELS = Map.of(
            "MANUAL", "人工打分", "GRADE", "按档位判定", "CHECKLIST", "对照检查", "FORMULA", "自动取数");
    private static final Set<String> EVENT_TYPES = Set.of("EFFECT", "LOSS");

    /** 计入统计、上期对比与预案得分的有效状态：已确认、已出报告、已归档 */
    private static final Set<String> EFFECTIVE_STATUSES = Set.of("CONFIRMED", "REPORTED", "ARCHIVED");

    private final EvalTaskMapper taskMapper;
    private final org.springframework.transaction.PlatformTransactionManager transactionManager;
    private final EvalScoreMapper scoreMapper;
    /** 佐证材料计数与必填校验回查统一附件表。 */
    private final com.jtzn.emergency.common.attachment.mapper.AttachmentMapper attachmentMapper;
    private final EvalIndicatorMapper indicatorMapper;
    private final EvalIndicatorSystemMapper systemMapper;
    private final EvalSettingMapper settingMapper;
    private final PlanDocMapper planDocMapper;
    private final PlanEventMapper eventMapper;
    private final EventOutcomeMapper outcomeMapper;
    private final SysOrgMapper orgMapper;
    private final SysUserMapper userMapper;
    private final EvalScoreEngine scoreEngine;
    private final List<IndicatorCalculator> calculators;
    private final DutyNoticeService noticeService;
    private final CommonTemplateService templateService;
    private final BizScope bizScope;
    private final ObjectMapper objectMapper;
    private final ReportService reportService;
    private final ReportMapper reportMapper;
    private final org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate jdbc;
    private final BizNoGenerator bizNoGenerator;
    private final ApprovalPort approvalPort;
    /** 总览灾害损失聚合：按已核定损失任务汇总全部损失明细金额。 */
    private final EvalLossItemMapper lossItemMapper;
    /** 过程再现回查（可选注入，兼容历史单测构造函数） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.jtzn.emergency.evaluation.mapper.EvalReplayMapper replayMapper;

    public record CreateRequest(String evalType, Long objectId, String period) {
    }

    public record ScoreInput(Long indicatorId, BigDecimal score, Integer manualFlag, String overrideReason,
                             Integer notApplicable, String naReason, String gradeLabel, String targetText,
                             String actualText, String diffText, String evidenceAttachmentIds, String remark) {
    }

    public record ScoreRequest(List<ScoreInput> scores, String conclusion, String problems, String suggestions) {
    }

    public record PageRequest(Integer page, Integer pageSize, String evalType, String status, String period,
                              String objectName, String replayStatus, Boolean overdue, String keyword) {
    }

    // ------------------------------------------------------------------ 查询
    public PageResult<EvalTask> page(PageRequest request) {
        // period 允许传 "2026" 或 "2026年度"，统一归一后精确命中
        String period = normalizePeriod(request.period());
        LambdaQueryWrapper<EvalTask> wrapper = new LambdaQueryWrapper<EvalTask>()
                .in(EvalTask::getOrgId, bizScope.readableOrgIds())
                .eq(EvalTask::getIsHistory, 0)
                .eq(StringUtils.hasText(request.evalType()), EvalTask::getEvalType, request.evalType())
                .eq(StringUtils.hasText(request.status()), EvalTask::getStatus, request.status())
                .ne(!StringUtils.hasText(request.status()), EvalTask::getStatus, "CANCELLED")
                .eq(period != null, EvalTask::getPeriod, period)
                .eq(StringUtils.hasText(request.replayStatus()), EvalTask::getReplayStatus, request.replayStatus())
                .like(StringUtils.hasText(request.objectName()), EvalTask::getObjectName, request.objectName())
                .and(StringUtils.hasText(request.keyword()), w -> w
                        .like(EvalTask::getTitle, request.keyword())
                        .or().like(EvalTask::getTaskNo, request.keyword())
                        .or().like(EvalTask::getObjectName, request.keyword()))
                .orderByDesc(EvalTask::getCreateTime);
        if (Boolean.TRUE.equals(request.overdue())) {
            wrapper.lt(EvalTask::getDeadline, LocalDateTime.now(BUSINESS_ZONE))
                    .eq(EvalTask::getStatus, "DRAFT");
        }
        IPage<EvalTask> page = taskMapper.selectPage(
                PageUtils.createPage(PageUtils.normalizePageNum(request.page()),
                        PageUtils.normalizePageSize(request.pageSize())), wrapper);
        decorateBatch(page.getRecords());
        return PageResult.of(page);
    }

    public Map<String, Object> overview(String period) {
        String normalized = normalizePeriod(period);
        List<EvalTask> rows = taskMapper.selectList(new LambdaQueryWrapper<EvalTask>()
                .in(EvalTask::getOrgId, bizScope.readableOrgIds())
                .eq(EvalTask::getIsHistory, 0)
                .eq(normalized != null, EvalTask::getPeriod, normalized));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", rows.stream().filter(item -> !"CANCELLED".equals(item.getStatus())).count());
        result.put("draft", rows.stream().filter(item -> "DRAFT".equals(item.getStatus())).count());
        result.put("confirmed", rows.stream().filter(item -> "CONFIRMED".equals(item.getStatus())).count());
        result.put("reported", rows.stream().filter(item -> "REPORTED".equals(item.getStatus())).count());
        result.put("cancelled", rows.stream().filter(item -> "CANCELLED".equals(item.getStatus())).count());
        result.put("overdue", rows.stream().filter(this::isOverdue).count());
        Map<String, Long> byType = new LinkedHashMap<>();
        Map<String, BigDecimal> byTypeAvg = new LinkedHashMap<>();
        for (String type : TYPE_LABELS.keySet()) {
            List<EvalTask> typeRows = rows.stream().filter(item -> type.equals(item.getEvalType())).toList();
            byType.put(type, typeRows.stream().filter(item -> !"CANCELLED".equals(item.getStatus())).count());
            List<BigDecimal> scores = typeRows.stream()
                    .filter(item -> EFFECTIVE_STATUSES.contains(item.getStatus()) && item.getTotalScore() != null)
                    .map(EvalTask::getTotalScore).toList();
            byTypeAvg.put(type, average(scores));
        }
        result.put("byType", byType);
        result.put("byTypeAvg", byTypeAvg);
        result.put("avgScore", average(rows.stream()
                .filter(item -> EFFECTIVE_STATUSES.contains(item.getStatus()) && item.getTotalScore() != null)
                .map(EvalTask::getTotalScore).toList()));
        // 灾害损失聚合：全量已核定损失任务数 + 全部损失明细金额合计（万元），与损失明细页口径一致
        List<Long> confirmedLossIds = rows.stream()
                .filter(item -> "LOSS".equals(item.getEvalType()))
                .filter(item -> "CONFIRMED".equals(item.getLossStatus()))
                .filter(item -> !"CANCELLED".equals(item.getStatus()))
                .map(EvalTask::getTaskId)
                .filter(Objects::nonNull)
                .toList();
        result.put("lossConfirmed", (long) confirmedLossIds.size());
        BigDecimal lossTotalAmount = null;
        if (!confirmedLossIds.isEmpty()) {
            List<EvalLossItem> lossItems = lossItemMapper.selectList(new LambdaQueryWrapper<EvalLossItem>()
                    .in(EvalLossItem::getTaskId, confirmedLossIds));
            lossTotalAmount = (lossItems == null ? List.<EvalLossItem>of() : lossItems).stream()
                    .map(EvalLossItem::getAmount)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
        }
        result.put("lossTotalAmount", lossTotalAmount);
        // 事件侧必须与任务侧同口径按周期筛选，否则「应评事件」会把历次年度事件全算进来，
        // 覆盖率分子分母跨期混算，甚至出现超过 100% 的假象
        List<PlanEvent> closed = eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                        .in(PlanEvent::getOrgId, bizScope.readableOrgIds())
                        .eq(PlanEvent::getStatus, "CLOSED")
                        .eq(PlanEvent::getIsHistory, 0)).stream()
                .filter(event -> eventMatchesPeriod(event, normalized))
                .toList();
        Set<Long> closedIds = closed.stream().map(PlanEvent::getEventId).collect(Collectors.toSet());
        Set<Long> withOutcome = closedIds.isEmpty() ? Set.of()
                : outcomeMapper.selectList(new LambdaQueryWrapper<EventOutcome>()
                        .in(EventOutcome::getEventId, closedIds)
                        .eq(EventOutcome::getConfirmed, 1)).stream()
                .map(EventOutcome::getEventId).collect(Collectors.toSet());
        List<PlanEvent> should = closed.stream()
                .filter(event -> withOutcome.contains(event.getEventId()))
                .filter(event -> levelAllowed(event.getLevel(),
                        settingOf(event.getOrgId()).getEffectRequiredLevels()))
                .toList();
        // 覆盖率分子：当期应评事件中已完成有效效果评估的事件数（按 eventId 去重，避免一个事件多条任务把比例冲高）
        List<Long> shouldIds = should.stream().map(PlanEvent::getEventId).toList();
        long confirmedEffect = shouldIds.isEmpty() ? 0L
                : taskMapper.selectList(new LambdaQueryWrapper<EvalTask>()
                        .in(EvalTask::getOrgId, bizScope.readableOrgIds())
                        .eq(EvalTask::getIsHistory, 0)
                        .eq(EvalTask::getEvalType, "EFFECT")
                        .in(EvalTask::getStatus, EFFECTIVE_STATUSES)
                        .in(EvalTask::getEventId, shouldIds)).stream()
                .map(EvalTask::getEventId)
                .filter(Objects::nonNull)
                .distinct()
                .count();
        result.put("closedEvents", closed.size());
        result.put("shouldEvaluate", should.size());
        result.put("confirmedEffect", confirmedEffect);
        result.put("coverageRate", should.isEmpty() ? null
                : BigDecimal.valueOf(confirmedEffect * 100.0 / should.size()).setScale(1, RoundingMode.HALF_UP));
        result.put("orgRankings", orgRankings(rows));
        result.put("improvementSummary", improvementSummary());
        return result;
    }

    /**
     * 分机构评估对比排行：机构名、任务数、完成数、完成率、均分、逾期数，按均分倒序（无分的排后）。
     * <p>
     * 仅本级视图时只有本单位一行；含下级监管视角时自动展开各分机构，供领导红黑榜查看。
     *
     * @param rows 当期任务
     * @return 排行列表
     */
    private List<Map<String, Object>> orgRankings(List<EvalTask> rows) {
        Map<Long, String> names = new LinkedHashMap<>();
        orgMapper.selectList(new LambdaQueryWrapper<SysOrg>()
                        .in(SysOrg::getOrgId, bizScope.readableOrgIds())
                        .orderByAsc(SysOrg::getOrgId))
                .forEach(org -> names.put(org.getOrgId(), org.getOrgName()));
        Map<Long, List<EvalTask>> grouped = rows.stream()
                .filter(item -> item.getOrgId() != null)
                .collect(Collectors.groupingBy(EvalTask::getOrgId, LinkedHashMap::new, Collectors.toList()));
        List<Map<String, Object>> rankings = new ArrayList<>();
        for (Map.Entry<Long, List<EvalTask>> entry : grouped.entrySet()) {
            List<EvalTask> orgRows = entry.getValue();
            long active = orgRows.stream().filter(item -> !"CANCELLED".equals(item.getStatus())).count();
            long done = orgRows.stream().filter(item -> EFFECTIVE_STATUSES.contains(item.getStatus())).count();
            long overdue = orgRows.stream().filter(this::isOverdue).count();
            BigDecimal avg = average(orgRows.stream()
                    .filter(item -> EFFECTIVE_STATUSES.contains(item.getStatus()) && item.getTotalScore() != null)
                    .map(EvalTask::getTotalScore).toList());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("orgId", entry.getKey());
            row.put("orgName", names.getOrDefault(entry.getKey(), "未知机构"));
            row.put("total", active);
            row.put("completed", done);
            row.put("completionRate", active == 0 ? null
                    : BigDecimal.valueOf(done * 100.0 / active).setScale(1, RoundingMode.HALF_UP));
            row.put("avgScore", avg);
            row.put("overdue", overdue);
            rankings.add(row);
        }
        rankings.sort((left, right) -> {
            BigDecimal a = (BigDecimal) left.get("avgScore");
            BigDecimal b = (BigDecimal) right.get("avgScore");
            if (a == null && b == null) {
                return 0;
            }
            if (a == null) {
                return 1;
            }
            if (b == null) {
                return -1;
            }
            return b.compareTo(a);
        });
        return rankings;
    }

    /**
     * 改进整改闭环率：转办保障任务总数、已完成数、闭环率、逾期数。
     *
     * @return 汇总
     */
    private Map<String, Object> improvementSummary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", 0L);
        summary.put("completed", 0L);
        summary.put("closureRate", null);
        summary.put("overdue", 0L);
        List<Long> orgIds = bizScope.readableOrgIds();
        if (orgIds.isEmpty()) {
            return summary;
        }
        try {
            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT COUNT(*) total,"
                            + " SUM(CASE WHEN a.status='COMPLETED' THEN 1 ELSE 0 END) completed,"
                            + " SUM(CASE WHEN a.status IN ('ASSIGNED','IN_PROGRESS','RETURNED','PENDING_ACCEPT')"
                            + "   AND a.due_at IS NOT NULL AND a.due_at < :now THEN 1 ELSE 0 END) overdue"
                            + " FROM emg_eval_improvement i"
                            + " LEFT JOIN emg_duty_assurance_task a ON a.task_id=i.assurance_task_id AND a.deleted=0"
                            + " WHERE i.deleted=0 AND i.org_id IN (:orgIds)",
                    new org.springframework.jdbc.core.namedparam.MapSqlParameterSource("orgIds", orgIds)
                            .addValue("now", LocalDateTime.now(BUSINESS_ZONE)));
            long total = row.get("total") == null ? 0L : ((Number) row.get("total")).longValue();
            long completed = row.get("completed") == null ? 0L : ((Number) row.get("completed")).longValue();
            long overdue = row.get("overdue") == null ? 0L : ((Number) row.get("overdue")).longValue();
            summary.put("total", total);
            summary.put("completed", completed);
            summary.put("overdue", overdue);
            summary.put("closureRate", total == 0 ? null
                    : BigDecimal.valueOf(completed * 100.0 / total).setScale(1, RoundingMode.HALF_UP));
        } catch (RuntimeException ex) {
            // 统计失败不得影响总览主体数据
            return summary;
        }
        return summary;
    }

    private BigDecimal average(List<BigDecimal> values) {
        if (values.isEmpty()) {
            return null;
        }
        return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(values.size()), 1, RoundingMode.HALF_UP);
    }

    public List<Map<String, Object>> objects(String evalType, String keyword) {
        return objects(evalType, keyword, false);
    }

    /**
     * 评估对象候选：事件类对象可在服务端直接排除本机构已评估（非取消）事件，
     * 避免前端在分页列表里过滤导致漏选或重复选。
     *
     * @param evalType         评估类型
     * @param keyword          关键词
     * @param excludeEvaluated 是否排除本机构已评估事件
     * @return 对象候选
     */
    public List<Map<String, Object>> objects(String evalType, String keyword, Boolean excludeEvaluated) {
        String key = keyword == null ? "" : keyword.strip();
        boolean skipEvaluated = EVENT_TYPES.contains(evalType) && Boolean.TRUE.equals(excludeEvaluated);
        Set<Long> evaluatedEventIds = skipEvaluated ? evaluatedEventIds(evalType) : Set.of();
        List<Map<String, Object>> rows = new ArrayList<>();
        if ("SYSTEM".equals(evalType) || "CAPABILITY".equals(evalType)) {
            orgMapper.selectList(new LambdaQueryWrapper<SysOrg>()
                            .in(SysOrg::getOrgId, bizScope.readableOrgIds())
                            .eq(SysOrg::getStatus, 1)
                            .orderByAsc(SysOrg::getOrgId)).stream()
                    .filter(item -> key.isEmpty() || contains(item.getOrgName(), key))
                    .forEach(item -> rows.add(object("ORG", item.getOrgId(), item.getOrgName(), "机构")));
        } else if ("PLAN".equals(evalType)) {
            planDocMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                            .in(PlanDoc::getOrgId, bizScope.readableOrgIds())
                            .eq(PlanDoc::getStatus, "PUBLISHED")
                            .orderByDesc(PlanDoc::getUpdateTime)).stream()
                    .filter(item -> key.isEmpty() || contains(item.getPlanName(), key)
                            || contains(item.getPlanCode(), key))
                    .forEach(item -> rows.add(object("PLAN", item.getPlanId(), item.getPlanName(), item.getPlanCode())));
        } else if (EVENT_TYPES.contains(evalType)) {
            List<PlanEvent> closedEvents = eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                    .in(PlanEvent::getOrgId, bizScope.readableOrgIds())
                    .eq(PlanEvent::getStatus, "CLOSED")
                    .eq(PlanEvent::getIsHistory, 0)
                    .orderByDesc(PlanEvent::getClosedAt));
            closedEvents.stream()
                    .filter(item -> evaluatedEventIds.isEmpty() || !evaluatedEventIds.contains(item.getEventId()))
                    .filter(item -> key.isEmpty() || contains(item.getTitle(), key)
                            || contains(item.getEventNo(), key))
                    .forEach(item -> rows.add(object("EVENT", item.getEventId(), item.getTitle(), item.getEventNo())));
        }
        return rows;
    }

    /**
     * 本机构指定评估类型下已建任务的已评估事件ID（取消任务不计入，可重新发起）。
     *
     * @param evalType 评估类型
     * @return 事件ID集合
     */
    private Set<Long> evaluatedEventIds(String evalType) {
        return taskMapper.selectList(new LambdaQueryWrapper<EvalTask>()
                        .eq(EvalTask::getOrgId, bizScope.currentOrgId())
                        .eq(EvalTask::getEvalType, evalType)
                        .ne(EvalTask::getStatus, "CANCELLED")
                        .isNotNull(EvalTask::getEventId)).stream()
                .map(EvalTask::getEventId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    public Map<String, Object> detail(Long taskId) {
        EvalTask task = requireReadable(taskId);
        decorate(task);
        List<EvalIndicator> dimensions = systemDimensions(task.getIndicatorSystemId());
        List<EvalScore> scores = scoreMapper.selectList(new LambdaQueryWrapper<EvalScore>()
                .eq(EvalScore::getTaskId, taskId));
        Map<Long, EvalScore> byIndicator = scores.stream()
                .collect(Collectors.toMap(EvalScore::getIndicatorId, Function.identity(), (a, b) -> a));
        // 处置效果评估：取事件处置结果，用于「预判或目标 / 实际 / 差异」三列兜底回显
        EventOutcome outcome = "EFFECT".equals(task.getEvalType()) && task.getEventId() != null
                ? outcomeMapper.selectOne(new LambdaQueryWrapper<EventOutcome>()
                        .eq(EventOutcome::getEventId, task.getEventId()).last("LIMIT 1"))
                : null;
        List<Map<String, Object>> dimensionsView = new ArrayList<>();
        for (EvalIndicator dimension : dimensions) {
            Map<String, Object> row = node(dimension);
            List<Map<String, Object>> children = new ArrayList<>();
            for (EvalIndicator indicator : safeChildren(dimension)) {
                Map<String, Object> child = node(indicator);
                EvalScore score = byIndicator.get(indicator.getIndicatorId());
                // 存量空白项兜底回显；用户已保存的值不覆盖
                fillOutcomeComparison(indicator, score, outcome, task);
                child.put("score", score);
                children.add(child);
            }
            row.put("children", children);
            dimensionsView.add(row);
        }
        // 佐证材料计数：供前端按钮展示「佐证材料（n）」
        Map<Long, Long> evidenceCounts = evidenceCounts(scores);
        for (EvalScore score : scores) {
            score.setEvidenceCount(evidenceCounts.getOrDefault(score.getScoreId(), 0L).intValue());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("task", task);
        result.put("dimensions", dimensionsView);
        result.put("scores", scores);
        // 处置效果评估附处置结果，供预判对比预填展示
        if ("EFFECT".equals(task.getEvalType()) && task.getEventId() != null) {
            result.put("outcome", outcome);
        }
        // 只读视图（含下级）与跨机构一律不可编辑
        result.put("editable", "DRAFT".equals(task.getStatus()) && !bizScope.includeChildren()
                && Objects.equals(bizScope.currentOrgId(), task.getOrgId()));
        return result;
    }

    /**
     * 批量统计评分的佐证材料数量。
     *
     * @param scores 评分列表
     * @return scoreId -> 附件数
     */
    private Map<Long, Long> evidenceCounts(List<EvalScore> scores) {
        List<Long> scoreIds = scores.stream().map(EvalScore::getScoreId).filter(Objects::nonNull).toList();
        if (scoreIds.isEmpty()) {
            return Map.of();
        }
        List<com.jtzn.emergency.common.attachment.entity.Attachment> rows =
                attachmentMapper.selectList(new LambdaQueryWrapper<com.jtzn.emergency.common.attachment.entity.Attachment>()
                        .eq(com.jtzn.emergency.common.attachment.entity.Attachment::getBizType, "EVAL_EVIDENCE")
                        .in(com.jtzn.emergency.common.attachment.entity.Attachment::getBizId, scoreIds));
        return rows.stream().collect(Collectors.groupingBy(
                com.jtzn.emergency.common.attachment.entity.Attachment::getBizId, Collectors.counting()));
    }

    public Map<String, Object> previous(Long taskId) {
        EvalTask task = requireReadable(taskId);
        EvalTask previous = taskMapper.selectOne(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getOrgId, task.getOrgId())
                .eq(EvalTask::getEvalType, task.getEvalType())
                .eq(EvalTask::getObjectType, task.getObjectType())
                .eq(EvalTask::getObjectId, task.getObjectId())
                .in(EvalTask::getStatus, EFFECTIVE_STATUSES)
                .eq(EvalTask::getIsHistory, 0)
                .ne(EvalTask::getTaskId, taskId)
                .orderByDesc(EvalTask::getConfirmedAt)
                .last("LIMIT 1"));
        if (previous == null) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("task", previous);
        result.put("scores", scoreMapper.selectList(new LambdaQueryWrapper<EvalScore>()
                .eq(EvalScore::getTaskId, previous.getTaskId())));
        return result;
    }

    public BigDecimal planScore(Long planId) {
        // 先校验预案存在且在当前可读范围，防止跨机构按 planId 探得分（IDOR）
        PlanDoc plan = planId == null ? null : planDocMapper.selectById(planId);
        if (plan == null || !bizScope.readableOrgIds().contains(plan.getOrgId())) {
            throw new ServiceException("预案不存在或不在当前范围");
        }
        EvalTask task = taskMapper.selectOne(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getEvalType, "PLAN")
                .eq(EvalTask::getPlanId, planId)
                .eq(EvalTask::getIsHistory, 0)
                .in(EvalTask::getStatus, EFFECTIVE_STATUSES)
                .in(EvalTask::getOrgId, bizScope.readableOrgIds())
                .orderByDesc(EvalTask::getConfirmedAt)
                .last("LIMIT 1"));
        return task == null ? null : task.getTotalScore();
    }

    /**
     * 预案关联的处置事件，用于预案评估页面的关联事件列表。
     *
     * @param planId 预案ID
     * @return 事件
     */
    public List<PlanEvent> planEvents(Long planId) {
        return planEvents(planId, null);
    }

    /**
     * 预案关联的处置事件：传评估期间时按半开区间 [start, end+1) 过滤发生时间，
     * 与预案自动算分指标口径一致，并排除历史导入与作废事件。
     *
     * @param planId 预案ID
     * @param period 评估期间（可空）
     * @return 事件列表
     */
    public List<PlanEvent> planEvents(Long planId, String period) {
        PlanDoc plan = planDocMapper.selectById(planId);
        if (plan == null) {
            throw new ServiceException("预案不存在");
        }
        bizScope.assertReadable(plan.getOrgId());
        LocalDateTime[] bounds = periodBounds(period);
        return eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                .in(PlanEvent::getOrgId, bizScope.readableOrgIds())
                .eq(PlanEvent::getLinkedPlanId, planId)
                .eq(PlanEvent::getIsHistory, 0)
                .ne(PlanEvent::getStatus, "CANCELED")
                .ge(bounds != null, PlanEvent::getOccurredAt, bounds == null ? null : bounds[0])
                .lt(bounds != null, PlanEvent::getOccurredAt, bounds == null ? null : bounds[1])
                .orderByDesc(PlanEvent::getOccurredAt)
                .last("LIMIT 50"));
    }

    /**
     * 将评估期间文案解析为半开时间区间 [start, endExclusive)，
     * 支持年度、半年、季度口径；无法识别或为空时返回 null。
     */
    private LocalDateTime[] periodBounds(String period) {
        String normalized = normalizePeriod(period);
        if (normalized == null) {
            return null;
        }
        java.util.regex.Matcher yearMatcher = java.util.regex.Pattern.compile("^(\\d{4})").matcher(normalized);
        if (!yearMatcher.find()) {
            return null;
        }
        int year = Integer.parseInt(yearMatcher.group(1));
        LocalDate start;
        LocalDate end;
        if (normalized.equals(year + "年度")) {
            start = LocalDate.of(year, 1, 1);
            end = LocalDate.of(year, 12, 31);
        } else if (normalized.equals(year + "年上半年")) {
            start = LocalDate.of(year, 1, 1);
            end = LocalDate.of(year, 6, 30);
        } else if (normalized.equals(year + "年下半年")) {
            start = LocalDate.of(year, 7, 1);
            end = LocalDate.of(year, 12, 31);
        } else if (normalized.equals(year + "年第一季度")) {
            start = LocalDate.of(year, 1, 1);
            end = LocalDate.of(year, 3, 31);
        } else if (normalized.equals(year + "年第二季度")) {
            start = LocalDate.of(year, 4, 1);
            end = LocalDate.of(year, 6, 30);
        } else if (normalized.equals(year + "年第三季度")) {
            start = LocalDate.of(year, 7, 1);
            end = LocalDate.of(year, 9, 30);
        } else if (normalized.equals(year + "年第四季度")) {
            start = LocalDate.of(year, 10, 1);
            end = LocalDate.of(year, 12, 31);
        } else {
            return null;
        }
        return new LocalDateTime[]{start.atStartOfDay(), end.plusDays(1).atStartOfDay()};
    }

    // ------------------------------------------------------------------ 创建
    @Transactional(rollbackFor = Exception.class)
    public Long create(CreateRequest request) {
        bizScope.assertLocalWrite();
        if (!StringUtils.hasText(request.evalType()) || !TYPE_LABELS.containsKey(request.evalType())) {
            throw new ServiceException("评估类型不支持");
        }
        if (EVENT_TYPES.contains(request.evalType())) {
            Long orgId = bizScope.currentOrgId();
            if (request.objectId() == null) {
                throw new ServiceException("请选择已闭环事件");
            }
            PlanEvent event = eventMapper.selectById(request.objectId());
            if (event == null || !Objects.equals(orgId, event.getOrgId())) {
                throw new ServiceException("事件不存在或不属于本机构");
            }
            if (!"CLOSED".equals(event.getStatus())) {
                throw new ServiceException("仅已闭环事件可发起评估任务");
            }
            long exists = taskMapper.selectCount(new LambdaQueryWrapper<EvalTask>()
                    .eq(EvalTask::getEventId, event.getEventId())
                    .eq(EvalTask::getEvalType, request.evalType())
                    .ne(EvalTask::getStatus, "CANCELLED"));
            if (exists > 0) {
                throw new ServiceException("该事件已存在同类型评估任务，无需重复创建");
            }
            EvalSetting setting = settingOf(orgId);
            LocalDateTime deadline = event.getClosedAt() == null ? null
                    : event.getClosedAt().plusDays(setting.getEvalDeadlineDays());
            // 事件任务期间统一写「YYYY年度」，不再留空导致总览与防重口径分裂
            EvalTask task = newTask(request.evalType(), orgId, "EVENT", event.getEventId(), event.getTitle(),
                    eventPeriod(event), null, event.getEventId(), deadline, setting);
            task.setTitle(truncate(TYPE_LABELS.get(request.evalType()) + " · " + event.getTitle(), 200));
            task.setEvaluatorId(bizScope.userId());
            task.setEvaluatorName(userName());
            taskMapper.insert(task);
            initializeScores(task);
            notifyCreated(task);
            // 同步补齐另一类事件评估任务（处置效果 <-> 灾害损失），保证三处事件评估视图一致
            String siblingType = "EFFECT".equals(request.evalType()) ? "LOSS" : "EFFECT";
            long siblingExists = taskMapper.selectCount(new LambdaQueryWrapper<EvalTask>()
                    .eq(EvalTask::getEventId, event.getEventId())
                    .eq(EvalTask::getEvalType, siblingType)
                    .ne(EvalTask::getStatus, "CANCELLED"));
            if (siblingExists == 0) {
                EvalTask sibling = newTask(siblingType, orgId, "EVENT", event.getEventId(), event.getTitle(),
                        eventPeriod(event), null, event.getEventId(), deadline, setting);
                sibling.setTitle(truncate(TYPE_LABELS.get(siblingType) + " · " + event.getTitle(), 200));
                sibling.setEvaluatorId(bizScope.userId());
                sibling.setEvaluatorName(userName());
                taskMapper.insert(sibling);
                initializeScores(sibling);
                notifyCreated(sibling);
            }
            return task.getTaskId();
        }
        Long orgId = bizScope.currentOrgId();
        String objectType;
        Long objectId;
        String objectName;
        Long planId = null;
        if ("PLAN".equals(request.evalType())) {
            PlanDoc plan = planDocMapper.selectById(request.objectId());
            if (plan == null || !Objects.equals(orgId, plan.getOrgId())) {
                throw new ServiceException("预案不存在或不属于本机构");
            }
            if (!"PUBLISHED".equals(plan.getStatus())) {
                throw new ServiceException("只能评估已发布的预案");
            }
            objectType = "PLAN";
            objectId = plan.getPlanId();
            objectName = plan.getPlanName();
            planId = plan.getPlanId();
        } else {
            SysOrg org = orgMapper.selectById(request.objectId() == null ? orgId : request.objectId());
            if (org == null || !Objects.equals(orgId, org.getOrgId())) {
                throw new ServiceException("只能评估本机构");
            }
            objectType = "ORG";
            objectId = orgId;
            objectName = org.getOrgName();
        }
        EvalSetting setting = settingOf(orgId);
        String period = normalizePeriod(request.period());
        if (period == null) {
            period = currentPeriod(setting.getCycleType());
        }
        long exists = taskMapper.selectCount(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getOrgId, orgId)
                .eq(EvalTask::getEvalType, request.evalType())
                .eq(EvalTask::getObjectType, objectType)
                .eq(EvalTask::getObjectId, objectId)
                .eq(EvalTask::getPeriod, period)
                .ne(EvalTask::getStatus, "CANCELLED"));
        if (exists > 0) {
            throw new ServiceException("同一对象在同一期间的评估任务已存在");
        }
        EvalTask task = newTask(request.evalType(), orgId, objectType, objectId, objectName, period,
                planId, null, null, setting);
        task.setEvaluatorId(bizScope.userId());
        task.setEvaluatorName(userName());
        task.setPrevTaskId(findPrevTaskId(task));
        taskMapper.insert(task);
        initializeScores(task);
        notifyCreated(task);
        return task.getTaskId();
    }

    /**
     * 事件闭环后创建处置效果与灾害损失评估任务，异常只记录不抛出。
     *
     * @param eventId 事件ID
     */
    public void createEventTasks(Long eventId) {
        PlanEvent event = eventMapper.selectById(eventId);
        if (event == null) {
            return;
        }
        EvalSetting setting = settingOf(event.getOrgId());
        LocalDateTime deadline = event.getClosedAt() == null ? null
                : event.getClosedAt().plusDays(setting.getEvalDeadlineDays());
        // 两类任务各自独立子事务，任一方异常只记日志，不连带回滚另一方
        if (levelAllowed(event.getLevel(), setting.getEffectRequiredLevels())) {
            runIndependent("EFFECT", event.getEventId(), () -> createEventTask("EFFECT", event, deadline, setting));
        }
        if (levelAllowed(event.getLevel(), setting.getLossRequiredLevels())) {
            runIndependent("LOSS", event.getEventId(), () -> createEventTask("LOSS", event, deadline, setting));
        }
    }

    /**
     * 在独立 REQUIRES_NEW 事务中执行，失败只记录日志。
     *
     * @param type    评估类型
     * @param eventId 事件ID
     * @param action  业务动作
     */
    private void runIndependent(String type, Long eventId, Runnable action) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            template.executeWithoutResult(status -> action.run());
        } catch (RuntimeException ex) {
            log.error("事件闭环评估任务创建失败：type={}，eventId={}", type, eventId, ex);
        }
    }

    private void createEventTask(String type, PlanEvent event, LocalDateTime deadline, EvalSetting setting) {
        long exists = taskMapper.selectCount(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getEventId, event.getEventId())
                .eq(EvalTask::getEvalType, type)
                .ne(EvalTask::getStatus, "CANCELLED"));
        if (exists > 0) {
            return;
        }
        EvalTask task = newTask(type, event.getOrgId(), "EVENT", event.getEventId(), event.getTitle(),
                eventPeriod(event), null, event.getEventId(), deadline, setting);
        task.setTitle(truncate(TYPE_LABELS.get(type) + " · " + event.getTitle(), 200));
        taskMapper.insert(task);
        initializeScores(task);
        notifyCreated(task);
    }

    private EvalTask newTask(String type, Long orgId, String objectType, Long objectId, String objectName,
                             String period, Long planId, Long eventId, LocalDateTime deadline, EvalSetting setting) {
        EvalTask task = new EvalTask();
        task.setTaskNo(nextTaskNo(type));
        task.setEvalType(type);
        task.setOrgId(orgId);
        task.setObjectType(objectType);
        task.setObjectId(objectId);
        task.setObjectName(truncate(objectName, 200));
        task.setPeriod(period);
        task.setPlanId(planId);
        task.setEventId(eventId);
        task.setTitle(truncate(TYPE_LABELS.get(type) + " · " + objectName
                + (StringUtils.hasText(period) ? "（" + period + "）" : ""), 200));
        task.setStatus("DRAFT");
        task.setReplayStatus(EVENT_TYPES.contains(type) ? "NONE" : "NOT_REQUIRED");
        EvalIndicatorSystem system = resolveSystem(type, orgId);
        task.setIndicatorSystemId(system == null ? null : system.getSystemId());
        task.setDeadline(deadline);
        task.setCostStatus("NONE");
        task.setLossStatus("NONE");
        if (!EVENT_TYPES.contains(type) && system == null) {
            throw new ServiceException("没有可用的已发布指标体系，请先在业务配置中发布");
        }
        return task;
    }

    private Long findPrevTaskId(EvalTask task) {
        EvalTask previous = taskMapper.selectOne(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getOrgId, task.getOrgId())
                .eq(EvalTask::getEvalType, task.getEvalType())
                .eq(EvalTask::getObjectType, task.getObjectType())
                .eq(EvalTask::getObjectId, task.getObjectId())
                .in(EvalTask::getStatus, EFFECTIVE_STATUSES)
                .eq(EvalTask::getIsHistory, 0)
                .orderByDesc(EvalTask::getConfirmedAt)
                .last("LIMIT 1"));
        return previous == null ? null : previous.getTaskId();
    }

    private void initializeScores(EvalTask task) {
        if (task.getIndicatorSystemId() == null) {
            return;
        }
        List<EvalIndicator> dimensions = systemDimensions(task.getIndicatorSystemId());
        Map<String, IndicatorCalculator> byCode = calculatorMap();
        EvalCalculatorContext context = new EvalCalculatorContext(task.getOrgId(), task.getEventId(),
                task.getPlanId(), task.getPeriod());
        EventOutcome outcome = "EFFECT".equals(task.getEvalType()) && task.getEventId() != null
                ? outcomeMapper.selectOne(new LambdaQueryWrapper<EventOutcome>()
                        .eq(EventOutcome::getEventId, task.getEventId()).last("LIMIT 1"))
                : null;
        for (EvalIndicator dimension : dimensions) {
            for (EvalIndicator indicator : safeChildren(dimension)) {
                EvalScore score = new EvalScore();
                score.setTaskId(task.getTaskId());
                score.setIndicatorId(indicator.getIndicatorId());
                score.setManualFlag(0);
                score.setNotApplicable(0);
                // 处置效果评估：新任务落库时即按事件处置结果预填三列对比
                fillOutcomeComparison(indicator, score, outcome, task);
                if ("FORMULA".equals(indicator.getScoreType()) && indicator.getCalcCode() != null) {
                    IndicatorCalculator calculator = byCode.get(indicator.getCalcCode());
                    if (calculator != null) {
                        CalcResult result = calculator.calculate(context);
                        score.setAutoValueText(result.valueText());
                        if (result.hasData()) {
                            score.setAutoScore(scoreEngine.normalizeScore(result.score()));
                            score.setScore(score.getAutoScore());
                        }
                    }
                }
                scoreMapper.insert(score);
            }
        }
        recalculate(task, dimensions, null);
    }

    /**
     * 处置效果评估：按事件处置结果预填「预判或目标 / 实际 / 差异」三列。
     * 仅填充空白项，绝不覆盖用户已手工保存的内容。
     *
     * @param indicator 指标
     * @param score     评分行（可为空）
     * @param outcome   事件处置结果（可为空）
     * @param task      评估任务
     */
    private void fillOutcomeComparison(EvalIndicator indicator, EvalScore score, EventOutcome outcome,
                                       EvalTask task) {
        if (indicator == null || score == null || outcome == null || task == null
                || !"EFFECT".equals(task.getEvalType())) {
            return;
        }
        String name = indicator.getIndicatorName() == null ? "" : indicator.getIndicatorName();
        String calcCode = indicator.getCalcCode() == null ? "" : indicator.getCalcCode();
        String target = null;
        String actual = null;
        String diff = null;
        if (name.contains("原因")) {
            target = plainText(outcome.getCauseJudged());
            actual = plainText(outcome.getCauseInvestigated());
            diff = compareText(outcome.getCauseJudged(), outcome.getCauseInvestigated());
        } else if ("ARRIVE_PUNCTUALITY".equals(calcCode) || name.contains("及时性")) {
            Integer targetMinutes = outcome.getTargetArriveMinutes();
            Long actualMinutes = arriveMinutes(outcome);
            target = targetMinutes == null ? null : "到场时限 " + targetMinutes + " 分钟";
            actual = actualMinutes == null ? null : "实际到场 " + actualMinutes + " 分钟";
            if (targetMinutes != null && actualMinutes != null) {
                long delta = targetMinutes - actualMinutes;
                diff = delta >= 0 ? "提前 " + delta + " 分钟" : "超时 " + Math.abs(delta) + " 分钟";
            }
        } else if (name.contains("趋势")) {
            target = plainText(outcome.getTrendForecast());
            actual = plainText(outcome.getTrendActual());
            diff = compareText(outcome.getTrendForecast(), outcome.getTrendActual());
        } else if (name.contains("监控")) {
            Integer before = outcome.getMonitoredBefore();
            String during = monitoredDuringText(outcome.getMonitoredDuring());
            target = "事前提前预警，事中现场数据支撑";
            if (before != null || during != null) {
                actual = "事前预警：" + (Integer.valueOf(1).equals(before) ? "是" : "否")
                        + "；事中数据支撑：" + (during == null ? "—" : during);
                diff = Integer.valueOf(1).equals(before) && "充分".equals(during)
                        ? "符合要求" : "存在差距";
            }
        } else if (name.contains("次生灾害")) {
            target = plainText(outcome.getSecondaryForecast());
            actual = plainText(outcome.getSecondaryActual());
            diff = compareText(outcome.getSecondaryForecast(), outcome.getSecondaryActual());
        }
        if (target == null && actual == null && diff == null) {
            return;
        }
        if (!StringUtils.hasText(score.getTargetText()) && target != null) {
            score.setTargetText(target);
        }
        if (!StringUtils.hasText(score.getActualText()) && actual != null) {
            score.setActualText(actual);
        }
        if (!StringUtils.hasText(score.getDiffText()) && diff != null) {
            score.setDiffText(diff);
        }
    }

    /** 实际到场分钟数：上报时间 → 到场时间，缺失或异常时返回 null。 */
    private Long arriveMinutes(EventOutcome outcome) {
        if (outcome.getReportedAt() == null || outcome.getArrivedAt() == null) {
            return null;
        }
        long minutes = Duration.between(outcome.getReportedAt(), outcome.getArrivedAt()).toMinutes();
        return minutes < 0 ? 0L : minutes;
    }

    private String monitoredDuringText(String during) {
        if (!StringUtils.hasText(during)) {
            return null;
        }
        return switch (during) {
            case "FULL" -> "充分";
            case "PART" -> "部分";
            case "NONE" -> "无";
            default -> during;
        };
    }

    private String plainText(String text) {
        return StringUtils.hasText(text) ? text.trim() : null;
    }

    private String compareText(String forecast, String actual) {
        if (!StringUtils.hasText(forecast) || !StringUtils.hasText(actual)) {
            return null;
        }
        String normA = forecast.replaceAll("[\\s，。；：、,.!?;:！（）()“”\"']+", "");
        String normB = actual.replaceAll("[\\s，。；：、,.!?;:！（）()“”\"']+", "");
        if (normA.isEmpty() || normB.isEmpty()) {
            return null;
        }
        return (normA.equals(normB) || normA.contains(normB) || normB.contains(normA))
                ? "判断一致" : "判断存在差异";
    }

    // ------------------------------------------------------------------ 评分
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> calculate(Long taskId) {
        EvalTask task = requireWritableTask(taskId);
        List<EvalIndicator> dimensions = systemDimensions(task.getIndicatorSystemId());
        List<EvalScore> scores = scoreMapper.selectList(new LambdaQueryWrapper<EvalScore>()
                .eq(EvalScore::getTaskId, taskId));
        Map<Long, EvalScore> byIndicator = scores.stream()
                .collect(Collectors.toMap(EvalScore::getIndicatorId, Function.identity(), (a, b) -> a));
        Map<String, IndicatorCalculator> byCode = calculatorMap();
        EvalCalculatorContext context = new EvalCalculatorContext(task.getOrgId(), task.getEventId(),
                task.getPlanId(), task.getPeriod());
        for (EvalIndicator dimension : dimensions) {
            for (EvalIndicator indicator : safeChildren(dimension)) {
                if (!"FORMULA".equals(indicator.getScoreType()) || indicator.getCalcCode() == null) {
                    continue;
                }
                IndicatorCalculator calculator = byCode.get(indicator.getCalcCode());
                EvalScore score = byIndicator.get(indicator.getIndicatorId());
                if (calculator == null || score == null) {
                    continue;
                }
                CalcResult result = calculator.calculate(context);
                boolean recalcScore = !Integer.valueOf(1).equals(score.getManualFlag());
                // 显式 set：自动取数无数据时能真正把旧值与旧得分清空
                scoreMapper.update(null, new LambdaUpdateWrapper<EvalScore>()
                        .eq(EvalScore::getScoreId, score.getScoreId())
                        .set(EvalScore::getAutoValueText, result.valueText())
                        .set(EvalScore::getAutoScore,
                                result.hasData() ? scoreEngine.normalizeScore(result.score()) : null)
                        .set(recalcScore, EvalScore::getScore,
                                result.hasData() ? scoreEngine.normalizeScore(result.score()) : null));
            }
        }
        // 直接改库未同步内存对象，必须传 null 重读最新分，否则总分用旧值
        recalculate(task, dimensions, null);
        return detail(taskId);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> saveScores(Long taskId, ScoreRequest request) {
        EvalTask task = requireWritableTask(taskId);
        List<EvalIndicator> dimensions = systemDimensions(task.getIndicatorSystemId());
        Map<Long, EvalIndicator> indicators = new HashMap<>();
        dimensions.forEach(dimension -> safeChildren(dimension)
                .forEach(indicator -> indicators.put(indicator.getIndicatorId(), indicator)));
        if (request.scores() != null) {
            for (ScoreInput input : request.scores()) {
                EvalIndicator indicator = indicators.get(input.indicatorId());
                if (indicator == null) {
                    continue;
                }
                EvalScore score = scoreMapper.selectOne(new LambdaQueryWrapper<EvalScore>()
                        .eq(EvalScore::getTaskId, taskId)
                        .eq(EvalScore::getIndicatorId, input.indicatorId())
                        .last("LIMIT 1"));
                if (score == null) {
                    score = new EvalScore();
                    score.setTaskId(taskId);
                    score.setIndicatorId(input.indicatorId());
                }
                applyScore(score, indicator, input);
                if (score.getScoreId() == null) {
                    scoreMapper.insert(score);
                } else {
                    // 显式 set 全列：标不适用清旧得分、取消不适用清理由、恢复自动清覆盖理由都能落库
                    scoreMapper.update(null, new LambdaUpdateWrapper<EvalScore>()
                            .eq(EvalScore::getScoreId, score.getScoreId())
                            .set(EvalScore::getTargetText, score.getTargetText())
                            .set(EvalScore::getActualText, score.getActualText())
                            .set(EvalScore::getDiffText, score.getDiffText())
                            .set(EvalScore::getEvidenceAttachmentIds, score.getEvidenceAttachmentIds())
                            .set(EvalScore::getRemark, score.getRemark())
                            .set(EvalScore::getGradeLabel, score.getGradeLabel())
                            .set(EvalScore::getNotApplicable, score.getNotApplicable())
                            .set(EvalScore::getNaReason, score.getNaReason())
                            .set(EvalScore::getManualFlag, score.getManualFlag())
                            .set(EvalScore::getOverrideReason, score.getOverrideReason())
                            .set(EvalScore::getScore, score.getScore()));
                }
            }
        }
        if (request.conclusion() != null) {
            task.setConclusion(request.conclusion());
        }
        if (request.problems() != null) {
            task.setProblems(request.problems());
        }
        if (request.suggestions() != null) {
            task.setSuggestions(request.suggestions());
        }
        task.setEvaluatorId(bizScope.userId());
        task.setEvaluatorName(userName());
        task.setEvaluatedAt(LocalDateTime.now(BUSINESS_ZONE));
        // 结论/问题/建议显式 set，保证清空文本能真正落库
        taskMapper.update(null, new LambdaUpdateWrapper<EvalTask>()
                .eq(EvalTask::getTaskId, taskId)
                .set(EvalTask::getConclusion, task.getConclusion())
                .set(EvalTask::getProblems, task.getProblems())
                .set(EvalTask::getSuggestions, task.getSuggestions())
                .set(EvalTask::getEvaluatorId, task.getEvaluatorId())
                .set(EvalTask::getEvaluatorName, task.getEvaluatorName())
                .set(EvalTask::getEvaluatedAt, task.getEvaluatedAt()));
        recalculate(task, dimensions, null);
        return detail(taskId);
    }

    private void applyScore(EvalScore score, EvalIndicator indicator, ScoreInput input) {
        // 全部 varchar 列统一安全截断，避免超长文本触发 SQL 500
        score.setTargetText(trimTo(input.targetText(), 500));
        score.setActualText(trimTo(input.actualText(), 500));
        score.setDiffText(trimTo(input.diffText(), 500));
        score.setEvidenceAttachmentIds(trimTo(input.evidenceAttachmentIds(), 500));
        score.setRemark(trimTo(input.remark(), 500));
        score.setGradeLabel(trimTo(input.gradeLabel(), 50));
        boolean notApplicable = Integer.valueOf(1).equals(input.notApplicable());
        score.setNotApplicable(notApplicable ? 1 : 0);
        if (notApplicable) {
            if (!StringUtils.hasText(input.naReason())) {
                throw new ServiceException("指标“" + indicator.getIndicatorName() + "”标记为不适用时必须填写理由");
            }
            score.setNaReason(trimTo(input.naReason(), 500));
            score.setScore(null);
            score.setManualFlag(0);
            score.setGradeLabel(null);
            return;
        }
        score.setNaReason(null);
        BigDecimal value = input.score();
        if (value == null && StringUtils.hasText(input.gradeLabel())) {
            value = scoreOfLabel(indicator.getGradeOptions(), input.gradeLabel());
        }
        if (Integer.valueOf(1).equals(input.manualFlag())) {
            if ("FORMULA".equals(indicator.getScoreType()) && score.getAutoScore() != null
                    && !StringUtils.hasText(input.overrideReason())) {
                throw new ServiceException("自动取数指标改为人工打分时必须填写理由");
            }
            score.setManualFlag(1);
            score.setOverrideReason(trimTo(input.overrideReason(), 500));
        } else {
            score.setManualFlag(0);
            score.setOverrideReason(null);
        }
        score.setScore(scoreEngine.normalizeScore(value));
    }

    private BigDecimal scoreOfLabel(String gradeOptions, String label) {
        if (!StringUtils.hasText(gradeOptions)) {
            return null;
        }
        try {
            List<Map<String, Object>> options = objectMapper.readValue(gradeOptions, List.class);
            for (Map<String, Object> option : options) {
                if (label.equals(String.valueOf(option.get("name")))) {
                    Object score = option.get("score");
                    return score == null ? null : new BigDecimal(String.valueOf(score));
                }
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    // ------------------------------------------------------------------ 状态
    @Transactional(rollbackFor = Exception.class)
    public void confirm(Long taskId) {
        EvalTask task = requireWritableTask(taskId);
        List<EvalIndicator> dimensions = systemDimensions(task.getIndicatorSystemId());
        List<EvalScore> scores = scoreMapper.selectList(new LambdaQueryWrapper<EvalScore>()
                .eq(EvalScore::getTaskId, taskId));
        if (dimensions.isEmpty() && scores.isEmpty() && !"LOSS".equals(task.getEvalType())) {
            throw new ServiceException("评估任务还没有评分");
        }
        // 拦截「全部未评/全部不适用」：至少保留一项有效计分指标，否则总分与等级无意义
        if (!"LOSS".equals(task.getEvalType()) && !dimensions.isEmpty()) {
            long scored = dimensions.stream()
                    .filter(dimension -> dimension.getWeight() == null
                            || dimension.getWeight().signum() > 0)
                    .flatMap(dimension -> safeChildren(dimension).stream())
                    .filter(indicator -> indicator.getWeight() != null && indicator.getWeight().signum() > 0)
                    .filter(indicator -> {
                        EvalScore score = scores.stream()
                                .filter(item -> indicator.getIndicatorId().equals(item.getIndicatorId()))
                                .findFirst().orElse(null);
                        return score != null && !Integer.valueOf(1).equals(score.getNotApplicable())
                                && score.getScore() != null;
                    })
                    .count();
            if (scored == 0) {
                throw new ServiceException("至少需要保留一项有效计分指标，不能全部标记为不适用");
            }
        }
        // 拦截缺必填佐证：evidenceRequired = 1 且未标记不适用时必须已有附件
        for (EvalIndicator dimension : dimensions) {
            for (EvalIndicator indicator : safeChildren(dimension)) {
                if (!Integer.valueOf(1).equals(indicator.getEvidenceRequired())) {
                    continue;
                }
                EvalScore score = scores.stream()
                        .filter(item -> indicator.getIndicatorId().equals(item.getIndicatorId()))
                        .findFirst().orElse(null);
                if (score == null || Integer.valueOf(1).equals(score.getNotApplicable())) {
                    continue;
                }
                Long count = attachmentMapper.selectCount(
                        new LambdaQueryWrapper<com.jtzn.emergency.common.attachment.entity.Attachment>()
                                .eq(com.jtzn.emergency.common.attachment.entity.Attachment::getBizType,
                                        "EVAL_EVIDENCE")
                                .eq(com.jtzn.emergency.common.attachment.entity.Attachment::getBizId,
                                        score.getScoreId()));
                if (count == 0) {
                    throw new ServiceException("指标「" + indicator.getIndicatorName()
                            + "」要求上传佐证材料，请上传后再确认");
                }
            }
        }
        if (!"LOSS".equals(task.getEvalType()) && !StringUtils.hasText(task.getConclusion())) {
            throw new ServiceException("请填写评估结论后再确认");
        }
        recalculate(task, dimensions, null);
        EvalTask latest = taskMapper.selectById(taskId);
        task.setHarmLevel("PLAN".equals(task.getEvalType())
                ? scoreEngine.harmLevel(dimensions, scores.stream().collect(Collectors.toMap(
                EvalScore::getIndicatorId, Function.identity(), (a, b) -> a))) : null);
        task.setStatus("CONFIRMED");
        task.setConfirmedBy(bizScope.userId());
        task.setConfirmedAt(LocalDateTime.now(BUSINESS_ZONE));
        // 整单确认：灾害损失任务同步置位成本与损失已核定，兼容评估总览统计口径
        boolean isLoss = "LOSS".equals(task.getEvalType());
        if (isLoss) {
            task.setCostStatus("CONFIRMED");
            task.setLossStatus("CONFIRMED");
        }
        // CAS：并发下已被他人撤回/取消时直接失败，不覆盖他人状态
        int updated = taskMapper.update(null, new LambdaUpdateWrapper<EvalTask>()
                .eq(EvalTask::getTaskId, taskId)
                .eq(EvalTask::getStatus, "DRAFT")
                .set(EvalTask::getStatus, "CONFIRMED")
                .set(EvalTask::getConfirmedBy, task.getConfirmedBy())
                .set(EvalTask::getConfirmedAt, task.getConfirmedAt())
                .set(EvalTask::getHarmLevel, task.getHarmLevel())
                .set(isLoss, EvalTask::getCostStatus, "CONFIRMED")
                .set(isLoss, EvalTask::getLossStatus, "CONFIRMED"));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        writeEvalApproval(task, "APPROVE", "DRAFT", "CONFIRMED", null);
        if ("PLAN".equals(task.getEvalType()) && latest.getTotalScore() != null) {
            notifyPlanLowScore(task);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long taskId) {
        EvalTask task = requireLocalTask(taskId);
        if (!Set.of("CONFIRMED", "REPORTED").contains(task.getStatus())) {
            throw new ServiceException("只有已确认或已出报告的任务可以撤回");
        }
        // 报告已确认/归档才锁死；草稿报告随任务退回草稿，由报告侧重同步或删除
        Report report = task.getReportId() == null ? null : reportMapper.selectById(task.getReportId());
        if (report != null && Set.of("CONFIRMED", "ARCHIVED").contains(report.getStatus())) {
            throw new ServiceException("报告已确认或归档，不能撤回评估结果");
        }
        boolean isLoss = "LOSS".equals(task.getEvalType());
        String nextCostStatus = null;
        String nextLossStatus = null;
        if (isLoss) {
            var params = new org.springframework.jdbc.core.namedparam.MapSqlParameterSource("taskId", taskId);
            Long costCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM emg_eval_cost_item WHERE task_id = :taskId AND deleted = 0",
                    params, Long.class);
            Long lossCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM emg_eval_loss_item WHERE task_id = :taskId AND deleted = 0",
                    params, Long.class);
            nextCostStatus = costCount != null && costCount > 0 ? "PENDING" : "NONE";
            nextLossStatus = lossCount != null && lossCount > 0 ? "PENDING" : "NONE";
        }
        int updated = taskMapper.update(null, new LambdaUpdateWrapper<EvalTask>()
                .eq(EvalTask::getTaskId, taskId)
                .in(EvalTask::getStatus, Set.of("CONFIRMED", "REPORTED"))
                .set(EvalTask::getStatus, "DRAFT")
                .set(EvalTask::getConfirmedBy, null)
                .set(EvalTask::getConfirmedAt, null)
                .set(isLoss, EvalTask::getCostStatus, nextCostStatus)
                .set(isLoss, EvalTask::getLossStatus, nextLossStatus));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        writeEvalApproval(task, "WITHDRAW", task.getStatus(), "DRAFT", null);
    }

    /**
     * 生成评估报告草稿：任务状态变为已生成报告。
     *
     * @param taskId 任务ID
     * @return 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long generateReport(Long taskId) {
        return reportService.createForTask(taskId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long taskId, String reason) {
        EvalTask task = requireLocalTask(taskId);
        // 放宽到 REPORTED：关联草稿报告的任务也要能取消（报告已确认/归档仍在下文拦截）
        if (!Set.of("DRAFT", "CONFIRMED", "REPORTED").contains(task.getStatus())) {
            throw new ServiceException("当前状态不能取消");
        }
        if (!StringUtils.hasText(reason)) {
            throw new ServiceException("请填写取消原因");
        }
        assertNoActiveChildRecords(taskId, "取消");
        Report report = task.getReportId() == null ? null : reportMapper.selectById(task.getReportId());
        if (report != null && Set.of("CONFIRMED", "ARCHIVED").contains(report.getStatus())) {
            throw new ServiceException("报告已确认或归档，不能取消该任务");
        }
        if (report != null) {
            // 草稿报告随任务一并删除，避免留下无主报告
            reportService.deleteDraft(report.getReportId());
        }
        int updated = taskMapper.update(null, new LambdaUpdateWrapper<EvalTask>()
                .eq(EvalTask::getTaskId, taskId)
                .in(EvalTask::getStatus, Set.of("DRAFT", "CONFIRMED", "REPORTED"))
                .set(EvalTask::getStatus, "CANCELLED")
                .set(EvalTask::getCancelReason, truncate(reason.strip(), 500))
                .set(EvalTask::getReportId, null));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        writeEvalApproval(task, "CANCEL", task.getStatus(), "CANCELLED", reason);
    }

    /**
     * 逻辑删除已取消的评估任务，清理关联评分及草稿子表。
     *
     * @param taskId 任务ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long taskId) {
        EvalTask task = requireLocalTask(taskId);
        if (!Set.of("DRAFT", "CANCELLED").contains(task.getStatus())) {
            throw new ServiceException("只有草稿状态的评估任务可以直接删除，已确认任务请先撤回确认");
        }
        if ("LOSS".equals(task.getEvalType())
                && ("CONFIRMED".equals(task.getCostStatus()) || "CONFIRMED".equals(task.getLossStatus()))) {
            throw new ServiceException("处置成本或灾害损失已核定，请先撤销核定后再删除");
        }
        assertNoActiveChildRecords(taskId, "删除");
        Report linkedReport = task.getReportId() == null ? null : reportMapper.selectById(task.getReportId());
        if (linkedReport != null && Set.of("CONFIRMED", "ARCHIVED").contains(linkedReport.getStatus())) {
            throw new ServiceException("关联报告已确认或归档，不能删除该任务");
        }
        Long protectedReportCount = reportMapper.selectCount(new LambdaQueryWrapper<Report>()
                .eq(Report::getRelatedType, "EVAL_TASK")
                .eq(Report::getRelatedId, taskId)
                .in(Report::getStatus, Set.of("CONFIRMED", "ARCHIVED")));
        if (protectedReportCount != null && protectedReportCount > 0) {
            throw new ServiceException("关联报告已确认或归档，不能删除该任务");
        }
        if (linkedReport != null) {
            reportService.deleteDraft(linkedReport.getReportId());
        }
        scoreMapper.delete(new LambdaQueryWrapper<EvalScore>().eq(EvalScore::getTaskId, taskId));
        var params = new org.springframework.jdbc.core.namedparam.MapSqlParameterSource("taskId", taskId);
        jdbc.update("UPDATE emg_eval_cost_item SET deleted = 1 WHERE task_id = :taskId AND deleted = 0", params);
        jdbc.update("UPDATE emg_eval_loss_item SET deleted = 1 WHERE task_id = :taskId AND deleted = 0", params);
        jdbc.update("UPDATE emg_eval_reward SET deleted = 1 WHERE task_id = :taskId AND deleted = 0", params);
        jdbc.update("UPDATE emg_eval_replay_node SET deleted = 1 WHERE deleted = 0 AND replay_id IN "
                + "(SELECT replay_id FROM emg_eval_replay WHERE task_id = :taskId)", params);
        jdbc.update("UPDATE emg_eval_replay SET deleted = 1 WHERE task_id = :taskId AND deleted = 0", params);
        taskMapper.deleteById(taskId);
    }

    private void assertNoActiveChildRecords(Long taskId, String actionLabel) {
        var params = new org.springframework.jdbc.core.namedparam.MapSqlParameterSource("taskId", taskId);
        Long improvementCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM emg_eval_improvement WHERE task_id = :taskId AND deleted = 0",
                params, Long.class);
        if (improvementCount != null && improvementCount > 0) {
            throw new ServiceException("该评估任务已转办改进任务，不能" + actionLabel);
        }
        Long confirmedRewardCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM emg_eval_reward WHERE task_id = :taskId AND deleted = 0 "
                        + "AND status IN ('CONFIRMED', 'ADJUSTED')",
                params, Long.class);
        if (confirmedRewardCount != null && confirmedRewardCount > 0) {
            throw new ServiceException("该评估任务存在已确认的奖惩建议，不能" + actionLabel);
        }
    }

    public String export(Long taskId) {
        EvalTask task = requireReadable(taskId);
        List<EvalIndicator> dimensions = systemDimensions(task.getIndicatorSystemId());
        Map<Long, EvalScore> scores = scoreMapper.selectList(new LambdaQueryWrapper<EvalScore>()
                        .eq(EvalScore::getTaskId, taskId)).stream()
                .collect(Collectors.toMap(EvalScore::getIndicatorId, Function.identity(), (a, b) -> a));
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("任务编号", safe(task.getTaskNo()));
            csv.writeLine("评估类型", safe(TYPE_LABELS.getOrDefault(task.getEvalType(), task.getEvalType())));
            csv.writeLine("评估对象", safe(task.getObjectName()));
            csv.writeLine("评估期间", safe(task.getPeriod()));
            csv.writeLine("总分", task.getTotalScore() == null ? "" : task.getTotalScore().toPlainString());
            csv.writeLine("等级", safe(task.getGrade()));
            csv.writeLine();
            csv.writeLine("维度", "指标", "权重", "评分方式", "得分", "不适用", "实际值", "说明");
            for (EvalIndicator dimension : dimensions) {
                for (EvalIndicator indicator : safeChildren(dimension)) {
                    EvalScore score = scores.get(indicator.getIndicatorId());
                    String scoreType = indicator.getScoreType();
                    String scoreTypeLabel = scoreType == null ? ""
                            : SCORE_TYPE_LABELS.getOrDefault(scoreType, scoreType);
                    csv.writeLine(safe(dimension.getIndicatorName()), safe(indicator.getIndicatorName()),
                            indicator.getWeight() == null ? "" : indicator.getWeight().toPlainString(),
                            scoreTypeLabel,
                            score == null || score.getScore() == null ? "" : score.getScore().toPlainString(),
                            score != null && Integer.valueOf(1).equals(score.getNotApplicable()) ? "是" : "否",
                            score == null ? "" : safe(score.getAutoValueText()),
                            score == null ? "" : safe(score.getRemark()));
                }
            }
        }
        return "\uFEFF" + output;
    }

    // ------------------------------------------------------------------ 调度
    /**
     * 按周期为各机构创建体系与能力评估任务，已存在则跳过。
     *
     * @return 新建任务数
     */
    public int createPeriodicTasks() {
        int count = 0;
        List<SysOrg> orgs = orgMapper.selectList(new LambdaQueryWrapper<SysOrg>().eq(SysOrg::getStatus, 1));
        for (SysOrg org : orgs) {
            try {
                count += createPeriodicTasksForOrgEntity(org);
            } catch (RuntimeException ex) {
                log.warn("周期评估任务创建失败，orgId={}", org.getOrgId(), ex);
            }
        }
        return count;
    }

    /**
     * 按单机构创建体系与能力周期评估任务，严格限定 org_id，已存在则跳过。
     *
     * @param orgId 机构ID
     * @return 新建任务数
     */
    public int createPeriodicTasksForOrg(Long orgId) {
        SysOrg org = orgMapper.selectById(orgId);
        if (org == null || !Integer.valueOf(1).equals(org.getStatus())) {
            return 0;
        }
        return createPeriodicTasksForOrgEntity(org);
    }

    private int createPeriodicTasksForOrgEntity(SysOrg org) {
        Long orgId = org.getOrgId();
        EvalSetting setting = settingOf(orgId);
        String period = currentPeriod(setting.getCycleType());
        int count = 0;
        for (String type : List.of("SYSTEM", "CAPABILITY")) {
            long exists = taskMapper.selectCount(new LambdaQueryWrapper<EvalTask>()
                    .eq(EvalTask::getOrgId, orgId)
                    .eq(EvalTask::getEvalType, type)
                    .eq(EvalTask::getObjectId, orgId)
                    .eq(EvalTask::getPeriod, period)
                    .ne(EvalTask::getStatus, "CANCELLED"));
            if (exists > 0) {
                continue;
            }
            // 每个 (机构, 类型) 独立事务：单机构缺指标体系不连坐其他机构
            boolean created = runPeriodicTask(type, org, period, setting);
            if (created) {
                count++;
            }
        }
        return count;
    }

    /**
     * 在独立事务中创建单个周期任务，失败只记日志。
     *
     * @param type    评估类型
     * @param org     机构
     * @param period  期间
     * @param setting 评估配置
     * @return 是否创建成功
     */
    private boolean runPeriodicTask(String type, SysOrg org, String period, EvalSetting setting) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            Boolean created = template.execute(status -> {
                LocalDateTime deadline = LocalDateTime.now(BUSINESS_ZONE)
                        .plusDays(setting.getEvalDeadlineDays() == null ? 30 : setting.getEvalDeadlineDays());
                EvalTask task = newTask(type, org.getOrgId(), "ORG", org.getOrgId(), org.getOrgName(),
                        period, null, null, deadline, setting);
                task.setPrevTaskId(findPrevTaskId(task));
                taskMapper.insert(task);
                initializeScores(task);
                notifyCreated(task);
                return Boolean.TRUE;
            });
            return Boolean.TRUE.equals(created);
        } catch (RuntimeException ex) {
            log.error("周期评估任务创建失败：type={}，orgId={}", type, org.getOrgId(), ex);
            return false;
        }
    }

    /**
     * 截止提醒：距截止 7 天提醒一次，逾期后每 7 天提醒一次。
     *
     * @return 发送条数
     */
    @Transactional(rollbackFor = Exception.class)
    public int scanDeadlines() {
        return scanDeadlinesInternal(null);
    }

    /**
     * 按单机构扫描评估截止提醒，严格限定 org_id。
     *
     * @param orgId 机构ID
     * @return 发送条数
     */
    @Transactional(rollbackFor = Exception.class)
    public int scanDeadlinesForOrg(Long orgId) {
        return scanDeadlinesInternal(orgId);
    }

    private int scanDeadlinesInternal(Long orgId) {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        List<EvalTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<EvalTask>()
                .eq(orgId != null, EvalTask::getOrgId, orgId)
                .eq(EvalTask::getStatus, "DRAFT")
                .isNotNull(EvalTask::getDeadline));
        int count = 0;
        for (EvalTask task : tasks) {
            if (Integer.valueOf(1).equals(task.getIsHistory())) {
                continue;
            }
            String scene;
            String dedupKey;
            if (task.getDeadline().isBefore(now)) {
                // 逾期天数按日历日计算，逾期首日即为 1 天，杜绝 0 天误判
                long overdueDays = Math.max(1, java.time.temporal.ChronoUnit.DAYS.between(
                        task.getDeadline().toLocalDate(), now.toLocalDate()));
                if (!(overdueDays == 1 || overdueDays % 7 == 0)) {
                    continue;
                }
                scene = "EVAL_TASK_OVERDUE";
                dedupKey = "EVAL_TASK_OVERDUE:" + task.getTaskNo() + ":" + overdueDays;
            } else {
                long remainDays = java.time.temporal.ChronoUnit.DAYS.between(
                        now.toLocalDate(), task.getDeadline().toLocalDate());
                if (remainDays > 7) {
                    continue;
                }
                scene = "EVAL_TASK_DUE";
                dedupKey = "EVAL_TASK_DUE:" + task.getTaskNo();
            }
            Map<String, String> vars = new LinkedHashMap<>();
            SysOrg org = orgMapper.selectById(task.getOrgId());
            vars.put("orgName", org == null ? "" : org.getOrgName());
            vars.put("taskTitle", task.getTitle());
            vars.put("deadline", task.getDeadline().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
            // 跳真实子页并定位任务
            push(task.getOrgId(), scene, task, taskPath(task) + "?taskId=" + task.getTaskId(),
                    dedupKey, vars, "eval:task:score");
            count++;
        }
        return count;
    }

    private String taskPath(EvalTask task) {
        return switch (task.getEvalType()) {
            case "SYSTEM" -> "/evaluation/system";
            case "CAPABILITY" -> "/evaluation/capability";
            case "PLAN" -> "/evaluation/plan";
            case "LOSS" -> "/evaluation/loss";
            default -> "/evaluation/effect";
        };
    }

    // ------------------------------------------------------------------ 内部
    private void recalculate(EvalTask task, List<EvalIndicator> dimensions, Map<Long, EvalScore> scoreMap) {
        List<EvalScore> scores = scoreMap == null
                ? scoreMapper.selectList(new LambdaQueryWrapper<EvalScore>().eq(EvalScore::getTaskId, task.getTaskId()))
                : new ArrayList<>(scoreMap.values());
        Map<Long, EvalScore> byIndicator = scores.stream()
                .collect(Collectors.toMap(EvalScore::getIndicatorId, Function.identity(), (a, b) -> a));
        EvalIndicatorSystem system = task.getIndicatorSystemId() == null ? null
                : systemMapper.selectById(task.getIndicatorSystemId());
        EvalScoreEngine.Summary summary = scoreEngine.calculate(dimensions, byIndicator,
                system == null ? null : system.getGradeConfig());
        task.setTotalScore(summary.totalScore());
        task.setGrade(summary.grade());
        taskMapper.update(null, new LambdaUpdateWrapper<EvalTask>()
                .eq(EvalTask::getTaskId, task.getTaskId())
                .set(EvalTask::getTotalScore, task.getTotalScore())
                .set(EvalTask::getGrade, task.getGrade())
                .set(task.getEvaluatedAt() != null, EvalTask::getEvaluatedAt, task.getEvaluatedAt())
                .set(task.getEvaluatorId() != null, EvalTask::getEvaluatorId, task.getEvaluatorId())
                .set(StringUtils.hasText(task.getEvaluatorName()),
                        EvalTask::getEvaluatorName, task.getEvaluatorName()));
    }

    private EvalTask requireReadable(Long taskId) {
        EvalTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("评估任务不存在");
        }
        bizScope.assertReadable(task.getOrgId());
        return task;
    }

    private EvalTask requireWritableTask(Long taskId) {
        EvalTask task = requireLocalTask(taskId);
        if (!"DRAFT".equals(task.getStatus())) {
            throw new ServiceException("当前状态不能修改评分，请先撤回确认");
        }
        return task;
    }

    private EvalTask requireLocalTask(Long taskId) {
        EvalTask task = requireReadable(taskId);
        bizScope.assertLocalWrite();
        if (!Objects.equals(bizScope.currentOrgId(), task.getOrgId())) {
            throw new ServiceException("只能办理本机构的评估任务");
        }
        return task;
    }

    private EvalIndicatorSystem resolveSystem(String evalType, Long orgId) {
        EvalIndicatorSystem system = systemMapper.selectOne(new LambdaQueryWrapper<EvalIndicatorSystem>()
                .eq(EvalIndicatorSystem::getEvalType, evalType)
                .eq(EvalIndicatorSystem::getOrgId, orgId)
                .eq(EvalIndicatorSystem::getStatus, "PUBLISHED")
                .orderByDesc(EvalIndicatorSystem::getVersionNo)
                .orderByDesc(EvalIndicatorSystem::getSystemId)
                .last("LIMIT 1"));
        if (system != null) {
            return system;
        }
        return systemMapper.selectOne(new LambdaQueryWrapper<EvalIndicatorSystem>()
                .eq(EvalIndicatorSystem::getEvalType, evalType)
                .eq(EvalIndicatorSystem::getOrgId, 0L)
                .eq(EvalIndicatorSystem::getStatus, "PUBLISHED")
                .orderByDesc(EvalIndicatorSystem::getVersionNo)
                .orderByDesc(EvalIndicatorSystem::getSystemId)
                .last("LIMIT 1"));
    }

    private List<EvalIndicator> systemDimensions(Long systemId) {
        if (systemId == null) {
            return List.of();
        }
        List<EvalIndicator> all = indicatorMapper.selectList(new LambdaQueryWrapper<EvalIndicator>()
                .eq(EvalIndicator::getSystemId, systemId)
                .orderByAsc(EvalIndicator::getLevel)
                .orderByAsc(EvalIndicator::getSortOrder)
                .orderByAsc(EvalIndicator::getIndicatorId));
        List<EvalIndicator> dimensions = new ArrayList<>();
        Map<Long, EvalIndicator> byId = new LinkedHashMap<>();
        for (EvalIndicator row : all) {
            if (Integer.valueOf(1).equals(row.getLevel())) {
                row.setChildren(new ArrayList<>());
                dimensions.add(row);
                byId.put(row.getIndicatorId(), row);
            }
        }
        for (EvalIndicator row : all) {
            if (Integer.valueOf(2).equals(row.getLevel())) {
                EvalIndicator parent = byId.get(row.getParentId());
                if (parent != null) {
                    parent.getChildren().add(row);
                }
            }
        }
        return dimensions;
    }

    private Map<String, IndicatorCalculator> calculatorMap() {
        return calculators.stream().collect(Collectors.toMap(IndicatorCalculator::code, item -> item, (a, b) -> a));
    }

    private EvalSetting settingOf(Long orgId) {
        EvalSetting setting = settingMapper.selectOne(new LambdaQueryWrapper<EvalSetting>()
                .eq(EvalSetting::getOrgId, orgId).last("LIMIT 1"));
        if (setting != null) {
            return setting;
        }
        setting = new EvalSetting();
        setting.setOrgId(orgId);
        setting.setCycleType("YEAR");
        setting.setEffectRequiredLevels("Ⅰ级,Ⅱ级,Ⅲ级");
        setting.setLossRequiredLevels("Ⅰ级,Ⅱ级,Ⅲ级");
        setting.setEvalDeadlineDays(30);
        setting.setPlanLowScoreLine(BigDecimal.valueOf(70));
        return setting;
    }

    private boolean levelAllowed(String level, String allowed) {
        if (!StringUtils.hasText(level) || !StringUtils.hasText(allowed)) {
            return false;
        }
        for (String item : allowed.split(",")) {
            if (level.strip().equals(item.strip())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 归一评估期间：纯 4 位年份补「年度」，其余非空原样保留，空白返回 null。
     *
     * @param raw 原始期间
     * @return 归一后的期间
     */
    private String normalizePeriod(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String text = raw.strip();
        if (text.isEmpty()) {
            return null;
        }
        return text.matches("\\d{4}") ? text + "年度" : text;
    }

    /**
     * 事件任务期间：按结束时间、发生时间、当前时间依次取年份。
     *
     * @param event 事件
     * @return 「YYYY年度」
     */
    private String eventPeriod(PlanEvent event) {
        LocalDate base = event.getClosedAt() != null ? event.getClosedAt().toLocalDate()
                : (event.getOccurredAt() != null ? event.getOccurredAt().toLocalDate() : LocalDate.now(BUSINESS_ZONE));
        return base.getYear() + "年度";
    }

    /**
     * 判断事件是否落在指定期间内，供评估总览按周期统计事件口径使用。
     * <p>
     * 基准日与 {@link #eventPeriod} 完全一致（结束时间 &gt; 发生时间 &gt; 当前时间），
     * 支持年度、半年、季度等全周期口径；无期间限制时始终返回 true。
     *
     * @param event            事件
     * @param normalizedPeriod 归一后的期间，可空
     * @return 是否命中该期间
     */
    private boolean eventMatchesPeriod(PlanEvent event, String normalizedPeriod) {
        if (normalizedPeriod == null) {
            return true;
        }
        LocalDate base = event.getClosedAt() != null ? event.getClosedAt().toLocalDate()
                : (event.getOccurredAt() != null ? event.getOccurredAt().toLocalDate() : LocalDate.now(BUSINESS_ZONE));
        int year = base.getYear();
        int month = base.getMonthValue();
        if (normalizedPeriod.equals(year + "年度")) {
            return true;
        }
        if (normalizedPeriod.equals(year + "年上半年")) {
            return month <= 6;
        }
        if (normalizedPeriod.equals(year + "年下半年")) {
            return month >= 7;
        }
        if (normalizedPeriod.equals(year + "年第一季度")) {
            return month >= 1 && month <= 3;
        }
        if (normalizedPeriod.equals(year + "年第二季度")) {
            return month >= 4 && month <= 6;
        }
        if (normalizedPeriod.equals(year + "年第三季度")) {
            return month >= 7 && month <= 9;
        }
        if (normalizedPeriod.equals(year + "年第四季度")) {
            return month >= 10 && month <= 12;
        }
        return normalizedPeriod.equals(eventPeriod(event));
    }

    private String currentPeriod(String cycle) {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        if ("QUARTER".equals(cycle)) {
            int quarter = (today.getMonthValue() - 1) / 3 + 1;
            return today.getYear() + "年第" + "一二三四".charAt(quarter - 1) + "季度";
        }
        if ("HALF_YEAR".equals(cycle)) {
            return today.getYear() + "年" + (today.getMonthValue() <= 6 ? "上" : "下") + "半年";
        }
        return today.getYear() + "年度";
    }

    private String nextTaskNo(String type) {
        // 统一号段发号：task_no 全局唯一，按全局号段原子递增。
        // 每次发号前先把号段下限与任务表本月已占用的最大序号（含已逻辑删除记录）对齐，避免撞号。
        String prefix = TYPE_PREFIX.get(type);
        String period = LocalDate.now(BUSINESS_ZONE).format(MONTH);
        Integer existingMax = taskMapper.selectMaxMonthlySeq(prefix + "-" + period + "-%");
        if (existingMax != null && existingMax > 0) {
            bizNoGenerator.raiseMonthlyFloor(prefix, 0L, existingMax);
        }
        return bizNoGenerator.nextMonthlyNo(prefix, 0L, 3);
    }

    /**
     * 截断到指定长度，超出直接丢弃尾部（用于 varchar 列防溢出）。
     *
     * @param text 原文
     * @param max  最大长度
     * @return 截断后的文本
     */
    private String trimTo(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    /**
     * 安全截断文本，超长末尾补省略号。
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

    private void decorateBatch(List<EvalTask> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            return;
        }
        List<Long> orgIds = tasks.stream().map(EvalTask::getOrgId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, String> orgNames = new HashMap<>();
        if (!orgIds.isEmpty()) {
            List<SysOrg> orgs = orgMapper.selectBatchIds(orgIds);
            if (orgs != null) {
                orgs.forEach(org -> orgNames.put(org.getOrgId(), org.getOrgName()));
            }
        }
        List<Long> eventIds = tasks.stream().map(EvalTask::getEventId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, PlanEvent> eventMap = new HashMap<>();
        Map<Long, String> lossStatusMap = new HashMap<>();
        Map<Long, Long> replayReportMap = new HashMap<>();
        if (!eventIds.isEmpty()) {
            List<PlanEvent> events = eventMapper.selectBatchIds(eventIds);
            if (events != null) {
                events.forEach(event -> eventMap.put(event.getEventId(), event));
            }
            List<EvalTask> losses = taskMapper.selectList(new LambdaQueryWrapper<EvalTask>()
                    .in(EvalTask::getEventId, eventIds)
                    .eq(EvalTask::getEvalType, "LOSS")
                    .ne(EvalTask::getStatus, "CANCELLED")
                    .orderByDesc(EvalTask::getTaskId));
            if (losses != null) {
                losses.forEach(loss -> lossStatusMap.putIfAbsent(loss.getEventId(), loss.getLossStatus()));
            }
            if (replayMapper != null) {
                List<com.jtzn.emergency.evaluation.entity.EvalReplay> replays = replayMapper.selectList(
                        new LambdaQueryWrapper<com.jtzn.emergency.evaluation.entity.EvalReplay>()
                                .in(com.jtzn.emergency.evaluation.entity.EvalReplay::getEventId, eventIds));
                if (replays != null) {
                    replays.forEach(r -> {
                        if (r.getReportId() != null) {
                            replayReportMap.put(r.getEventId(), r.getReportId());
                        }
                    });
                }
            }
        }
        for (EvalTask task : tasks) {
            task.setOverdue(isOverdue(task));
            task.setOrgName(orgNames.getOrDefault(task.getOrgId(), ""));
            if (task.getEventId() != null) {
                PlanEvent event = eventMap.get(task.getEventId());
                if (event != null) {
                    task.setEventLevel(event.getLevel());
                    task.setEventOccurredAt(event.getOccurredAt());
                    task.setEventClosedAt(event.getClosedAt());
                }
                if ("EFFECT".equals(task.getEvalType())) {
                    task.setRelatedLossStatus(lossStatusMap.get(task.getEventId()));
                }
                task.setReplayReportId(replayReportMap.get(task.getEventId()));
            }
        }
    }

    private void decorate(EvalTask task) {
        decorateBatch(List.of(task));
    }

    private boolean isOverdue(EvalTask task) {
        // 与工作台、定时扫描口径一致：只有草稿任务才判逾期
        return task.getDeadline() != null && task.getDeadline().isBefore(LocalDateTime.now(BUSINESS_ZONE))
                && "DRAFT".equals(task.getStatus());
    }

    private Map<String, Object> node(EvalIndicator indicator) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("indicatorId", indicator.getIndicatorId());
        row.put("indicatorName", indicator.getIndicatorName());
        row.put("level", indicator.getLevel());
        row.put("weight", indicator.getWeight());
        row.put("scoreType", indicator.getScoreType());
        row.put("calcCode", indicator.getCalcCode());
        row.put("gradeOptions", indicator.getGradeOptions());
        row.put("standardDesc", indicator.getStandardDesc());
        row.put("evidenceRequired", indicator.getEvidenceRequired());
        return row;
    }

    private Map<String, Object> object(String type, Long id, String name, String sub) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("objectType", type);
        row.put("objectId", id);
        row.put("name", name);
        row.put("sub", sub);
        return row;
    }

    private void notifyCreated(EvalTask task) {
        Map<String, String> vars = new LinkedHashMap<>();
        SysOrg org = orgMapper.selectById(task.getOrgId());
        vars.put("orgName", org == null ? "" : org.getOrgName());
        vars.put("taskTitle", task.getTitle());
        vars.put("deadline", task.getDeadline() == null ? "—"
                : task.getDeadline().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        // 按任务类型跳真实子页，不再一律跳处置效果页
        push(task.getOrgId(), "EVAL_TASK_CREATED", task,
                taskPath(task) + "?taskId=" + task.getTaskId(),
                "EVAL_TASK_CREATED:" + task.getTaskNo() + ":" + task.getOrgId(), vars, "eval:task:score");
    }

    /**
     * 评估任务统一审批留痕（bizType = EVAL_TASK）：确认记 APPROVE、撤回记 WITHDRAW、取消记 CANCEL。
     *
     * @param task    任务
     * @param action  动作
     * @param from    动作前状态
     * @param to      动作后状态
     * @param remark  说明
     */
    private void writeEvalApproval(EvalTask task, String action, String from, String to, String remark) {
        ApprovalCommand cmd = ApprovalCommand.builder()
                .orgId(task.getOrgId())
                .bizType("EVAL_TASK")
                .bizId(task.getTaskId())
                .bizNo(task.getTaskNo())
                .bizTitle(task.getTitle())
                .fromStatus(from)
                .toStatus(to)
                .operatorId(bizScope.userId())
                .operatorName(bizScope.userName())
                .remark(remark)
                .build();
        switch (action) {
            case "APPROVE" -> approvalPort.approve(cmd);
            case "WITHDRAW" -> approvalPort.withdraw(cmd);
            default -> approvalPort.cancel(cmd);
        }
    }

    private void notifyPlanLowScore(EvalTask task) {
        EvalSetting setting = settingOf(task.getOrgId());
        if (task.getTotalScore() == null || setting.getPlanLowScoreLine() == null
                || task.getTotalScore().compareTo(setting.getPlanLowScoreLine()) >= 0) {
            return;
        }
        Map<String, String> vars = new LinkedHashMap<>();
        SysOrg org = orgMapper.selectById(task.getOrgId());
        vars.put("orgName", org == null ? "" : org.getOrgName());
        vars.put("planName", task.getObjectName());
        vars.put("score", task.getTotalScore().toPlainString());
        vars.put("line", setting.getPlanLowScoreLine().toPlainString());
        String title = templateService.title(task.getOrgId(), "EVAL_PLAN_LOW_SCORE", vars);
        if (!StringUtils.hasText(title)) {
            return;
        }
        List<Long> receivers = noticeService.receiversByPermission(task.getOrgId(), "plan:doc:edit");
        if (receivers.isEmpty()) {
            return;
        }
        // 有预案库菜单权才跳预案库，否则回工作台，避免点开即 403
        List<Long> libraryViewers = noticeService.receiversByPermission(task.getOrgId(), "plan:doc:list");
        for (Long userId : receivers) {
            String path = libraryViewers.contains(userId) ? "/plan/library" : "/dashboard";
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("EVAL_PLAN_LOW_SCORE")
                    .orgId(task.getOrgId())
                    .bizType("EVAL_TASK")
                    .bizId(task.getTaskId())
                    .bizPath(path)
                    .title(title)
                    .content(templateService.content(task.getOrgId(), "EVAL_PLAN_LOW_SCORE", vars))
                    // 撤回重评后 confirmedAt 变化即可再次提醒
                    .dedupKey("EVAL_PLAN_LOW_SCORE:" + task.getTaskNo() + ":" + userId + ":"
                            + (task.getConfirmedAt() == null ? ""
                            : task.getConfirmedAt().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))))
                    .receiverIds(List.of(userId))
                    .build());
        }
    }

    private void push(Long orgId, String scene, EvalTask task, String path, String dedupKey,
                      Map<String, String> vars, String permission) {
        String title = templateService.title(orgId, scene, vars);
        if (!StringUtils.hasText(title)) {
            return;
        }
        List<Long> receivers = noticeService.receiversByPermission(orgId, permission);
        if (receivers.isEmpty()) {
            return;
        }
        noticeService.push(NoticeMessage.builder()
                .sceneCode(scene)
                .orgId(orgId)
                .bizType("EVAL_TASK")
                .bizId(task.getTaskId())
                .bizPath(path)
                .title(title)
                .content(templateService.content(orgId, scene, vars))
                .dedupKey(dedupKey)
                .receiverIds(receivers)
                .build());
    }

    private String userName() {
        Long userId = bizScope.userId();
        if (userId == null) {
            return "系统";
        }
        SysUser user = userMapper.selectById(userId);
        return user == null || !StringUtils.hasText(user.getNickName()) ? String.valueOf(userId) : user.getNickName();
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }

    /** 统一走 CsvExportUtils，防公式注入口径全平台一致。 */
    private String safe(String value) {
        return com.jtzn.emergency.common.export.CsvExportUtils.safe(value);
    }

    private List<EvalIndicator> safeChildren(EvalIndicator dimension) {
        return dimension.getChildren() == null ? List.of() : dimension.getChildren();
    }
}
