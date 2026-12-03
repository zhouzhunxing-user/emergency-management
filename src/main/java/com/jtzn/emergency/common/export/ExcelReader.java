package com.jtzn.emergency.common.export;

import com.jtzn.emergency.exception.ServiceException;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Excel 导入工具：首行为表头，按表头名取值，空行自动跳过。
 */
public final class ExcelReader {

    private ExcelReader() {
    }

    /**
     * 读取工作簿第一个工作表。
     *
     * @param inputStream 文件流
     * @param rowMapper   行转换；返回 null 表示跳过该行
     * @param <T>         行类型
     * @return 数据列表
     */
    public static <T> List<T> read(InputStream inputStream, Function<Map<String, String>, T> rowMapper) {
        if (rowMapper == null) {
            throw new ServiceException("导入文件不能为空");
        }
        return readIndexed(inputStream, (rowNumber, values) -> rowMapper.apply(values));
    }

    /**
     * 读取工作簿第一个工作表，并把 Excel 行号传给转换函数。
     *
     * @param inputStream 文件流
     * @param rowMapper   行转换，第一个参数为 Excel 行号（从 1 开始）；返回 null 表示跳过该行
     * @param <T>         行类型
     * @return 数据列表
     */
    public static <T> List<T> readIndexed(InputStream inputStream,
                                          BiFunction<Integer, Map<String, String>, T> rowMapper) {
        if (inputStream == null || rowMapper == null) {
            throw new ServiceException("导入文件不能为空");
        }
        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            int headerIndex = sheet.getFirstRowNum();
            Row headerRow = sheet.getRow(headerIndex);
            if (headerRow == null) {
                throw new ServiceException("导入文件缺少表头");
            }
            List<String> headers = headers(headerRow, formatter);
            List<T> rows = new ArrayList<>();
            for (int index = headerIndex + 1; index <= sheet.getLastRowNum(); index++) {
                Row row = sheet.getRow(index);
                if (row == null) {
                    continue;
                }
                Map<String, String> values = new LinkedHashMap<>();
                boolean blank = true;
                for (int column = 0; column < headers.size(); column++) {
                    String value = formatter.formatCellValue(row.getCell(column)).trim();
                    values.put(headers.get(column), value);
                    if (!value.isEmpty()) {
                        blank = false;
                    }
                }
                if (blank) {
                    continue;
                }
                T mapped = rowMapper.apply(index + 1, values);
                if (mapped != null) {
                    rows.add(mapped);
                }
            }
            return rows;
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof ServiceException serviceException) {
                throw serviceException;
            }
            throw new ServiceException("Excel 解析失败，请检查文件格式");
        }
    }

    /**
     * 读取首行表头，用于校验导入模板。
     *
     * @param inputStream 文件流
     * @return 表头名称
     */
    public static List<String> readHeader(InputStream inputStream) {
        if (inputStream == null) {
            throw new ServiceException("导入文件不能为空");
        }
        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            Row headerRow = sheet.getRow(sheet.getFirstRowNum());
            if (headerRow == null) {
                throw new ServiceException("导入文件缺少表头");
            }
            return headers(headerRow, new DataFormatter());
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof ServiceException serviceException) {
                throw serviceException;
            }
            throw new ServiceException("Excel 解析失败，请检查文件格式");
        }
    }

    private static List<String> headers(Row headerRow, DataFormatter formatter) {
        List<String> headers = new ArrayList<>();
        for (int index = 0; index < headerRow.getLastCellNum(); index++) {
            headers.add(formatter.formatCellValue(headerRow.getCell(index)).trim());
        }
        return headers;
    }
}
