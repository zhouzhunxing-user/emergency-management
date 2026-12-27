package com.jtzn.emergency.evaluation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.evaluation.entity.EvalCostItem;
import com.jtzn.emergency.evaluation.entity.EvalStrategy;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalCostItemMapper;
import com.jtzn.emergency.evaluation.mapper.EvalStrategyMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 评估策略与效果差异分析。
 */
@Service
@RequiredArgsConstructor
public class EvalStrategyService {

    private static final List<String[]> METRICS = List.of(
            new String[]{"ARRIVE", "到场时长", "分钟"},
            new String[]{"RECOVER", "恢复通行时长", "分钟"},
            new String[]{"RANGE", "影响范围", "公里"},
            new String[]{"COST", "处置成本", "万元"});
    private static final Set<String> STATUSES = Set.of("DRAFT", "ACTIVE", "DISABLED");

    private final EvalStrategyMapper strategyMapper;
    private final EvalTaskMapper taskMapper;
    private final EvalCostItemMapper costMapper;
    private final PlanDocMapper planDocMapper;
    private final PlanEventMapper eventMapper;
    private final EventOutcomeMapper outcomeMapper;
    private final BizScope bizScope;
    private final ObjectMapper objectMapper;

    public record StrategyRequest(String name, String scenarioCategory, String description, Long linkedPlanId,
                                  List<Map<String, Object>> preMetrics) {
    }

    public List<EvalStrategy> list(String status, String keyword) {
        return list(status, null, keyword);
    }

    public List<EvalStrategy> list(String status, String scenarioCategory, String keyword) {
        List<EvalStrategy> rows = strategyMapper.selectList(new LambdaQueryWrapper<EvalStrategy>()
                .in(EvalStrategy::getOrgId, bizScope.readableOrgIds())
                .eq(StringUtils.hasText(status), EvalStrategy::getStatus, status)
                .eq(StringUtils.hasText(scenarioCategory), EvalStrategy::getScenarioCategory, scenarioCategory)
                .like(StringUtils.hasText(keyword), EvalStrategy::getName, keyword)
                .orderByDesc(EvalStrategy::getCreateTime));
        decorateBatch(rows);
        return rows;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(StrategyRequest request) {
        bizScope.assertLocalWrite();
        validate(request);
        EvalStrategy strategy = new EvalStrategy();
        strategy.setOrgId(bizScope.currentOrgId());
        strategy.setStatus("DRAFT");
        apply(strategy, request);
        strategyMapper.insert(strategy);
        return strategy.getStrategyId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long strategyId, StrategyRequest request) {
        EvalStrategy strategy = requireLocal(strategyId);
        if ("ACTIVE".equals(strategy.getStatus())) {
            throw new ServiceException("已启用的策略请先停用再修改");
        }
        validate(request);
        apply(strategy, request);
        // 显式 set：清空描述/预案绑定/预期指标都能真正落库
        strategyMapper.update(null, new LambdaUpdateWrapper<EvalStrategy>()
                .eq(EvalStrategy::getStrategyId, strategyId)
                .set(EvalStrategy::getName, strategy.getName())
                .set(EvalStrategy::getScenarioCategory, strategy.getScenarioCategory())
                .set(EvalStrategy::getDescription, strategy.getDescription())
                .set(EvalStrategy::getLinkedPlanId, strategy.getLinkedPlanId())
                .set(EvalStrategy::getPreMetrics, strategy.getPreMetrics()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void enable(Long strategyId) {
        EvalStrategy strategy = requireLocal(strategyId);
        if ("ACTIVE".equals(strategy.getStatus())) {
            throw new ServiceException("策略已启用");
        }
        // CAS 启用：首次启用写入生效时间，供差异分析限定统计起点
        int updated = strategyMapper.update(null, new LambdaUpdateWrapper<EvalStrategy>()
                .eq(EvalStrategy::getStrategyId, strategyId)
                .ne(EvalStrategy::getStatus, "ACTIVE")
                .set(EvalStrategy::getStatus, "ACTIVE")
                .set(strategy.getActivatedAt() == null,
                        EvalStrategy::getActivatedAt, LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"))));
        if (updated == 0) {
            throw new ServiceException("策略已启用");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void disable(Long strategyId) {
        EvalStrategy strategy = requireLocal(strategyId);
        if (!"ACTIVE".equals(strategy.getStatus())) {
            throw new ServiceException("只有已启用的策略可以停用");
        }
        strategy.setStatus("DISABLED");
        strategyMapper.updateById(strategy);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long strategyId) {
        EvalStrategy strategy = requireLocal(strategyId);
        if ("ACTIVE".equals(strategy.getStatus())) {
            throw new ServiceException("已启用的策略请先停用再删除");
        }
        strategyMapper.deleteById(strategyId);
    }

    /**
     * 效果差异分析：关联预案处置过的事件，按四项指标比较预期与实际平均值。
     *
     * @param strategyId 策略ID
     * @return 策略与差异行
     */
    public Map<String, Object> diff(Long strategyId) {
        EvalStrategy strategy = requireReadable(strategyId);
        decorate(strategy);
        List<Map<String, Object>> rows = new ArrayList<>();
        if ("DRAFT".equals(strategy.getStatus())) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("strategy", strategy);
            result.put("eventCount", 0);
            result.put("rows", rows);
            result.put("hasData", false);
            result.put("message", "策略尚处于草稿状态，请启用后再开展效果差异分析");
            return result;
        }
        if (strategy.getLinkedPlanId() == null && !StringUtils.hasText(strategy.getScenarioCategory())) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("strategy", strategy);
            result.put("eventCount", 0);
            result.put("rows", rows);
            result.put("hasData", false);
            result.put("message", "策略未关联预案且未指定交通场景，无法进行差异分析");
            return result;
        }
        LambdaQueryWrapper<PlanEvent> eventWrapper = new LambdaQueryWrapper<PlanEvent>()
                .eq(PlanEvent::getOrgId, strategy.getOrgId())
                .eq(PlanEvent::getStatus, "CLOSED")
                .eq(PlanEvent::getIsHistory, 0);
        if (strategy.getLinkedPlanId() != null) {
            eventWrapper.eq(PlanEvent::getLinkedPlanId, strategy.getLinkedPlanId());
        } else {
            eventWrapper.eq(PlanEvent::getCategory, strategy.getScenarioCategory());
        }
        if (strategy.getActivatedAt() != null) {
            eventWrapper.ge(PlanEvent::getOccurredAt, strategy.getActivatedAt());
        }
        List<PlanEvent> events = eventMapper.selectList(eventWrapper);
        Map<Long, EventOutcome> outcomeByEvent = new LinkedHashMap<>();
        if (!events.isEmpty()) {
            List<Long> eventIds = events.stream().map(PlanEvent::getEventId).filter(Objects::nonNull).toList();
            if (!eventIds.isEmpty()) {
                outcomeMapper.selectList(new LambdaQueryWrapper<EventOutcome>()
                                .in(EventOutcome::getEventId, eventIds)
                                .eq(EventOutcome::getConfirmed, 1))
                        .forEach(item -> outcomeByEvent.putIfAbsent(item.getEventId(), item));
            }
        }
        int sampleTotal = 0;
        for (String[] metric : METRICS) {
            String code = metric[0];
            BigDecimal expected = expectedOf(strategy, code);
            List<BigDecimal> actuals = new ArrayList<>();
            for (PlanEvent event : events) {
                BigDecimal actual = actualOf(code, event, outcomeByEvent.get(event.getEventId()));
                if (actual != null) {
                    actuals.add(actual);
                }
            }
            BigDecimal actual = actuals.isEmpty() ? null : actuals.stream().reduce(BigDecimal.ZERO,
                    BigDecimal::add).divide(BigDecimal.valueOf(actuals.size()), 2, RoundingMode.HALF_UP);
            BigDecimal diff = actual == null || expected == null ? null : actual.subtract(expected);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", code);
            row.put("name", metric[1]);
            row.put("unit", metric[2]);
            row.put("expected", expected);
            row.put("actual", actual);
            row.put("diff", diff);
            row.put("sampleCount", actuals.size());
            rows.add(row);
            sampleTotal += actuals.size();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("strategy", strategy);
        result.put("eventCount", events.size());
        result.put("rows", rows);
        result.put("hasData", sampleTotal > 0);
        result.put("message", sampleTotal == 0
                ? (strategy.getActivatedAt() != null ? "策略生效后暂无匹配的已闭环处置事件" : "暂无实际处置数据，无法进行差异分析")
                : null);
        return result;
    }

    // ------------------------------------------------------------------ 内部
    private BigDecimal actualOf(String code, PlanEvent event, EventOutcome outcome) {
        if (outcome == null) {
            return null;
        }
        return switch (code) {
            case "ARRIVE" -> minutes(outcome.getReportedAt(), outcome.getArrivedAt());
            case "RECOVER" -> minutes(event.getOccurredAt(), outcome.getRecoveredAt());
            case "RANGE" -> outcome.getCongestionKm();
            case "COST" -> confirmedCost(event.getEventId());
            default -> null;
        };
    }

    private void decorateBatch(List<EvalStrategy> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        List<Long> planIds = rows.stream().map(EvalStrategy::getLinkedPlanId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, String> planNames = new LinkedHashMap<>();
        if (!planIds.isEmpty()) {
            List<PlanDoc> plans = planDocMapper.selectBatchIds(planIds);
            if (plans != null) {
                plans.forEach(plan -> planNames.put(plan.getPlanId(), plan.getPlanName()));
            }
        }
        for (EvalStrategy row : rows) {
            if (row.getLinkedPlanId() != null) {
                row.setLinkedPlanName(planNames.get(row.getLinkedPlanId()));
            }
            row.setPreMetricList(preMetricsOf(row.getPreMetrics()));
        }
    }

    private BigDecimal minutes(java.time.LocalDateTime from, java.time.LocalDateTime to) {
        if (from == null || to == null) {
            return null;
        }
        // 防脏数据负值拉低均值
        return BigDecimal.valueOf(Math.max(0, Duration.between(from, to).toMinutes()));
    }

    private BigDecimal confirmedCost(Long eventId) {
        List<EvalTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getEventId, eventId)
                .eq(EvalTask::getEvalType, "LOSS")
                .eq(EvalTask::getCostStatus, "CONFIRMED")
                .ne(EvalTask::getStatus, "CANCELLED")
                .orderByDesc(EvalTask::getTaskId));
        if (tasks.isEmpty()) {
            return null;
        }
        BigDecimal total = costMapper.selectList(new LambdaQueryWrapper<EvalCostItem>()
                        .eq(EvalCostItem::getTaskId, tasks.get(0).getTaskId())).stream()
                .map(EvalCostItem::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return total.divide(BigDecimal.valueOf(10000), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal expectedOf(EvalStrategy strategy, String code) {
        for (Map<String, Object> item : preMetricsOf(strategy.getPreMetrics())) {
            if (code.equals(String.valueOf(item.get("code")))) {
                Object value = item.get("expected");
                if (value == null || !StringUtils.hasText(String.valueOf(value))) {
                    return null;
                }
                try {
                    return new BigDecimal(String.valueOf(value));
                } catch (NumberFormatException ex) {
                    return null;
                }
            }
        }
        return null;
    }

    private void validate(StrategyRequest request) {
        if (!StringUtils.hasText(request.name())) {
            throw new ServiceException("请填写策略名称");
        }
        if (request.name().strip().length() > 100) {
            throw new ServiceException("策略名称不能超过100字");
        }
        if (request.linkedPlanId() != null) {
            // 只能绑定本机构已发布预案，避免跨机构引用
            PlanDoc plan = planDocMapper.selectById(request.linkedPlanId());
            if (plan == null || !Objects.equals(bizScope.currentOrgId(), plan.getOrgId())) {
                throw new ServiceException("关联预案不存在或不属于本机构");
            }
            if (!"PUBLISHED".equals(plan.getStatus())) {
                throw new ServiceException("只能关联已发布的预案");
            }
        }
        if (request.preMetrics() != null) {
            for (Map<String, Object> item : request.preMetrics()) {
                Object value = item.get("expected");
                if (value != null && StringUtils.hasText(String.valueOf(value))) {
                    try {
                        new BigDecimal(String.valueOf(value));
                    } catch (NumberFormatException ex) {
                        throw new ServiceException("预期指标必须是数字");
                    }
                }
            }
        }
    }

    private void apply(EvalStrategy strategy, StrategyRequest request) {
        strategy.setName(request.name().strip());
        strategy.setScenarioCategory(trim(request.scenarioCategory(), 50));
        strategy.setDescription(trim(request.description(), 1000));
        strategy.setLinkedPlanId(request.linkedPlanId());
        strategy.setPreMetrics(normalizeMetrics(request.preMetrics()));
    }

    private String normalizeMetrics(List<Map<String, Object>> inputs) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String[] metric : METRICS) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", metric[0]);
            row.put("name", metric[1]);
            row.put("unit", metric[2]);
            Object expected = null;
            if (inputs != null) {
                for (Map<String, Object> input : inputs) {
                    if (metric[0].equals(String.valueOf(input.get("code")))) {
                        expected = input.get("expected");
                    }
                }
            }
            row.put("expected", expected);
            rows.add(row);
        }
        try {
            return objectMapper.writeValueAsString(rows);
        } catch (Exception ex) {
            throw new ServiceException("预期指标保存失败");
        }
    }

    private List<Map<String, Object>> preMetricsOf(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {
            });
        } catch (Exception ex) {
            return List.of();
        }
    }

    private void decorate(EvalStrategy strategy) {
        strategy.setPreMetricList(preMetricsOf(strategy.getPreMetrics()));
        if (strategy.getLinkedPlanId() != null) {
            PlanDoc plan = planDocMapper.selectById(strategy.getLinkedPlanId());
            strategy.setLinkedPlanName(plan == null ? null : plan.getPlanName());
        }
    }

    private EvalStrategy requireReadable(Long strategyId) {
        EvalStrategy strategy = strategyMapper.selectById(strategyId);
        if (strategy == null) {
            throw new ServiceException("策略不存在");
        }
        bizScope.assertReadable(strategy.getOrgId());
        return strategy;
    }

    private EvalStrategy requireLocal(Long strategyId) {
        EvalStrategy strategy = requireReadable(strategyId);
        bizScope.assertLocalWrite();
        if (!Objects.equals(bizScope.currentOrgId(), strategy.getOrgId())) {
            throw new ServiceException("只能维护本机构的策略");
        }
        if (!STATUSES.contains(strategy.getStatus())) {
            throw new ServiceException("策略状态异常");
        }
        return strategy;
    }

    private String trim(String value, int max) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String text = value.strip();
        return text.length() > max ? text.substring(0, max) : text;
    }
}
