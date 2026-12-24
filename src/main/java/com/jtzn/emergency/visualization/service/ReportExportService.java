package com.jtzn.emergency.visualization.service;

import com.jtzn.emergency.common.export.PdfWriter;
import com.jtzn.emergency.common.export.WordWriter;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.visualization.entity.Report;
import com.jtzn.emergency.visualization.pojo.ReportContent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 报告 Word 导出：按《开发总纲》4.7 节的版式生成 docx。
 */
@Service
@RequiredArgsConstructor
public class ReportExportService {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String[] SECTION = {"一", "二", "三", "四", "五", "六", "七", "八", "九", "十"};

    private final ReportService reportService;

    /**
     * 导出 Word 文件内容。
     *
     * @param reportId 报告ID
     * @return docx 字节
     */
    public byte[] word(Long reportId) {
        return word(reportService.get(reportId));
    }

    /**
     * 按已加载的报告导出 Word 文件内容，避免调用方先查一次后又重复查库。
     *
     * @param report 报告
     * @return docx 字节
     */
    public byte[] word(Report report) {
        ReportContent content = parseContent(report);
        try (WordWriter writer = new WordWriter()) {
            String title = report.getTitle();
            if ("DRAFT".equals(report.getStatus())) {
                title = "【草稿·未确认】" + title;
            } else if (!"CONFIRMED".equals(report.getStatus()) && !"ARCHIVED".equals(report.getStatus())) {
                title = "【审批中·未确认】" + title;
            }
            writer.start(title);
            List<List<String>> info = new ArrayList<>();
            info.add(List.of("报告编号", safe(report.getReportNo())));
            info.add(List.of("所属机构", safe(report.getOrgName())));
            info.add(List.of("关联对象", reportService.relatedLabel(report)));
            info.add(List.of("报告类型", reportTypeLabel(report.getReportType())));
            info.add(List.of("版本号", "V" + (report.getVersionNo() == null ? 1 : report.getVersionNo())));
            info.add(List.of("统计周期", safe(report.getPeriod())));
            info.add(List.of("报告状态", statusLabel(report.getStatus())));
            info.add(List.of("编制人", safe(report.getAuthorName())));
            info.add(List.of("编制时间", report.getCreateTime() == null ? "" : report.getCreateTime().format(DATE_TIME)));
            if (report.getConfirmedAt() != null) {
                info.add(List.of("确认时间", report.getConfirmedAt().format(DATE_TIME)));
                info.add(List.of("确认意见", safe(report.getConfirmNote())));
            }
            if (report.getArchivedAt() != null) {
                info.add(List.of("归档时间", report.getArchivedAt().format(DATE_TIME)));
            }
            writer.table(List.of("项目", "内容"), info);

            int index = 0;
            writer.heading(section(index++) + "、报告摘要");
            writer.paragraph(safe(report.getSummary()));

            writer.heading(section(index++) + "、评估结论");
            writeList(writer, content.getConclusion());

            writer.heading(section(index++) + "、主要问题");
            writeList(writer, content.getProblems());

            writer.heading(section(index++) + "、工作建议");
            writeList(writer, content.getSuggestions());

            List<ReportContent.Table> tables = content.getTables();
            if (tables != null) {
                for (ReportContent.Table table : tables) {
                    if (table == null || table.getHeaders() == null || table.getHeaders().isEmpty()) {
                        continue;
                    }
                    writer.heading(section(index++) + "、" + safe(table.getTitle()));
                    writer.table(table.getHeaders(), table.getRows() == null ? List.of() : table.getRows());
                }
            }
            return writer.toBytes();
        }
    }

    /**
     * 导出真实 PDF 文件内容：与 Word 版式一一对应，便于线下盖章归档。
     *
     * @param reportId 报告ID
     * @return pdf 字节
     */
    public byte[] pdf(Long reportId) {
        return pdf(reportService.get(reportId));
    }

    /**
     * 按已加载的报告导出真实 PDF 文件内容，避免调用方先查一次后又重复查库。
     *
     * @param report 报告
     * @return pdf 字节
     */
    public byte[] pdf(Report report) {
        ReportContent content = parseContent(report);
        try (PdfWriter writer = new PdfWriter()) {
            String title = report.getTitle();
            if ("DRAFT".equals(report.getStatus())) {
                title = "【草稿·未确认】" + title;
            } else if (!"CONFIRMED".equals(report.getStatus()) && !"ARCHIVED".equals(report.getStatus())) {
                title = "【审批中·未确认】" + title;
            }
            writer.start(title);
            List<List<String>> info = new ArrayList<>();
            info.add(List.of("报告编号", safe(report.getReportNo())));
            info.add(List.of("所属机构", safe(report.getOrgName())));
            info.add(List.of("关联对象", reportService.relatedLabel(report)));
            info.add(List.of("报告类型", reportTypeLabel(report.getReportType())));
            info.add(List.of("版本号", "V" + (report.getVersionNo() == null ? 1 : report.getVersionNo())));
            info.add(List.of("统计周期", safe(report.getPeriod())));
            info.add(List.of("报告状态", statusLabel(report.getStatus())));
            info.add(List.of("编制人", safe(report.getAuthorName())));
            info.add(List.of("编制时间", report.getCreateTime() == null ? "" : report.getCreateTime().format(DATE_TIME)));
            if (report.getConfirmedAt() != null) {
                info.add(List.of("确认时间", report.getConfirmedAt().format(DATE_TIME)));
                info.add(List.of("确认意见", safe(report.getConfirmNote())));
            }
            if (report.getArchivedAt() != null) {
                info.add(List.of("归档时间", report.getArchivedAt().format(DATE_TIME)));
            }
            writer.table(List.of("项目", "内容"), info);

            int index = 0;
            writer.heading(section(index++) + "、报告摘要");
            writer.paragraph(safe(report.getSummary()));

            writer.heading(section(index++) + "、评估结论");
            writeList(writer, content.getConclusion());

            writer.heading(section(index++) + "、主要问题");
            writeList(writer, content.getProblems());

            writer.heading(section(index++) + "、工作建议");
            writeList(writer, content.getSuggestions());

            List<ReportContent.Table> tables = content.getTables();
            if (tables != null) {
                for (ReportContent.Table table : tables) {
                    if (table == null || table.getHeaders() == null || table.getHeaders().isEmpty()) {
                        continue;
                    }
                    writer.heading(section(index++) + "、" + safe(table.getTitle()));
                    writer.table(table.getHeaders(), table.getRows() == null ? List.of() : table.getRows());
                }
            }
            return writer.toBytes();
        }
    }

    /**
     * 解析报告正文，外部上传报告直接下载原始附件，不做正文渲染。
     *
     * @param report 报告
     * @return 正文内容
     */
    private ReportContent parseContent(Report report) {
        if ("UPLOADED".equals(report.getSource())) {
            throw new ServiceException("外部上传报告请直接下载原始附件");
        }
        return reportService.parseContent(report);
    }

    /**
     * 报告类型中文名称。
     *
     * @param type 报告类型编码
     * @return 中文名称
     */
    private String reportTypeLabel(String type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case "EVAL_SYSTEM" -> "应急体系评估报告";
            case "EVAL_CAPABILITY" -> "应急能力评估报告";
            case "EVAL_RESOURCE" -> "应急资源评估报告";
            case "EVAL_PLAN" -> "预案评估报告";
            case "EVAL_EFFECT" -> "处置效果评估报告";
            case "EVAL_LOSS" -> "灾害损失评估报告";
            case "EVAL_REPLAY" -> "事件流程再现报告";
            case "STAT_MONTH" -> "月度应急事件处置统计报表";
            case "STAT_YEAR" -> "年度应急事件统计报表";
            case "STAT_REGION" -> "路段事件处置效率分析报表";
            case "STAT_CUSTOM" -> "自定义统计报表";
            case "EXTERNAL" -> "外部报告";
            default -> type;
        };
    }

    /**
     * 报告状态中文说明。
     *
     * @param status 状态
     * @return 中文说明
     */
    private String statusLabel(String status) {
        if ("DRAFT".equals(status)) {
            return "草稿（未确认）";
        }
        if ("PENDING".equals(status)) {
            return "待审批";
        }
        if ("CONFIRMED".equals(status)) {
            return "已确认";
        }
        if ("ARCHIVED".equals(status)) {
            return "已归档";
        }
        return safe(status);
    }

    private void writeList(WordWriter writer, List<String> items) {
        writeList(writer::paragraph, items);
    }

    private void writeList(PdfWriter writer, List<String> items) {
        writeList(writer::paragraph, items);
    }

    /**
     * 逐条编号写入段落，Word 与 PDF 共用同一份序号逻辑。
     *
     * @param sink  段落写入器
     * @param items 条目
     */
    private void writeList(java.util.function.Consumer<String> sink, List<String> items) {
        if (items == null || items.isEmpty()) {
            sink.accept("无");
            return;
        }
        int index = 1;
        for (String item : items) {
            sink.accept(index++ + ". " + safe(item));
        }
    }

    private String section(int index) {
        return index < SECTION.length ? SECTION[index] : String.valueOf(index + 1);
    }

    /** 统一走 CsvExportUtils，防公式注入口径全平台一致。 */
    private String safe(String value) {
        return com.jtzn.emergency.common.export.CsvExportUtils.safe(value);
    }
}
