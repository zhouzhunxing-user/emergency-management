package com.jtzn.emergency.common.export;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 统一 CSV 导出工具：统一 UTF-8 BOM、统一防公式注入转义、统一下载响应头。
 * <p>
 * 业务模块禁止再各自手写 {@code StringWriter + safe()} 组合，
 * 一律调用本类，保证全平台导出文件的编码与安全口径完全一致。
 */
public final class CsvExportUtils {

    /** UTF-8 BOM：Excel 打开中文 CSV 不乱码的前提 */
    public static final String UTF8_BOM = "\uFEFF";

    /** 公式注入高危首字符（含全角变体，防止绕过） */
    private static final String FORMULA_PREFIX = "=+-@\t\r＝＋－＠";

    private CsvExportUtils() {
    }

    /**
     * 生成 CSV 字节（含 UTF-8 BOM）。
     *
     * @param headers 表头
     * @param rows    数据行，元素为单元格值
     * @return 可直接写响应体的字节
     */
    public static byte[] toCsvBytes(List<String> headers, List<List<Object>> rows) {
        return (UTF8_BOM + toCsvText(headers, rows)).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 生成 CSV 文本（不含 BOM），供需要自行拼装的场景复用。
     *
     * @param headers 表头
     * @param rows    数据行
     * @return CSV 文本
     */
    public static String toCsvText(List<String> headers, List<List<Object>> rows) {
        StringBuilder builder = new StringBuilder();
        if (headers != null && !headers.isEmpty()) {
            builder.append(joinRow(headers)).append("\r\n");
        }
        if (rows != null) {
            for (List<Object> row : rows) {
                builder.append(joinRow(row == null ? List.of() : row)).append("\r\n");
            }
        }
        return builder.toString();
    }

    /**
     * 统一下载响应：{@code Content-Disposition} 按 RFC 5987 UTF-8 编码，兼容中文文件名。
     *
     * @param bytes    文件字节
     * @param filename 文件名
     * @return 响应实体
     */
    public static ResponseEntity<byte[]> buildResponse(byte[] bytes, String filename) {
        String safeName = filename == null || filename.isBlank() ? "export.csv" : filename.strip();
        String encoded = java.net.URLEncoder.encode(safeName, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded)
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(bytes == null ? new byte[0] : bytes);
    }

    /**
     * 单元格安全转义：以 {@code = + - @} 等开头的内容前置单引号，防止 Excel 公式注入。
     *
     * @param value 原始值
     * @return 转义后的文本
     */
    public static String safe(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        if (text.isEmpty()) {
            return text;
        }
        // 首字符直接命中（含制表符/回车）：Excel 同样可能按公式解析
        if (FORMULA_PREFIX.indexOf(text.charAt(0)) >= 0) {
            return "'" + text;
        }
        // 前导空白后再命中 = + - @ 的也要拦，避免 "  =1+1" 绕过
        String stripped = text.stripLeading();
        return (!stripped.isEmpty() && "=+-@＝＋－＠".indexOf(stripped.charAt(0)) >= 0) ? "'" + text : text;
    }

    /**
     * 单元格完整转义：公式注入防护 + 逗号/引号/换行的 RFC 4180 包裹。
     *
     * @param value 原始值
     * @return 可直接拼进 CSV 的文本
     */
    public static String escape(Object value) {
        String text = safe(value);
        boolean needQuote = text.indexOf(',') >= 0 || text.indexOf('"') >= 0
                || text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0;
        if (!needQuote) {
            return text;
        }
        return '"' + text.replace("\"", "\"\"") + '"';
    }

    /**
     * 拼接一行。
     *
     * @param cells 单元格
     * @return CSV 行
     */
    private static String joinRow(List<?> cells) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(escape(cells.get(i)));
        }
        return builder.toString();
    }
}
