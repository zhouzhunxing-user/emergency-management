package com.jtzn.emergency.event.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.common.sequence.BizNoGenerator;
import com.jtzn.emergency.evaluation.entity.EvalCostItem;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalCostItemMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.pojo.ImportFailureVO;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.entity.PlanEventLog;
import com.jtzn.emergency.plan.mapper.PlanEventLogMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 历史事件导入：逐行校验并写入事件、处置结果与时间线，可选写入处置成本。
 * <p>
 * 每行独立事务，校验不通过的行不导入并返回失败原因，见《开发总纲》4.6 节。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HistoricalEventImportService {

    /** 导入模板表头（金额列注明单位，避免 12.5 万元被误读为 12.5 元） */
    public static final List<String> TEMPLATE_HEADERS = List.of(
            "外部事件编号", "事件标题", "事件类别", "事件等级", "所属单位", "发生时间", "上报时间",
            "到场时间", "恢复通行时间", "结束时间", "路段", "方向", "区域", "位置", "死亡人数",
            "受伤人数", "直接经济损失（万元）", "间接经济损失（万元）", "处置成本（元）",
            "初判原因", "调查结论", "事件描述");

    /** 模板示例行：给出带单位的明确数值示例 */
    public static final List<Object> TEMPLATE_SAMPLE_ROW = List.of(
            "HIST-DEMO-001", "示例：京石高速K100追尾事故", "交通事故", "Ⅲ级", "京石分公司",
            "2026-01-15 08:30:00", "2026-01-15 08:35:00", "2026-01-15 08:55:00",
            "2026-01-15 10:10:00", "2026-01-15 11:00:00", "京石高速", "北京方向", "K100-K102",
            "K100+200 处", "0", "2", "12.5", "3.2", "35000",
            "雨天路滑", "后车未保持安全车距", "示例行，导入前请删除");

    private static final Set<String> LEVELS = Set.of("Ⅰ级", "Ⅱ级", "Ⅲ级", "Ⅳ级");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");
    /** 业务时区：北京时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final PlanEventMapper eventMapper;
    private final PlanEventLogMapper logMapper;
    private final EventOutcomeMapper outcomeMapper;
    private final SysOrgMapper orgMapper;
    private final EvalTaskMapper taskMapper;
    private final EvalCostItemMapper costItemMapper;
    private final BizScope bizScope;
    private final PlatformTransactionManager transactionManager;
    private final BizNoGenerator bizNoGenerator;

    /**
     * 导入一行 Excel 数据。构造时归一化表头（去掉金额单位后缀），
     * 使新旧模板（「直接经济损失」/「直接经济损失（万元）」）都能正确取值。
     *
     * @param rowNumber 行号
     * @param values    表头 → 单元格文本
     */
    public record ExcelRow(int rowNumber, Map<String, String> values) {

        public ExcelRow {
            Map<String, String> normalized = new LinkedHashMap<>();
            if (values != null) {
                values.forEach((key, value) -> normalized.put(canonicalHeader(key), value));
            }
            values = normalized;
        }
    }

    /**
     * 归一化表头：去掉金额单位后缀与空白，兼容旧模板。
     *
     * @param header 原始表头
     * @return 归一化表头
     */
    public static String canonicalHeader(String header) {
        if (header == null) {
            return "";
        }
        String value = header.strip();
        for (String unit : List.of("（万元）", "(万元)", "（元）", "(元)")) {
            if (value.endsWith(unit)) {
                value = value.substring(0, value.length() - unit.length()).strip();
            }
        }
        return value;
    }

    /**
     * 校验导入文件表头是否包含模板全部列（兼容带单位与不带单位的写法）。
     *
     * @param header 文件实际表头
     * @return 是否通过
     */
    public static boolean acceptsHeader(List<String> header) {
        if (header == null || header.isEmpty()) {
            return false;
        }
        List<String> actual = header.stream().map(HistoricalEventImportService::canonicalHeader).toList();
        return TEMPLATE_HEADERS.stream()
                .map(HistoricalEventImportService::canonicalHeader)
                .allMatch(actual::contains);
    }

    /**
     * 批量导入，逐行独立事务。
     *
     * @param rows 数据行
     * @return 失败明细
     */
    public List<ImportFailureVO> importRows(List<ExcelRow> rows) {
        Map<String, Long> orgIds = orgIdsByName();
        List<ImportFailureVO> failures = new ArrayList<>();
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (ExcelRow row : rows) {
            try {
                template.executeWithoutResult(status -> importOne(row, orgIds));
            } catch (ServiceException ex) {
                failures.add(failure(row, ex.getMessage()));
            } catch (org.springframework.security.access.AccessDeniedException ex) {
                failures.add(failure(row, ex.getMessage()));
            } catch (RuntimeException ex) {
                log.warn("历史事件导入失败：第 {} 行", row.rowNumber(), ex);
                failures.add(failure(row, "导入失败，请检查数据是否完整"));
            }
        }
        return failures;
    }

    /**
     * 导入单行：校验、写事件、处置结果、时间线与处置成本。
     */
    private void importOne(ExcelRow row, Map<String, Long> orgIds) {
        Map<String, String> cells = row.values();
        int rowNo = row.rowNumber();
        String externalNo = required(cells, "外部事件编号", rowNo);
        String title = required(cells, "事件标题", rowNo);
        String category = required(cells, "事件类别", rowNo);
        String orgName = required(cells, "所属单位", rowNo);
        LocalDateTime occurredAt = dateTime(cells, "发生时间", rowNo, true);
        String level = text(cells, "事件等级");
        if (StringUtils.hasText(level) && !LEVELS.contains(level)) {
            throw new ServiceException("第 " + rowNo + " 行：事件等级应为Ⅰ级、Ⅱ级、Ⅲ级或Ⅳ级");
        }
        Long orgId = orgIds.get(orgName);
        if (orgId == null) {
            throw new ServiceException("第 " + rowNo + " 行：所属单位不存在");
        }
        bizScope.assertWritable(orgId);
        long duplicated = eventMapper.selectCount(new LambdaQueryWrapper<PlanEvent>()
                .eq(PlanEvent::getOrgId, orgId)
                .eq(PlanEvent::getExternalEventNo, externalNo));
        if (duplicated > 0) {
            throw new ServiceException("第 " + rowNo + " 行：外部事件编号已存在");
        }
        LocalDateTime reportedAt = dateTime(cells, "上报时间", rowNo, false);
        LocalDateTime arrivedAt = dateTime(cells, "到场时间", rowNo, false);
        LocalDateTime recoveredAt = dateTime(cells, "恢复通行时间", rowNo, false);
        LocalDateTime closedAt = dateTime(cells, "结束时间", rowNo, false);
        checkTimeOrder(rowNo, occurredAt, reportedAt, arrivedAt, recoveredAt, closedAt);
        Integer deathCount = integer(cells, "死亡人数", rowNo);
        Integer injuryCount = integer(cells, "受伤人数", rowNo);
        BigDecimal directLoss = decimal(cells, "直接经济损失", rowNo);
        BigDecimal indirectLoss = decimal(cells, "间接经济损失", rowNo);
        BigDecimal disposalCost = decimal(cells, "处置成本", rowNo);

        // 上报时间缺失保持 null，不再用发生时间伪造（避免污染响应时效统计）
        LocalDateTime reportedFinal = reportedAt;
        LocalDateTime closedFinal = closedAt != null ? closedAt
                : recoveredAt != null ? recoveredAt : arrivedAt != null ? arrivedAt
                : reportedAt != null ? reportedAt : occurredAt;

        PlanEvent event = new PlanEvent();
        event.setOrgId(orgId);
        event.setEventNo(nextEventNo(occurredAt));
        event.setTitle(title);
        event.setCategory(category);
        event.setLevel(StringUtils.hasText(level) ? level : null);
        event.setLevelSource(StringUtils.hasText(level) ? "历史导入" : "待人工确认");
        event.setImpactSource("历史导入");
        event.setRoad(text(cells, "路段"));
        event.setDirection(text(cells, "方向"));
        event.setRegion(text(cells, "区域"));
        event.setLocation(text(cells, "位置"));
        event.setOccurredAt(occurredAt);
        event.setReportedAt(reportedFinal);
        event.setStartedAt(arrivedAt);
        event.setClosedAt(closedFinal);
        event.setStatus("CLOSED");
        event.setSourceType("HISTORY_IMPORT");
        event.setDataSource("HISTORY_IMPORT");
        event.setIsHistory(1);
        event.setOutcomeStatus("CONFIRMED");
        event.setSourceSystem("历史事件导入");
        event.setExternalEventNo(externalNo);
        event.setReporter("历史导入");
        event.setDescription(text(cells, "事件描述"));
        event.setCasualties(casualties(deathCount, injuryCount));
        eventMapper.insert(event);

        EventOutcome outcome = new EventOutcome();
        outcome.setEventId(event.getEventId());
        outcome.setOrgId(orgId);
        outcome.setReportedAt(reportedFinal);
        outcome.setArrivedAt(arrivedAt);
        outcome.setRecoveredAt(recoveredAt);
        outcome.setClosedAt(closedFinal);
        outcome.setDeathCount(deathCount == null ? 0 : deathCount);
        outcome.setInjuryCount(injuryCount == null ? 0 : injuryCount);
        outcome.setDirectLoss(directLoss);
        outcome.setIndirectLoss(indirectLoss);
        outcome.setCauseJudged(text(cells, "初判原因"));
        outcome.setCauseInvestigated(text(cells, "调查结论"));
        outcome.setDisposalSummary(text(cells, "事件描述"));
        outcome.setDataSource("HISTORY_IMPORT");
        outcome.setConfirmed(1);
        outcome.setConfirmedBy(bizScope.userId());
        outcome.setConfirmedAt(LocalDateTime.now(BUSINESS_ZONE));
        outcomeMapper.insert(outcome);

        PlanEventLog timeline = new PlanEventLog();
        timeline.setOrgId(orgId);
        timeline.setEventId(event.getEventId());
        timeline.setAction("IMPORT");
        timeline.setTitle("历史事件导入");
        timeline.setContent("外部事件编号：" + externalNo + "；来源：" + text(cells, "所属单位"));
        timeline.setOperator("历史导入");
        timeline.setLogTime(LocalDateTime.now(BUSINESS_ZONE));
        logMapper.insert(timeline);

        if (disposalCost != null && disposalCost.compareTo(BigDecimal.ZERO) > 0) {
            writeCost(event, disposalCost);
        }
    }

    /**
     * 处置成本写入灾害损失评估任务，保证统计口径与手动录入一致。
     */
    private void writeCost(PlanEvent event, BigDecimal disposalCost) {
        EvalTask task = new EvalTask();
        task.setTaskNo(nextLossTaskNo());
        task.setEvalType("LOSS");
        task.setOrgId(event.getOrgId());
        task.setObjectType("EVENT");
        task.setObjectId(event.getEventId());
        task.setObjectName(event.getTitle());
        // 期间与其他入口统一为「YYYY年度」，避免统计与防重口径分裂
        task.setPeriod(event.getOccurredAt().getYear() + "年度");
        // 历史导入合成的成本任务不进入真实评估列表与覆盖率统计
        task.setIsHistory(1);
        task.setEventId(event.getEventId());
        task.setTitle("历史事件处置成本-" + event.getEventNo());
        task.setStatus("CONFIRMED");
        task.setReplayStatus("NOT_REQUIRED");
        task.setCostStatus("CONFIRMED");
        task.setLossStatus("NONE");
        task.setEvaluatorId(bizScope.userId());
        task.setEvaluatedAt(LocalDateTime.now(BUSINESS_ZONE));
        task.setConfirmedBy(bizScope.userId());
        task.setConfirmedAt(LocalDateTime.now(BUSINESS_ZONE));
        taskMapper.insert(task);

        EvalCostItem item = new EvalCostItem();
        item.setTaskId(task.getTaskId());
        item.setEventId(event.getEventId());
        item.setOrgId(event.getOrgId());
        item.setCategory("OTHER");
        item.setItemName("历史事件处置成本");
        item.setSpec("历史事件导入");
        item.setQuantity(BigDecimal.ONE);
        item.setUnit("项");
        item.setUnitPrice(disposalCost);
        item.setAmount(disposalCost);
        item.setSourceType("MANUAL");
        item.setNote("历史事件导入");
        costItemMapper.insert(item);
    }

    /**
     * 时间先后顺序校验：发生、上报、到场、恢复、结束依次不早于前一项。
     */
    private void checkTimeOrder(int rowNo, LocalDateTime occurredAt, LocalDateTime reportedAt,
                                LocalDateTime arrivedAt, LocalDateTime recoveredAt, LocalDateTime closedAt) {
        Map<String, LocalDateTime> chain = new LinkedHashMap<>();
        chain.put("发生时间", occurredAt);
        if (reportedAt != null) {
            chain.put("上报时间", reportedAt);
        }
        if (arrivedAt != null) {
            chain.put("到场时间", arrivedAt);
        }
        if (recoveredAt != null) {
            chain.put("恢复通行时间", recoveredAt);
        }
        if (closedAt != null) {
            chain.put("结束时间", closedAt);
        }
        String previousLabel = null;
        LocalDateTime previous = null;
        for (Map.Entry<String, LocalDateTime> entry : chain.entrySet()) {
            if (previous != null && entry.getValue().isBefore(previous)) {
                throw new ServiceException("第 " + rowNo + " 行：" + entry.getKey() + "早于" + previousLabel);
            }
            previousLabel = entry.getKey();
            previous = entry.getValue();
        }
    }

    private Map<String, Long> orgIdsByName() {
        Map<String, Long> result = new HashMap<>();
        for (SysOrg org : orgMapper.selectList(null)) {
            if (StringUtils.hasText(org.getOrgName())) {
                result.putIfAbsent(org.getOrgName().strip(), org.getOrgId());
            }
        }
        return result;
    }

    private String nextEventNo(LocalDateTime occurredAt) {
        String prefix = "EV-" + occurredAt.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        List<PlanEvent> rows = eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                .select(PlanEvent::getEventNo)
                .likeRight(PlanEvent::getEventNo, prefix));
        int max = 0;
        for (PlanEvent row : rows) {
            String no = row.getEventNo();
            if (no != null && no.length() > prefix.length()) {
                try {
                    max = Math.max(max, Integer.parseInt(no.substring(prefix.length())));
                } catch (NumberFormatException ignored) {
                    // 非标准编号不参与序号计算
                }
            }
        }
        return prefix + String.format("%03d", max + 1);
    }

    private String nextLossTaskNo() {
        // 统一号段发号：损失评估任务号全局唯一；先按任务表本月最大序号抬升号段，防止撞上预置编号
        String prefix = "SS-" + LocalDate.now(BUSINESS_ZONE).format(MONTH) + "-";
        List<EvalTask> rows = taskMapper.selectList(new LambdaQueryWrapper<EvalTask>()
                .select(EvalTask::getTaskNo)
                .likeRight(EvalTask::getTaskNo, prefix));
        int max = 0;
        for (EvalTask row : rows) {
            String no = row.getTaskNo();
            if (no != null && no.length() > prefix.length()) {
                try {
                    max = Math.max(max, Integer.parseInt(no.substring(prefix.length())));
                } catch (NumberFormatException ignored) {
                    // 非标准编号不参与序号计算
                }
            }
        }
        bizNoGenerator.raiseMonthlyFloor("SS", 0L, max);
        return bizNoGenerator.nextMonthlyNo("SS", 0L, 3);
    }

    private ImportFailureVO failure(ExcelRow row, String reason) {
        String externalNo = row.values().get("外部事件编号");
        return new ImportFailureVO(row.rowNumber(), externalNo, reason);
    }

    private String required(Map<String, String> cells, String key, int rowNo) {
        String value = text(cells, key);
        if (!StringUtils.hasText(value)) {
            throw new ServiceException("第 " + rowNo + " 行：" + key + "不能为空");
        }
        return value;
    }

    private String text(Map<String, String> cells, String key) {
        String value = cells.get(key);
        return StringUtils.hasText(value) ? value.strip() : null;
    }

    private LocalDateTime dateTime(Map<String, String> cells, String key, int rowNo, boolean required) {
        String raw = text(cells, key);
        if (!StringUtils.hasText(raw)) {
            if (required) {
                throw new ServiceException("第 " + rowNo + " 行：" + key + "不能为空");
            }
            return null;
        }
        String value = raw.replace('/', '-').replace('T', ' ');
        if (value.length() == 10) {
            value += " 00:00:00";
        } else if (value.length() == 16) {
            value += ":00";
        }
        try {
            return LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyy-M-d H:mm:ss"));
        } catch (RuntimeException ex) {
            throw new ServiceException("第 " + rowNo + " 行：" + key + "格式应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    private Integer integer(Map<String, String> cells, String key, int rowNo) {
        String raw = text(cells, key);
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            int value = Integer.parseInt(raw.replace(",", ""));
            if (value < 0) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new ServiceException("第 " + rowNo + " 行：" + key + "应为不小于 0 的整数");
        }
    }

    private BigDecimal decimal(Map<String, String> cells, String key, int rowNo) {
        String raw = text(cells, key);
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(raw.replace(",", "").toUpperCase(Locale.ROOT));
            if (value.compareTo(BigDecimal.ZERO) < 0) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new ServiceException("第 " + rowNo + " 行：" + key + "应为不小于 0 的数字");
        }
    }

    private String casualties(Integer deathCount, Integer injuryCount) {
        if ((deathCount == null || deathCount == 0) && (injuryCount == null || injuryCount == 0)) {
            return null;
        }
        return "死亡" + (deathCount == null ? 0 : deathCount) + "人，受伤" + (injuryCount == null ? 0 : injuryCount) + "人";
    }
}
