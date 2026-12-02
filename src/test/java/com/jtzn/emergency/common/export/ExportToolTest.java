package com.jtzn.emergency.common.export;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ExportToolTest {

    @Test
    void excelRoundTripKeepsChineseAndNumbers() {
        byte[] bytes = ExcelWriter.write("统计", List.of("区域", "事件数"),
                List.of(List.of("石家庄", 3), List.of("保定", 5)));
        assertThat(bytes).isNotEmpty();

        List<Map<String, String>> rows = ExcelReader.read(new ByteArrayInputStream(bytes), row -> row);
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsEntry("区域", "石家庄").containsEntry("事件数", "3");
        assertThat(rows.get(1)).containsEntry("区域", "保定").containsEntry("事件数", "5");
    }

    @Test
    void wordContainsChineseTitleAndTable() throws Exception {
        byte[] bytes;
        try (WordWriter writer = new WordWriter()) {
            bytes = writer.start("测试报告")
                    .heading("一、概况")
                    .paragraph("石家庄区域处置正常。")
                    .table(List.of("项目", "数值"), List.of(List.of("事件数", "3")))
                    .toBytes();
        }
        assertThat(bytes).isNotEmpty();

        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            assertThat(document.getParagraphs().get(0).getText()).isEqualTo("测试报告");
            assertThat(document.getTables()).hasSize(1);
            assertThat(document.getTables().get(0).getRow(0).getCell(0).getText()).isEqualTo("项目");
        }
    }
}
