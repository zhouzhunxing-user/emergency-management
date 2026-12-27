package com.jtzn.emergency.visualization.service;

import com.jtzn.emergency.common.export.ExcelWriter;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.event.pojo.request.EventStatQuery;
import com.jtzn.emergency.event.pojo.response.EventStatGroupVO;
import com.jtzn.emergency.event.pojo.response.EventStatSummaryVO;
import com.jtzn.emergency.event.service.EventStatService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.visualization.pojo.request.StatReportRequest;
import com.jtzn.emergency.visualization.pojo.response.StatReportPreviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 统计报表：月度、年度、路段与自定义报表的预览和 Excel 导出。
 */
@Service
@RequiredArgsConstructor
public class StatReportService {

    /** 业务时区：北京时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final List<String> DEFAULT_METRICS = List.of(
            "eventCount", "majorCount", "avgReportMinutes", "avgDisposeMinutes",
            "directLoss", "disposalCost", "casualtyCount");
    private static final Map<String, String> METRIC_LABELS = metricLabels();
    private static final Set<String> DIMENSIONS = Set.of("TYPE", "TIME", "REGION", "LEVEL");

    private final EventStatService statService;
    private final SysOrgMapper orgMapper;
    private final BizScope bizScope;

    /**
     * 报表预览。
     *
     * @param request 报表请求
     * @return 预览内容
     */
    public StatReportPreviewVO preview(StatReportRequest request) {
        return build(request).preview();
    }

    /**
     * 导出报表 Excel。
     *
     * @param request 报表请求
     * @return xlsx 字节
     */
    public byte[] export(StatReportRequest request) {
        Built built = build(request);
        StatReportPreviewVO preview = built.preview();
        // 数值列写真实数值对象，导出后可直接公式求和与排序
        List<List<Object>> numericRows = new ArrayList<>();
        for (int index = 0; index < built.groups().size(); index++) {
            List<Object> row = new ArrayList<>();
            row.add(built.groups().get(index).getGroup());
            for (String metric : built.metrics()) {
                row.add(groupValueObject(built.groups().get(index), metric));
            }
            numericRows.add(row);
        }
        List<Object> totalRow = new ArrayList<>();
        totalRow.add("合计");
        for (String metric : built.metrics()) {
            totalRow.add(summaryValueObject(built.summary(), metric));
        }
        String subtitle = preview.getTitle() + "（" + preview.getPeriod() + "）"
                + (StringUtils.hasText(preview.getOrgName()) ? " · " + preview.getOrgName() : "")
                + (StringUtils.hasText(preview.getCompiledAt()) ? " · 编制时间 " + preview.getCompiledAt() : "");
        return ExcelWriter.writeBook(List.of(new ExcelWriter.SheetData(
                preview.getTitle(), subtitle, preview.getHeaders(), numericRows, List.of(totalRow))));
    }

    /**
     * 按请求格式导出统计报表（EXCEL / WORD / PDF）。
     */
    public byte[] exportByFormat(StatReportRequest request) {
        String format = request != null && StringUtils.hasText(request.getFormat())
                ? request.getFormat().strip().toUpperCase(Locale.ROOT) : "EXCEL";
        if ("EXCEL".equals(format) || "XLSX".equals(format)) {
            return export(request);
        }
        Built built = build(request);
        StatReportPreviewVO preview = built.preview();
        List<List<String>> allRows = new ArrayList<>(preview.getRows());
        allRows.add(preview.getTotalRow());
        String subtitle = preview.getPeriod()
                + (StringUtils.hasText(preview.getOrgName()) ? " · " + preview.getOrgName() : "")
                + (StringUtils.hasText(preview.getCompiledAt()) ? " · 编制时间 " + preview.getCompiledAt() : "");
        if ("WORD".equals(format) || "DOCX".equals(format)) {
            try (com.jtzn.emergency.common.export.WordWriter writer = new com.jtzn.emergency.common.export.WordWriter()) {
                writer.start(preview.getTitle()).paragraph(subtitle);
                writer.table(preview.getHeaders(), allRows);
                return writer.toBytes();
            }
        }
        if ("PDF".equals(format)) {
            try (com.jtzn.emergency.common.export.PdfWriter writer = new com.jtzn.emergency.common.export.PdfWriter()) {
                writer.start(preview.getTitle()).paragraph(subtitle);
                writer.table(preview.getHeaders(), allRows);
                return writer.toBytes();
            }
        }
        return export(request);
    }

    /**
     * 报表构建结果：预览内容与导出所需的原始数值。
     *
     * @param preview 预览内容
     * @param metrics 指标编码
     * @param groups  分组统计
     * @param summary 汇总
     */
    private record Built(StatReportPreviewVO preview, List<String> metrics,
                         List<EventStatGroupVO> groups, EventStatSummaryVO summary) {
    }

    private Built build(StatReportRequest request) {
        if (request == null) {
            throw new ServiceException("请选择报表模板");
        }
        String template = StringUtils.hasText(request.getTemplate())
                ? request.getTemplate().strip().toUpperCase(Locale.ROOT) : "STAT_MONTH";
        EventStatQuery query = new EventStatQuery();
        query.setIncludeHistory(true);
        String title;
        String periodText;
        String dimension;
        switch (template) {
            case "STAT_YEAR" -> {
                int year = parseYear(request.getPeriod());
                query.setFrom(LocalDateTime.of(year, 1, 1, 0, 0));
                query.setTo(LocalDateTime.of(year, 12, 31, 23, 59, 59));
                title = "年度应急事件统计报表";
                periodText = year + "年度";
                dimension = "TIME";
            }
            case "STAT_REGION" -> {
                LocalDateTime[] range = range(request);
                query.setFrom(range[0]);
                query.setTo(range[1]);
                title = "路段事件处置效率分析报表";
                periodText = rangeText(range[0], range[1]);
                dimension = "REGION";
            }
            case "STAT_CUSTOM" -> {
                LocalDateTime[] range = range(request);
                query.setFrom(range[0]);
                query.setTo(range[1]);
                title = "自定义统计报表";
                periodText = rangeText(range[0], range[1]);
                dimension = StringUtils.hasText(request.getDimension())
                        ? request.getDimension().strip().toUpperCase(Locale.ROOT) : "TYPE";
                if (!DIMENSIONS.contains(dimension)) {
                    throw new ServiceException("统计维度不正确");
                }
            }
            default -> {
                YearMonth month = parseMonth(request.getPeriod());
                query.setFrom(month.atDay(1).atStartOfDay());
                query.setTo(month.atEndOfMonth().atTime(23, 59, 59));
                title = "月度应急事件处置统计报表";
                periodText = month.getYear() + "年" + month.getMonthValue() + "月";
                dimension = "TYPE";
            }
        }
        List<String> metrics = resolveMetrics(request.getMetrics());
        if (StringUtils.hasText(request.getRegion())) {
            query.setRegion(request.getRegion().strip());
        }
        if (StringUtils.hasText(request.getCategory())) {
            query.setCategory(request.getCategory().strip());
        }
        if (StringUtils.hasText(request.getLevel())) {
            query.setLevel(request.getLevel().strip());
        }
        query.setGroupBy(dimension);
        if ("TIME".equals(dimension)) {
            query.setGranularity("MONTH");
        }
        List<EventStatGroupVO> groups = statService.groupBy(query);
        EventStatSummaryVO summary = statService.summary(query);

        StatReportPreviewVO preview = new StatReportPreviewVO();
        preview.setTitle(title);
        preview.setPeriod(periodText);
        List<String> headers = new ArrayList<>();
        headers.add("分组");
        for (String metric : metrics) {
            headers.add(METRIC_LABELS.get(metric));
        }
        preview.setHeaders(headers);
        List<List<String>> rows = new ArrayList<>();
        for (EventStatGroupVO group : groups) {
            List<String> row = new ArrayList<>();
            row.add(group.getGroup());
            for (String metric : metrics) {
                row.add(groupValue(group, metric));
            }
            rows.add(row);
        }
        preview.setRows(rows);
        List<String> totalRow = new ArrayList<>();
        totalRow.add("合计");
        for (String metric : metrics) {
            totalRow.add(summaryValue(summary, metric));
        }
        preview.setTotalRow(totalRow);
        SysOrg org = orgMapper.selectById(bizScope.currentOrgId());
        String orgName = org == null ? "" : org.getOrgName();
        // 含下级汇总视图必须在报表抬头标明，避免被当作本级数据
        if (bizScope.includeChildren() && StringUtils.hasText(orgName)) {
            orgName = orgName + "（含下级）";
        }
        preview.setOrgName(orgName);
        preview.setCompiledAt(LocalDateTime.now(BUSINESS_ZONE).format(DATE_TIME));
        return new Built(preview, metrics, groups, summary);
    }

    private List<String> resolveMetrics(List<String> metrics) {
        if (metrics == null || metrics.isEmpty()) {
            return DEFAULT_METRICS;
        }
        List<String> result = new ArrayList<>();
        for (String metric : metrics) {
            if (metric != null && METRIC_LABELS.containsKey(metric) && !result.contains(metric)) {
                result.add(metric);
            }
        }
        if (result.isEmpty()) {
            throw new ServiceException("统计指标至少选择一项");
        }
        return result;
    }

    private String groupValue(EventStatGroupVO group, String metric) {
        return switch (metric) {
            case "eventCount" -> String.valueOf(group.getEventCount());
            case "majorCount" -> String.valueOf(group.getMajorCount());
            case "avgReportMinutes" -> decimal(group.getAvgReportMinutes());
            case "avgDisposeMinutes" -> decimal(group.getAvgDisposeMinutes());
            case "directLoss" -> amount(group.getDirectLoss());
            case "disposalCost" -> amount(group.getDisposalCost());
            case "casualtyCount" -> String.valueOf(group.getCasualtyCount());
            default -> "";
        };
    }

    private String summaryValue(EventStatSummaryVO summary, String metric) {
        return switch (metric) {
            case "eventCount" -> String.valueOf(summary.getEventCount());
            case "majorCount" -> String.valueOf(summary.getMajorCount());
            case "avgReportMinutes" -> decimal(summary.getAvgReportMinutes());
            case "avgDisposeMinutes" -> decimal(summary.getAvgDisposeMinutes());
            case "directLoss" -> amount(summary.getDirectLoss());
            case "disposalCost" -> amount(summary.getDisposalCost());
            case "casualtyCount" -> String.valueOf(summary.getCasualtyCount());
            default -> "";
        };
    }

    private String decimal(Double value) {
        if (value == null) {
            return "—";
        }
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).toPlainString();
    }

    /**
     * 分组数值单元格（导出用）：数值列为真实数值对象，缺失保持「—」。
     *
     * @param group  分组
     * @param metric 指标
     * @return 单元格值
     */
    private Object groupValueObject(EventStatGroupVO group, String metric) {
        return switch (metric) {
            case "eventCount" -> numberOrDash(group.getEventCount());
            case "majorCount" -> numberOrDash(group.getMajorCount());
            case "avgReportMinutes" -> doubleOrDash(group.getAvgReportMinutes());
            case "avgDisposeMinutes" -> doubleOrDash(group.getAvgDisposeMinutes());
            case "directLoss" -> decimalOrDash(group.getDirectLoss());
            case "disposalCost" -> decimalOrDash(group.getDisposalCost());
            case "casualtyCount" -> numberOrDash(group.getCasualtyCount());
            default -> "";
        };
    }

    /**
     * 汇总数值单元格（导出用）。
     *
     * @param summary 汇总
     * @param metric  指标
     * @return 单元格值
     */
    private Object summaryValueObject(EventStatSummaryVO summary, String metric) {
        return switch (metric) {
            case "eventCount" -> numberOrDash(summary.getEventCount());
            case "majorCount" -> numberOrDash(summary.getMajorCount());
            case "avgReportMinutes" -> doubleOrDash(summary.getAvgReportMinutes());
            case "avgDisposeMinutes" -> doubleOrDash(summary.getAvgDisposeMinutes());
            case "directLoss" -> decimalOrDash(summary.getDirectLoss());
            case "disposalCost" -> decimalOrDash(summary.getDisposalCost());
            case "casualtyCount" -> numberOrDash(summary.getCasualtyCount());
            default -> "";
        };
    }

    private Object numberOrDash(Long value) {
        return value == null ? "—" : value;
    }

    private Object doubleOrDash(Double value) {
        return value == null ? "—" : BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP);
    }

    private Object decimalOrDash(BigDecimal value) {
        return value == null ? "—" : value.setScale(2, RoundingMode.HALF_UP);
    }

    private String amount(BigDecimal value) {
        if (value == null) {
            return "0.00";
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private int parseYear(String period) {
        String text = period == null ? "" : period.strip();
        if (!text.matches("\\d{4}")) {
            throw new ServiceException("统计年度格式不正确，应为4位年份");
        }
        int year = Integer.parseInt(text);
        if (year < 1900 || year > 2100) {
            throw new ServiceException("统计年度超出有效范围（1900-2100）");
        }
        return year;
    }

    private YearMonth parseMonth(String period) {
        String text = period == null ? "" : period.strip();
        YearMonth month;
        try {
            month = YearMonth.parse(text);
        } catch (RuntimeException ex) {
            throw new ServiceException("统计月份格式不正确，应为yyyy-MM");
        }
        if (month.getYear() < 1900 || month.getYear() > 2100) {
            throw new ServiceException("统计月份超出有效范围（1900-2100）");
        }
        return month;
    }

    private LocalDateTime[] range(StatReportRequest request) {
        LocalDateTime from = request.getFrom();
        LocalDateTime to = request.getTo();
        if (from == null) {
            from = LocalDate.now(BUSINESS_ZONE).withDayOfMonth(1).withMonth(1).atStartOfDay();
        }
        if (to == null) {
            to = LocalDate.now(BUSINESS_ZONE).atTime(23, 59, 59);
        }
        if (from.isAfter(to)) {
            throw new ServiceException("统计期间开始时间不能晚于结束时间");
        }
        return new LocalDateTime[]{from, to};
    }

    private String rangeText(LocalDateTime from, LocalDateTime to) {
        return from.format(DATE) + " 至 " + to.format(DATE);
    }

    private static Map<String, String> metricLabels() {
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("eventCount", "事件数(起)");
        labels.put("majorCount", "较大及以上(起)");
        labels.put("avgReportMinutes", "平均上报时长(分钟)");
        labels.put("avgDisposeMinutes", "平均处置时长(分钟)");
        labels.put("directLoss", "直接经济损失(万元)");
        labels.put("disposalCost", "处置成本(万元)");
        labels.put("casualtyCount", "伤亡人数(人)");
        return labels;
    }
}
