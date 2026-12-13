package com.jtzn.emergency.visualization.service;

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
        Report report = reportService.get(reportId);
        if ("UPLOADED".equals(report.getSource())) {
            throw new ServiceException("外部上传报告请直接下载原始附件");
        }
        ReportContent content = reportService.parseContent(report);
        try (WordWriter writer = new WordWriter()) {
            String title = report.getTitle();
            if ("DRAFT".equals(report.getStatus())) {
                title = "【草稿·未确认】" + title;
            }
            writer.start(title);
            List<List<String>> info = new ArrayList<>();
            info.add(List.of("报告编号", safe(report.getReportNo())));
            info.add(List.of("所属机构", safe(report.getOrgName())));
            info.add(List.of("关联对象", reportService.relatedLabel(report)));
            info.add(List.of("报告类型", safe(report.getReportType())));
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
     * 报告状态中文说明。
     *
     * @param status 状态
     * @return 中文说明
     */
    private String statusLabel(String status) {
        if ("DRAFT".equals(status)) {
            return "草稿（未确认）";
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
        if (items == null || items.isEmpty()) {
            writer.paragraph("无");
            return;
        }
        int index = 1;
        for (String item : items) {
            writer.paragraph(index++ + ". " + safe(item));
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
