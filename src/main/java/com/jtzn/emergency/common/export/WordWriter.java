package com.jtzn.emergency.common.export;

import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTbl;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblBorders;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.List;

/**
 * Word 报告导出工具：标题、章节、段落与表格。
 */
public final class WordWriter implements AutoCloseable {

    private static final String FONT = "微软雅黑";

    private final XWPFDocument document = new XWPFDocument();

    /**
     * 写报告标题。
     *
     * @param title 标题
     * @return 当前实例
     */
    public WordWriter start(String title) {
        XWPFParagraph paragraph = document.createParagraph();
        paragraph.setAlignment(ParagraphAlignment.CENTER);
        paragraph.setSpacingAfter(240);
        XWPFRun run = paragraph.createRun();
        run.setText(title);
        run.setBold(true);
        run.setFontSize(18);
        setFont(run);
        return this;
    }

    /**
     * 写章节标题。
     *
     * @param text 标题
     * @return 当前实例
     */
    public WordWriter heading(String text) {
        XWPFParagraph paragraph = document.createParagraph();
        paragraph.setSpacingBefore(200);
        paragraph.setSpacingAfter(100);
        XWPFRun run = paragraph.createRun();
        run.setText(text);
        run.setBold(true);
        run.setFontSize(14);
        setFont(run);
        return this;
    }

    /**
     * 写正文段落。
     *
     * @param text 正文
     * @return 当前实例
     */
    public WordWriter paragraph(String text) {
        XWPFParagraph paragraph = document.createParagraph();
        paragraph.setSpacingAfter(100);
        paragraph.setFirstLineIndent(420);
        XWPFRun run = paragraph.createRun();
        writeMultiline(run, text);
        run.setFontSize(11);
        setFont(run);
        return this;
    }

    /**
     * 按换行拆分文本并插入软换行，避免多行摘要/条目在 Word 里粘成一行。
     *
     * @param run  文本片段
     * @param text 原始文本
     */
    private void writeMultiline(XWPFRun run, String text) {
        if (text == null) {
            run.setText("");
            return;
        }
        String[] lines = text.split("\\r?\\n", -1);
        for (int index = 0; index < lines.length; index++) {
            if (index > 0) {
                run.addBreak();
            }
            run.setText(lines[index]);
        }
    }

    /**
     * 写表格，首行为表头。
     *
     * @param headers 表头
     * @param rows    数据行
     * @return 当前实例
     */
    public WordWriter table(List<String> headers, List<List<String>> rows) {
        int rowCount = rows.size() + 1;
        XWPFTable table = document.createTable(rowCount, headers.size());
        applyBorders(table);
        fillRow(table.getRow(0), headers, true);
        for (int index = 0; index < rows.size(); index++) {
            fillRow(table.getRow(index + 1), rows.get(index), false);
        }
        document.createParagraph();
        return this;
    }

    /**
     * 输出 docx 字节。
     *
     * @return 文件字节
     */
    public byte[] toBytes() {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            document.write(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Word 生成失败", ex);
        }
    }

    @Override
    public void close() {
        try {
            document.close();
        } catch (IOException ignored) {
            // 关闭失败不影响已生成的内容
        }
    }

    /**
     * 填充表格行。
     *
     * @param row    行
     * @param values 值
     * @param header 是否表头
     */
    private void fillRow(XWPFTableRow row, List<String> values, boolean header) {
        for (int index = 0; index < values.size(); index++) {
            XWPFTableCell cell = row.getCell(index);
            if (cell == null) {
                cell = row.addNewTableCell();
            }
            XWPFParagraph paragraph = cell.getParagraphs().isEmpty()
                    ? cell.addParagraph() : cell.getParagraphs().get(0);
            XWPFRun run = paragraph.createRun();
            run.setText(values.get(index) == null ? "" : values.get(index));
            run.setBold(header);
            run.setFontSize(10);
            setFont(run);
        }
    }

    /**
     * 设置表格边框。
     *
     * @param table 表格
     */
    private void applyBorders(XWPFTable table) {
        CTTbl ctTbl = table.getCTTbl();
        CTTblPr tableProperties = ctTbl.getTblPr() != null ? ctTbl.getTblPr() : ctTbl.addNewTblPr();
        CTTblBorders borders = tableProperties.isSetTblBorders()
                ? tableProperties.getTblBorders() : tableProperties.addNewTblBorders();
        borders.setTop(border());
        borders.setBottom(border());
        borders.setLeft(border());
        borders.setRight(border());
        borders.setInsideH(border());
        borders.setInsideV(border());
    }

    /**
     * 单条边框。
     *
     * @return 边框
     */
    private CTBorder border() {
        CTBorder border = CTBorder.Factory.newInstance();
        border.setVal(STBorder.SINGLE);
        border.setSz(BigInteger.valueOf(4));
        border.setColor("BFBFBF");
        return border;
    }

    /**
     * 设置中英文字体。
     *
     * @param run 文本片段
     */
    private void setFont(XWPFRun run) {
        run.setFontFamily(FONT);
        run.setFontFamily(FONT, XWPFRun.FontCharRange.eastAsia);
    }
}
