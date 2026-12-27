package com.jtzn.emergency.visualization.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.evaluation.entity.EvalCostItem;
import com.jtzn.emergency.evaluation.entity.EvalIndicator;
import com.jtzn.emergency.evaluation.entity.EvalLossItem;
import com.jtzn.emergency.evaluation.entity.EvalReplay;
import com.jtzn.emergency.evaluation.entity.EvalReplayNode;
import com.jtzn.emergency.evaluation.entity.EvalReward;
import com.jtzn.emergency.evaluation.entity.EvalScore;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalCostItemMapper;
import com.jtzn.emergency.evaluation.mapper.EvalIndicatorMapper;
import com.jtzn.emergency.evaluation.mapper.EvalLossItemMapper;
import com.jtzn.emergency.evaluation.mapper.EvalRewardMapper;
import com.jtzn.emergency.evaluation.mapper.EvalScoreMapper;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 按评估任务与过程再现内容生成报告草稿的摘要、正文与数据确认状态。
 */
@Component
@RequiredArgsConstructor
public class ReportDraftBuilder {

    private static final Map<String, String> REPORT_TYPE = Map.of(
            "SYSTEM", "EVAL_SYSTEM", "CAPABILITY", "EVAL_CAPABILITY", "PLAN", "EVAL_PLAN",
            "EFFECT", "EVAL_EFFECT", "LOSS", "EVAL_LOSS");
    private static final Map<String, String> CAPABILITY_SPECIALTY_TITLES = Map.of(
            "EVAL_TEAM", "应急队伍评估报告",
            "EVAL_RESOURCE", "应急资源评估报告",
            "EVAL_EQUIPMENT", "应急装备评估报告",
            "EVAL_TECH", "应急技术评估报告");
    private static final Map<String, List<String>> CAPABILITY_SPECIALTY_KEYWORDS = Map.of(
            "EVAL_TEAM", List.of("队伍", "力量", "人员"),
            "EVAL_RESOURCE", List.of("资源", "物资"),
            "EVAL_EQUIPMENT", List.of("装备", "设备"),
            "EVAL_TECH", List.of("技术", "通信", "指挥"));
    private static final Map<String, String> TEMPLATE_CODE = Map.of(
            "SYSTEM", "REPORT_EVAL_SYSTEM", "CAPABILITY", "REPORT_EVAL_CAPABILITY",
            "PLAN", "REPORT_EVAL_PLAN", "EFFECT", "REPORT_EVAL_EFFECT", "LOSS", "REPORT_EVAL_LOSS");
    private static final Map<String, String> COST_LABELS = Map.of(
            "MATERIAL", "物资", "EQUIPMENT", "装备", "LABOR", "人员", "VEHICLE", "车辆", "OTHER", "其他");
    private static final Map<String, String> LOSS_LABELS = Map.of(
            "CASUALTY", "人员伤亡", "ROAD_PROPERTY", "路产损失", "VEHICLE", "车辆损失",
            "TOLL", "通行费损失", "ENVIRONMENT", "环境影响", "SOCIAL", "社会影响");
    private static final Map<String, String> REWARD_LABELS = Map.of(
            "REWARD", "奖励建议", "DUTY", "责任认定建议");
    private static final Map<String, String> REWARD_STATUS_LABELS = Map.of(
            "PENDING", "待确认", "CONFIRMED", "已确认", "ADJUSTED", "已调整", "REVOKED", "已撤销");

    private final EvalScoreMapper scoreMapper;
    private final EvalIndicatorMapper indicatorMapper;
    private final EvalCostItemMapper costMapper;
    private final EvalLossItemMapper lossMapper;
    private final EvalRewardMapper rewardMapper;
    private final EventOutcomeMapper outcomeMapper;
    private final PlanDocMapper planDocMapper;
    private final SysOrgMapper orgMapper;
    private final CommonTemplateService templateService;
    private final ObjectMapper objectMapper;

    public record Draft(String reportType, String title, String summary, String contentJson,
                        String dataStatusJson, String period) {
    }

    public String reportTypeOf(String evalType) {
        return REPORT_TYPE.getOrDefault(evalType, "EVAL_SYSTEM");
    }

    /**
     * 评估任务报告草稿（兼容综合报告与能力评估 4 类专项报告）。
     *
     * @param task                任务
     * @return 草稿内容
     */
    public Draft forTask(EvalTask task) {
        return forTask(task, null);
    }

    /**
     * 按指定报告类型生成评估任务报告草稿；能力评估支持队伍/资源/装备/技术四类专项。
     *
     * @param task                任务
     * @param requestedReportType 请求的报告类型，为空或非专项时按任务默认类型生成
     * @return 草稿内容
     */
    public Draft forTask(EvalTask task, String requestedReportType) {
        String specialty = "CAPABILITY".equals(task.getEvalType())
                && requestedReportType != null
                && CAPABILITY_SPECIALTY_TITLES.containsKey(requestedReportType)
                ? requestedReportType : null;
        List<Map<String, Object>> tables = new ArrayList<>();
        Map<String, Object> scores = scoreTable(task, specialty);
        if (!((List<?>) scores.get("rows")).isEmpty()) {
            tables.add(scores);
        }
        if ("EFFECT".equals(task.getEvalType())) {
            tables.add(outcomeTable(task));
        }
        if ("LOSS".equals(task.getEvalType())) {
            tables.add(costTable(task));
            tables.add(lossTable(task));
            tables.add(rewardTable(task));
        }
        List<Map<String, Object>> statuses = dataStatuses(task);
        if (!statuses.isEmpty()) {
            // 体系/能力/预案评估没有核定状态行时不产出空表
            tables.add(statusTable(statuses));
        }
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("conclusion", splitLines(task.getConclusion()));
        content.put("problems", splitLines(task.getProblems()));
        content.put("suggestions", splitLines(task.getSuggestions()));
        content.put("tables", tables);
        String reportType = specialty != null ? specialty : reportTypeOf(task.getEvalType());
        String title = specialty != null
                ? CAPABILITY_SPECIALTY_TITLES.get(specialty) + " · " + safe(task.getObjectName())
                + (StringUtils.hasText(task.getPeriod()) ? "（" + task.getPeriod() + "）" : "")
                : titleOf(task);
        return new Draft(reportType, title, summaryOf(task), toJson(content), toJson(statuses), task.getPeriod());
    }

    /**
     * 事件流程再现报告草稿。
     *
     * @param task   任务
     * @param replay 再现
     * @param nodes  节点
     * @return 草稿内容
     */
    public Draft forReplay(EvalTask task, EvalReplay replay, List<EvalReplayNode> nodes) {
        List<Map<String, Object>> tables = new ArrayList<>();
        Map<String, Object> nodeTable = new LinkedHashMap<>();
        nodeTable.put("title", "再现节点");
        nodeTable.put("headers", List.of("时间", "阶段", "节点", "操作人", "距上一节点（分钟）", "关键节点"));
        List<List<String>> nodeRows = new ArrayList<>();
        for (EvalReplayNode node : nodes) {
            nodeRows.add(List.of(format(node.getNodeTime() == null ? null : node.getNodeTime().toString()),
                    stageLabel(node.getStage()), safe(node.getTitle()), safe(node.getActor()),
                    node.getDurationMinutes() == null ? "—" : String.valueOf(node.getDurationMinutes()),
                    Integer.valueOf(1).equals(node.getIsKey()) ? "是" : "否"));
        }
        nodeTable.put("rows", nodeRows);
        tables.add(nodeTable);
        Map<String, Object> keyTable = new LinkedHashMap<>();
        keyTable.put("title", "大事记");
        keyTable.put("headers", List.of("时间", "节点", "详情"));
        List<List<String>> keyRows = nodes.stream()
                .filter(node -> Integer.valueOf(1).equals(node.getIsKey()))
                .map(node -> List.of(format(node.getNodeTime() == null ? null : node.getNodeTime().toString()),
                        safe(node.getTitle()), safe(node.getDetail())))
                .toList();
        keyTable.put("rows", keyRows);
        tables.add(keyTable);

        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("eventTitle", safe(task.getObjectName()));
        vars.put("nodeCount", String.valueOf(nodes.size()));
        vars.put("keyCount", String.valueOf(keyRows.size()));
        String summary = templateService.report(task.getOrgId(), "REPORT_EVAL_REPLAY", vars);
        if (!StringUtils.hasText(summary)) {
            summary = "还原了事件“" + safe(task.getObjectName()) + "”从上报到结束的全过程，共"
                    + nodes.size() + "个节点，其中关键节点" + keyRows.size() + "个。";
        }
        List<Map<String, Object>> statuses = new ArrayList<>();
        statuses.add(status("过程再现", "已完成"));
        tables.add(statusTable(statuses));
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("conclusion", splitLines(summary));
        content.put("problems", List.of());
        content.put("suggestions", List.of());
        content.put("tables", tables);
        return new Draft("EVAL_REPLAY", "事件流程再现报告 · " + safe(task.getObjectName()), summary,
                toJson(content), toJson(statuses), task.getPeriod());
    }

    // ------------------------------------------------------------------ 表格
    private Map<String, Object> scoreTable(EvalTask task, String specialty) {
        List<EvalIndicator> all = task.getIndicatorSystemId() == null ? List.of()
                : indicatorMapper.selectList(new LambdaQueryWrapper<EvalIndicator>()
                .eq(EvalIndicator::getSystemId, task.getIndicatorSystemId())
                .orderByAsc(EvalIndicator::getLevel)
                .orderByAsc(EvalIndicator::getSortOrder));
        List<String> keywords = specialty == null ? List.of()
                : CAPABILITY_SPECIALTY_KEYWORDS.getOrDefault(specialty, List.of());
        Map<Long, String> dimensions = all.stream().filter(item -> Integer.valueOf(1).equals(item.getLevel()))
                .collect(Collectors.toMap(EvalIndicator::getIndicatorId, EvalIndicator::getIndicatorName,
                        (a, b) -> a, HashMap::new));
        Map<Long, EvalScore> scores = scoreMapper.selectList(new LambdaQueryWrapper<EvalScore>()
                        .eq(EvalScore::getTaskId, task.getTaskId())).stream()
                .collect(Collectors.toMap(EvalScore::getIndicatorId, item -> item, (a, b) -> a, HashMap::new));
        Map<String, Object> table = new LinkedHashMap<>();
        table.put("title", specialty == null ? "指标评分" : CAPABILITY_SPECIALTY_TITLES.get(specialty) + "指标明细");
        boolean effect = "EFFECT".equals(task.getEvalType());
        table.put("headers", effect
                ? List.of("维度", "指标", "权重", "预判或目标", "实际", "差异", "得分", "说明")
                : List.of("维度", "指标", "权重", "得分", "不适用", "说明"));
        List<List<String>> rows = new ArrayList<>();
        for (EvalIndicator indicator : all) {
            if (!Integer.valueOf(2).equals(indicator.getLevel())) {
                continue;
            }
            String dimName = dimensions.getOrDefault(indicator.getParentId(), "");
            if (!keywords.isEmpty()) {
                String combined = dimName + " " + safe(indicator.getIndicatorName());
                boolean hit = keywords.stream().anyMatch(combined::contains);
                if (!hit) {
                    continue;
                }
            }
            EvalScore score = scores.get(indicator.getIndicatorId());
            List<String> row = new ArrayList<>();
            row.add(dimName);
            row.add(safe(indicator.getIndicatorName()));
            row.add(indicator.getWeight() == null ? "" : indicator.getWeight().toPlainString());
            if (effect) {
                row.add(score == null ? "" : safe(score.getTargetText()));
                row.add(score == null ? "" : safe(score.getActualText()));
                row.add(score == null ? "" : safe(score.getDiffText()));
            }
            row.add(score == null || score.getScore() == null ? "—" : score.getScore().toPlainString());
            if (!effect) {
                row.add(score != null && Integer.valueOf(1).equals(score.getNotApplicable()) ? "是" : "否");
            }
            row.add(score == null ? "" : safe(score.getRemark()));
            rows.add(row);
        }
        table.put("rows", rows);
        return table;
    }

    private Map<String, Object> outcomeTable(EvalTask task) {
        EventOutcome outcome = outcomeMapper.selectOne(new LambdaQueryWrapper<EventOutcome>()
                .eq(EventOutcome::getEventId, task.getEventId()).last("LIMIT 1"));
        Map<String, Object> table = new LinkedHashMap<>();
        table.put("title", "处置结果");
        table.put("headers", List.of("上报时间", "到场时间", "恢复通行时间", "结束时间",
                "死亡人数", "受伤人数", "直接经济损失（万元）", "间接经济损失（万元）"));
        table.put("rows", outcome == null ? List.of() : List.of(List.of(
                format(outcome.getReportedAt() == null ? null : outcome.getReportedAt().toString()),
                format(outcome.getArrivedAt() == null ? null : outcome.getArrivedAt().toString()),
                format(outcome.getRecoveredAt() == null ? null : outcome.getRecoveredAt().toString()),
                format(outcome.getClosedAt() == null ? null : outcome.getClosedAt().toString()),
                String.valueOf(outcome.getDeathCount() == null ? 0 : outcome.getDeathCount()),
                String.valueOf(outcome.getInjuryCount() == null ? 0 : outcome.getInjuryCount()),
                amount(outcome.getDirectLoss()), amount(outcome.getIndirectLoss()))));
        return table;
    }

    private Map<String, Object> costTable(EvalTask task) {
        List<EvalCostItem> items = costMapper.selectList(new LambdaQueryWrapper<EvalCostItem>()
                .eq(EvalCostItem::getTaskId, task.getTaskId()));
        Map<String, Object> table = new LinkedHashMap<>();
        table.put("title", "处置成本明细");
        table.put("headers", List.of("类别", "名称", "数量", "单位", "单价（元）", "金额（元）", "来源"));
        List<List<String>> rows = items.stream().map(item -> List.of(
                COST_LABELS.getOrDefault(item.getCategory(), item.getCategory()),
                safe(item.getItemName()),
                amount(item.getQuantity()),
                safe(item.getUnit()),
                amount(item.getUnitPrice()),
                amount(item.getAmount()),
                "AUTO".equals(item.getSourceType()) ? "自动带入" : "人工录入")).collect(Collectors.toList());
        BigDecimal total = items.stream().map(EvalCostItem::getAmount).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        rows.add(List.of("合计", "", "", "", "", amount(total), ""));
        table.put("rows", rows);
        return table;
    }

    private Map<String, Object> lossTable(EvalTask task) {
        List<EvalLossItem> items = lossMapper.selectList(new LambdaQueryWrapper<EvalLossItem>()
                .eq(EvalLossItem::getTaskId, task.getTaskId()));
        Map<String, Object> table = new LinkedHashMap<>();
        table.put("title", "灾害损失明细");
        table.put("headers", List.of("类别", "损失项目", "数量", "单位", "金额（万元）", "核定依据"));
        List<List<String>> rows = items.stream().map(item -> List.of(
                LOSS_LABELS.getOrDefault(item.getCategory(), item.getCategory()),
                safe(item.getItemName()),
                amount(item.getQuantity()),
                safe(item.getUnit()),
                amount(item.getAmount()),
                safe(item.getBasis()))).collect(Collectors.toList());
        // 末尾补合计行，便于直接读出损失总额
        BigDecimal total = items.stream().map(EvalLossItem::getAmount)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        rows.add(List.of("合计", "全部损失项目", "—", "—", amount(total), "—"));
        table.put("rows", rows);
        return table;
    }

    private Map<String, Object> rewardTable(EvalTask task) {
        List<EvalReward> items = rewardMapper.selectList(new LambdaQueryWrapper<EvalReward>()
                .eq(EvalReward::getTaskId, task.getTaskId()));
        Map<String, Object> table = new LinkedHashMap<>();
        table.put("title", "奖励与责任");
        table.put("headers", List.of("类型", "对象", "事迹或问题", "建议措施", "状态"));
        table.put("rows", items.stream().map(item -> List.of(
                REWARD_LABELS.getOrDefault(item.getKind(), item.getKind()),
                safe(item.getTargetName()),
                safe(item.getDeed()),
                safe(item.getMeasure()),
                REWARD_STATUS_LABELS.getOrDefault(item.getStatus(), item.getStatus()))).collect(Collectors.toList()));
        return table;
    }

    private Map<String, Object> statusTable(List<Map<String, Object>> statuses) {
        Map<String, Object> table = new LinkedHashMap<>();
        table.put("title", "数据确认状态");
        table.put("headers", List.of("数据", "状态"));
        table.put("rows", statuses.stream()
                .map(item -> List.of(String.valueOf(item.get("label")), String.valueOf(item.get("status"))))
                .collect(Collectors.toList()));
        return table;
    }

    private List<Map<String, Object>> dataStatuses(EvalTask task) {
        List<Map<String, Object>> statuses = new ArrayList<>();
        if ("EFFECT".equals(task.getEvalType()) || "LOSS".equals(task.getEvalType())) {
            statuses.add(status("过程再现", replayStatus(task.getReplayStatus())));
        }
        if ("LOSS".equals(task.getEvalType())) {
            statuses.add(status("处置成本", verifyStatus(task.getCostStatus())));
            statuses.add(status("灾害损失", verifyStatus(task.getLossStatus())));
        }
        return statuses;
    }

    // ------------------------------------------------------------------ 摘要与标题
    private String titleOf(EvalTask task) {
        String name = safe(task.getObjectName());
        return switch (task.getEvalType()) {
            case "SYSTEM" -> "应急体系评估报告 · " + name + (StringUtils.hasText(task.getPeriod()) ? "（" + task.getPeriod() + "）" : "");
            case "CAPABILITY" -> "应急能力评估报告 · " + name + (StringUtils.hasText(task.getPeriod()) ? "（" + task.getPeriod() + "）" : "");
            case "PLAN" -> "预案评估报告 · " + name;
            case "EFFECT" -> "处置效果评估报告 · " + name;
            case "LOSS" -> "灾害损失评估报告 · " + name;
            default -> "评估报告 · " + name;
        };
    }

    private String summaryOf(EvalTask task) {
        Map<String, String> vars = new LinkedHashMap<>();
        SysOrg org = orgMapper.selectById(task.getOrgId());
        vars.put("orgName", org == null ? "" : org.getOrgName());
        vars.put("period", safe(task.getPeriod()));
        vars.put("score", task.getTotalScore() == null ? "—" : task.getTotalScore().toPlainString());
        vars.put("grade", safe(task.getGrade()));
        vars.put("planName", safe(task.getObjectName()));
        vars.put("eventTitle", safe(task.getObjectName()));
        if ("PLAN".equals(task.getEvalType()) && task.getPlanId() != null) {
            PlanDoc plan = planDocMapper.selectById(task.getPlanId());
            if (plan != null) {
                vars.put("planName", plan.getPlanName());
                vars.put("version", safe(plan.getVersion()));
            }
        }
        if ("LOSS".equals(task.getEvalType())) {
            BigDecimal cost = costMapper.selectList(new LambdaQueryWrapper<EvalCostItem>()
                            .eq(EvalCostItem::getTaskId, task.getTaskId())).stream()
                    .map(EvalCostItem::getAmount).filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal loss = lossMapper.selectList(new LambdaQueryWrapper<EvalLossItem>()
                            .eq(EvalLossItem::getTaskId, task.getTaskId())).stream()
                    .map(EvalLossItem::getAmount).filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            vars.put("cost", amount(cost));
            vars.put("loss", amount(loss));
        }
        String summary = templateService.report(task.getOrgId(),
                TEMPLATE_CODE.getOrDefault(task.getEvalType(), "REPORT_EVAL_SYSTEM"), vars);
        if (!StringUtils.hasText(summary)) {
            summary = vars.get("orgName") + "完成了" + safe(task.getTitle()) + "，综合得分"
                    + vars.get("score") + "分。";
        }
        List<String> unconfirmed = dataStatuses(task).stream()
                .filter(item -> !"已核定".equals(item.get("status")) && !"已完成".equals(item.get("status"))
                        && !"无需再现".equals(item.get("status")))
                .map(item -> String.valueOf(item.get("label")))
                .toList();
        if (!unconfirmed.isEmpty()) {
            summary = summary + "本报告生成时，" + String.join("、", unconfirmed) + "尚未完成。";
        }
        return summary;
    }

    // ------------------------------------------------------------------ 工具
    private Map<String, Object> status(String label, String status) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("label", label);
        row.put("status", status);
        return row;
    }

    private String replayStatus(String status) {
        return switch (status == null ? "" : status) {
            case "REPLAYED" -> "已完成";
            case "NOT_REQUIRED" -> "无需再现";
            default -> "未再现";
        };
    }

    private String verifyStatus(String status) {
        return switch (status == null ? "" : status) {
            case "CONFIRMED" -> "已核定";
            case "PENDING" -> "待核定";
            default -> "未建账";
        };
    }

    private String stageLabel(String stage) {
        return switch (stage == null ? "" : stage) {
            case "REPORT" -> "上报";
            case "TRANSFER" -> "流转";
            case "DISPOSE" -> "处置";
            case "COMMAND" -> "指挥调度";
            default -> "其他";
        };
    }

    private List<String> splitLines(String text) {
        if (!StringUtils.hasText(text)) {
            return List.of();
        }
        return text.lines().map(String::strip).filter(StringUtils::hasText).toList();
    }

    private String amount(BigDecimal value) {
        return value == null ? "0.00" : value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String format(String value) {
        return value == null ? "—" : value.replace('T', ' ');
    }

    /** 统一走 CsvExportUtils，防公式注入口径全平台一致。 */
    private String safe(String value) {
        return com.jtzn.emergency.common.export.CsvExportUtils.safe(value);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "{}";
        }
    }
}
