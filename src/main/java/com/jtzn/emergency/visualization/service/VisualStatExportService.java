package com.jtzn.emergency.visualization.service;

import com.jtzn.emergency.common.export.ExcelWriter;
import com.jtzn.emergency.event.pojo.request.EventStatQuery;
import com.jtzn.emergency.event.pojo.response.EventStatGroupVO;
import com.jtzn.emergency.event.pojo.response.EventStatSummaryVO;
import com.jtzn.emergency.event.service.EventStatService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 可视化统计导出：核心指标与分组统计两张工作表。
 */
@Service
@RequiredArgsConstructor
public class VisualStatExportService {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final EventStatService statService;

    /**
     * 导出当前筛选条件下的统计数据。
     *
     * @param query 查询条件
     * @return xlsx 内容
     */
    public byte[] export(EventStatQuery query) {
        EventStatQuery prepared = statService.prepare(query);
        EventStatSummaryVO summary = statService.summary(prepared);
        List<EventStatGroupVO> groups = statService.groupBy(prepared);
        String period = prepared.getFrom().format(DATE_TIME) + " 至 " + prepared.getTo().format(DATE_TIME);

        ExcelWriter.SheetData summarySheet = new ExcelWriter.SheetData(
                "核心指标", "综合态势统计（" + period + "）",
                List.of("指标", "数值", "单位", "口径说明"), summaryRows(summary), null);
        ExcelWriter.SheetData groupSheet = new ExcelWriter.SheetData(
                groupName(prepared.getGroupBy()) + "统计", "分组统计（" + period + "）",
                List.of("分组", "子维度", "事件数", "较大及以上", "直接损失(万元)", "处置成本(万元)",
                        "平均上报时长(分钟)", "平均处置时长(分钟)", "伤亡人数"),
                groupRows(groups), totalRow(summary));
        return ExcelWriter.writeBook(List.of(summarySheet, groupSheet));
    }

    private List<List<Object>> summaryRows(EventStatSummaryVO summary) {
        List<List<Object>> rows = new ArrayList<>();
        rows.add(row("事件总数", summary.getEventCount(), "起", "统计期间内发生的事件数量，含所有状态"));
        rows.add(row("较大及以上", summary.getMajorCount(), "起", "级别为Ⅰ级、Ⅱ级、Ⅲ级的事件数量"));
        rows.add(row("平均上报时长", summary.getAvgReportMinutes(), "分钟",
                "上报时间减发生时间，样本 " + summary.getReportSampleCount() + " 起"));
        rows.add(row("平均到场时长", summary.getAvgArriveMinutes(), "分钟",
                "到场时间减上报时间，样本 " + summary.getArriveSampleCount() + " 起"));
        rows.add(row("平均处置时长", summary.getAvgDisposeMinutes(), "分钟",
                "恢复通行时间减发生时间，样本 " + summary.getDisposeSampleCount() + " 起"));
        rows.add(row("直接经济损失", summary.getDirectLoss(), "万元",
                "处置结果已登记的样本 " + summary.getLossSampleCount() + " 起"));
        rows.add(row("间接经济损失", summary.getIndirectLoss(), "万元",
                "处置结果已登记的样本 " + summary.getLossSampleCount() + " 起"));
        rows.add(row("处置成本", summary.getDisposalCost(), "万元",
                "已核定处置成本的任务合计，样本 " + summary.getCostSampleCount() + " 起"));
        rows.add(row("伤亡人数", summary.getCasualtyCount(), "人",
                "死亡人数与受伤人数之和，样本 " + summary.getOutcomeSampleCount() + " 起"));
        rows.add(row("处置效果评估覆盖率", summary.getEffectCoverageRate(), "%",
                "已确认的处置效果评估任务 " + summary.getEffectTaskCount() + " 个"));
        return rows;
    }

    private List<Object> row(String label, Object value, String unit, String note) {
        return List.of(label, value == null ? "—" : value, unit, note);
    }

    private List<List<Object>> groupRows(List<EventStatGroupVO> groups) {
        List<List<Object>> rows = new ArrayList<>();
        for (EventStatGroupVO group : groups) {
            List<Object> row = new ArrayList<>();
            row.add(group.getGroup());
            row.add(group.getSubGroup() == null ? "—" : group.getSubGroup());
            row.add(group.getEventCount());
            row.add(group.getMajorCount());
            row.add(group.getDirectLoss());
            row.add(group.getDisposalCost());
            row.add(group.getAvgReportMinutes() == null ? "—" : group.getAvgReportMinutes());
            row.add(group.getAvgDisposeMinutes() == null ? "—" : group.getAvgDisposeMinutes());
            row.add(group.getCasualtyCount());
            rows.add(row);
        }
        return rows;
    }

    private List<List<Object>> totalRow(EventStatSummaryVO summary) {
        List<Object> row = new ArrayList<>();
        row.add("合计");
        row.add("—");
        row.add(summary.getEventCount());
        row.add(summary.getMajorCount());
        row.add(summary.getDirectLoss());
        row.add(summary.getDisposalCost());
        row.add(summary.getAvgReportMinutes() == null ? "—" : summary.getAvgReportMinutes());
        row.add(summary.getAvgDisposeMinutes() == null ? "—" : summary.getAvgDisposeMinutes());
        row.add(summary.getCasualtyCount());
        return List.of(row);
    }

    private String groupName(String groupBy) {
        if (groupBy == null) {
            return "按事件类型";
        }
        return switch (groupBy) {
            case "TIME" -> "按时间";
            case "REGION" -> "按地域";
            case "LEVEL" -> "按事件等级";
            case "TIME_TYPE" -> "时间与类型";
            case "REGION_LEVEL" -> "地域与等级";
            case "HOUR" -> "高峰时段";
            case "ORG" -> "责任单位";
            case "LOSS" -> "损失等级";
            case "TYPE_LOSS" -> "类型与损失";
            default -> "按事件类型";
        };
    }
}
