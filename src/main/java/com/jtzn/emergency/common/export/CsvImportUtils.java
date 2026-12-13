package com.jtzn.emergency.common.export;

import cn.hutool.core.io.IORuntimeException;
import cn.hutool.core.text.csv.CsvReadConfig;
import cn.hutool.core.text.csv.CsvRow;
import cn.hutool.core.text.csv.CsvUtil;
import com.jtzn.emergency.exception.ServiceException;
import org.springframework.util.StringUtils;

import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 统一 CSV 导入工具：统一 BOM 剥离、表头校验、列数与空行处理。
 * <p>
 * 业务模块禁止再各自手写 CSV 解析，一律调用本类，保证全平台导入口径一致。
 */
public final class CsvImportUtils {

    private CsvImportUtils() {
    }

    /**
     * 解析 CSV 文本为行列表（首行为表头，已剥离 BOM）。
     *
     * @param text 文本内容
     * @return 行列表，空内容返回空列表
     */
    public static List<List<String>> parse(String text) {
        if (!StringUtils.hasText(text)) {
            return List.of();
        }
        String content = stripBom(text);
        try {
            var reader = CsvUtil.getReader(CsvReadConfig.defaultConfig().setSkipEmptyRows(true));
            var data = reader.read(new StringReader(content));
            List<List<String>> rows = new ArrayList<>();
            for (int i = 0; i < data.getRowCount(); i++) {
                CsvRow row = data.getRow(i);
                rows.add(new ArrayList<>(row.getRawList().stream().map(String::strip).toList()));
            }
            return rows;
        } catch (IORuntimeException ex) {
            throw new ServiceException("无法读取文件，请使用 UTF-8 编码的 CSV 模板");
        }
    }

    /**
     * 解析 CSV 字节为行列表（自动按 UTF-8 解码并剥离 BOM）。
     *
     * @param bytes 字节内容
     * @return 行列表
     */
    public static List<List<String>> parse(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return List.of();
        }
        try {
            return parse(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString());
        } catch (java.nio.charset.CharacterCodingException ex) {
            throw new ServiceException("无法读取文件，请使用 UTF-8 编码的 CSV 模板");
        }
    }

    /**
     * 按给定表头解析并校验：表头必须完全一致，列数不得超出，尾部缺列补空串。
     *
     * @param text     文本内容
     * @param header   期望表头
     * @param maxRows  最大数据行数（不含表头）
     * @return 数据行（不含表头）
     */
    public static List<List<String>> readWithHeader(String text, List<String> header, int maxRows) {
        List<List<String>> rows = parse(text);
        if (rows.isEmpty() || !header.equals(rows.get(0))) {
            throw new ServiceException("导入表头不正确，请先下载模板");
        }
        if (rows.size() < 2 || rows.size() > maxRows + 1) {
            throw new ServiceException("每次导入须含 1 至 " + maxRows + " 条数据");
        }
        List<List<String>> result = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> cells = new ArrayList<>(rows.get(i));
            if (cells.size() > header.size()) {
                throw new ServiceException("第 " + (i + 1) + " 行：列数不正确");
            }
            while (cells.size() < header.size()) {
                cells.add("");
            }
            if (cells.stream().allMatch(String::isEmpty)) {
                continue;
            }
            result.add(cells);
        }
        if (result.isEmpty()) {
            throw new ServiceException("文件中没有可导入的数据");
        }
        return result;
    }

    /**
     * 剥离 UTF-8 BOM。
     *
     * @param text 原文
     * @return 去掉 BOM 的文本
     */
    public static String stripBom(String text) {
        if (text == null) {
            return null;
        }
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }
}
