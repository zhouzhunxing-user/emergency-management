package com.jtzn.emergency.common.export;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Excel 导出工具：统一标题、表头样式、列宽、合计行与单元格类型。
 */
public final class ExcelWriter {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final int MAX_COLUMN_WIDTH = 60;

    private ExcelWriter() {
    }

    /**
     * 工作表定义。
     *
     * @param name    工作表名称
     * @param title   标题，可空
     * @param headers 表头
     * @param rows    数据行
     * @param totals  合计行，可空
     */
    public record SheetData(String name, String title, List<String> headers,
                            List<List<Object>> rows, List<List<Object>> totals) {
    }

    /**
     * 生成单工作表的 xlsx 文件内容。
     *
     * @param sheetName 工作表名称
     * @param headers   表头
     * @param rows      数据行
     * @return 文件字节
     */
    public static byte[] write(String sheetName, List<String> headers, List<List<Object>> rows) {
        return writeBook(List.of(new SheetData(sheetName, null, headers, rows, null)));
    }

    /**
     * 生成多工作表的 xlsx 文件内容。
     *
     * @param sheets 工作表定义
     * @return 文件字节
     */
    public static byte[] writeBook(List<SheetData> sheets) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            for (SheetData data : sheets) {
                writeSheet(workbook, data);
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Excel 生成失败", ex);
        }
    }

    private static void writeSheet(XSSFWorkbook workbook, SheetData data) {
        Sheet sheet = workbook.createSheet(data.name() == null || data.name().isBlank() ? "数据" : data.name());
        int rowIndex = 0;
        if (data.title() != null && !data.title().isBlank() && !data.headers().isEmpty()) {
            Row titleRow = sheet.createRow(rowIndex);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(data.title());
            titleCell.setCellStyle(titleStyle(workbook));
            sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, data.headers().size() - 1));
            rowIndex++;
        }
        CellStyle headerStyle = headerStyle(workbook);
        Row headerRow = sheet.createRow(rowIndex);
        for (int index = 0; index < data.headers().size(); index++) {
            Cell cell = headerRow.createCell(index);
            cell.setCellValue(data.headers().get(index));
            cell.setCellStyle(headerStyle);
        }
        int headerRowIndex = rowIndex;
        rowIndex++;
        for (List<Object> values : data.rows()) {
            Row row = sheet.createRow(rowIndex++);
            for (int index = 0; index < values.size(); index++) {
                setValue(row.createCell(index), values.get(index));
            }
        }
        if (data.totals() != null) {
            CellStyle totalStyle = totalStyle(workbook);
            for (List<Object> values : data.totals()) {
                Row row = sheet.createRow(rowIndex++);
                for (int index = 0; index < values.size(); index++) {
                    Cell cell = row.createCell(index);
                    setValue(cell, values.get(index));
                    cell.setCellStyle(totalStyle);
                }
            }
        }
        for (int index = 0; index < data.headers().size(); index++) {
            int width = Math.min(MAX_COLUMN_WIDTH, Math.max(12, data.headers().get(index).length() * 2 + 8));
            sheet.setColumnWidth(index, width * 256);
        }
        sheet.createFreezePane(0, headerRowIndex + 1);
    }

    /**
     * 标题样式：加粗、字号 14、居中。
     */
    private static CellStyle titleStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 14);
        style.setFont(font);
        style.setAlignment(HorizontalAlignment.CENTER);
        return style;
    }

    /**
     * 表头样式：加粗、浅灰底、居中。
     *
     * @param workbook 工作簿
     * @return 单元格样式
     */
    private static CellStyle headerStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    /**
     * 合计行样式：加粗。
     */
    private static CellStyle totalStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    /**
     * 按值类型写单元格。
     *
     * @param cell  单元格
     * @param value 值
     */
    private static void setValue(Cell cell, Object value) {
        if (value == null) {
            cell.setBlank();
        } else if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
        } else if (value instanceof LocalDateTime dateTime) {
            cell.setCellValue(DATE_TIME.format(dateTime));
        } else if (value instanceof LocalDate date) {
            cell.setCellValue(DATE.format(date));
        } else if (value instanceof Boolean bool) {
            cell.setCellValue(bool);
        } else {
            cell.setCellValue(String.valueOf(value));
        }
    }
}
