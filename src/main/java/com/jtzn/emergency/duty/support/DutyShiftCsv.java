package com.jtzn.emergency.duty.support;

import cn.hutool.core.io.IORuntimeException;
import cn.hutool.core.text.csv.CsvReadConfig;
import cn.hutool.core.text.csv.CsvRow;
import cn.hutool.core.text.csv.CsvUtil;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.exception.ServiceException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 班次配置 CSV 导入导出。
 */
public final class DutyShiftCsv {

    private static final List<String> HEADER = List.of("班次名称", "开始时间", "结束时间", "是否跨天", "排序", "状态", "备注");
    private static final Map<String, Integer> FLAGS = Map.of("是", 1, "否", 0, "1", 1, "0", 0);
    private static final Map<String, Integer> STATUS = Map.of("启用", 1, "停用", 0, "1", 1, "0", 0);
    private static final int MAX_ROWS = 200;
    private static final int MAX_BYTES = 512 * 1024;

    private DutyShiftCsv() {
    }

    /**
     * CSV 行解析结果。
     *
     * @param line     原始行号
     * @param name     班次名称
     * @param start    开始时间
     * @param end      结束时间
     * @param crossDay 是否跨天：1是，0否
     * @param sort     排序
     * @param status   状态：1启用，0停用
     * @param remark   备注
     */
    public record ShiftRow(long line, String name, LocalTime start, LocalTime end, int crossDay,
                           Integer sort, int status, String remark) {
    }

    /**
     * 读取导入文件。
     *
     * @param file CSV 文件
     * @return 解析后的班次行
     */
    public static List<ShiftRow> read(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new ServiceException("请选择不超过 512KB 的 CSV 文件");
        }
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.getBytes())).toString();
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }
            var reader = CsvUtil.getReader(CsvReadConfig.defaultConfig().setSkipEmptyRows(true));
            var data = reader.read(new StringReader(text));
            if (data.getRowCount() == 0 || !HEADER.equals(data.getRow(0).getRawList().stream().map(String::strip).toList())) {
                throw new ServiceException("班次导入表头不正确，请先下载导入模板");
            }
            if (data.getRowCount() < 2 || data.getRowCount() > MAX_ROWS + 1) {
                throw new ServiceException("每次导入须含 1 至 200 个班次");
            }
            List<ShiftRow> rows = new ArrayList<>();
            for (int i = 1; i < data.getRowCount(); i++) {
                rows.add(parse(data.getRow(i)));
            }
            return rows;
        } catch (IOException | IORuntimeException ex) {
            throw new ServiceException("无法读取文件，请使用 UTF-8 编码的 CSV 模板");
        }
    }

    private static ShiftRow parse(CsvRow row) {
        long line = row.getOriginalLineNumber() + 1;
        if (row.size() != HEADER.size()) {
            throw new ServiceException("第 " + line + " 行：列数不正确");
        }
        try {
            List<String> cells = row.getRawList().stream().map(String::strip).toList();
            String name = cells.get(0);
            if (name.isEmpty()) {
                throw new ServiceException("班次名称不能为空");
            }
            if (name.length() > 100) {
                throw new ServiceException("班次名称不能超过100个字符");
            }
            LocalTime start = parseTime(cells.get(1), "开始时间");
            LocalTime end = parseTime(cells.get(2), "结束时间");
            int crossDay = flag(cells.get(3), FLAGS, "是否跨天");
            Integer sort = cells.get(4).isEmpty() ? null : Integer.valueOf(cells.get(4));
            int status = cells.get(5).isEmpty() ? 1 : flag(cells.get(5), STATUS, "状态");
            String remark = cells.get(6);
            if (remark.length() > 500) {
                throw new ServiceException("备注不能超过500个字符");
            }
            return new ShiftRow(line, name, start, end, crossDay, sort, status, remark);
        } catch (NumberFormatException ex) {
            throw new ServiceException("第 " + line + " 行：排序须填数字");
        } catch (ServiceException ex) {
            throw new ServiceException("第 " + line + " 行：" + ex.getMessage());
        }
    }

    private static LocalTime parseTime(String value, String field) {
        if (value.isEmpty()) {
            throw new ServiceException(field + "不能为空");
        }
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException ex) {
            throw new ServiceException(field + "格式应为 HH:mm 或 HH:mm:ss");
        }
    }

    private static int flag(String value, Map<String, Integer> codes, String field) {
        Integer result = codes.get(value);
        if (result == null) {
            throw new ServiceException(field + "无效，可选：" + String.join("、", List.of("是", "否")));
        }
        return result;
    }

    /**
     * 导入模板，仅包含表头。
     *
     * @return CSV 文本
     */
    public static String template() {
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine(HEADER.toArray(String[]::new));
        }
        return "\uFEFF" + output;
    }

    /**
     * 导出当前机构班次。
     *
     * @param shifts 班次列表
     * @return CSV 文本
     */
    public static String export(List<DutyShift> shifts) {
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine(HEADER.toArray(String[]::new));
            for (DutyShift shift : shifts) {
                csv.writeLine(
                        safeCell(Objects.toString(shift.getShiftName(), "")),
                        shift.getStartTime() == null ? "" : shift.getStartTime().toString(),
                        shift.getEndTime() == null ? "" : shift.getEndTime().toString(),
                        Integer.valueOf(1).equals(shift.getCrossDay()) ? "是" : "否",
                        shift.getSortOrder() == null ? "" : shift.getSortOrder().toString(),
                        Integer.valueOf(0).equals(shift.getStatus()) ? "停用" : "启用",
                        safeCell(Objects.toString(shift.getRemark(), "")));
            }
        }
        return "\uFEFF" + output;
    }

    private static String safeCell(String value) {
        String stripped = value.stripLeading();
        return (!stripped.isEmpty() && "=+-@＝＋－＠".indexOf(stripped.charAt(0)) >= 0)
                || (!value.isEmpty() && "\t\r\n".indexOf(value.charAt(0)) >= 0) ? "'" + value : value;
    }
}
