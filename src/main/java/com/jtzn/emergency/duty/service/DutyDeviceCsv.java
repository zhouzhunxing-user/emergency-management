package com.jtzn.emergency.duty.service;

import cn.hutool.core.io.IORuntimeException;
import cn.hutool.core.text.csv.CsvReadConfig;
import cn.hutool.core.text.csv.CsvRow;
import cn.hutool.core.text.csv.CsvUtil;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendanceRegistryRequest.Device;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendanceRegistryVO;
import com.jtzn.emergency.exception.ServiceException;
import jakarta.validation.ConstraintViolation;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class DutyDeviceCsv {
    private static final List<String> HEADER = List.of("设备编号", "设备类型", "安装区域", "详细位置", "部门ID",
            "绑定岗位", "启用日期", "责任人ID", "管理状态");
    private static final List<String> FIELDS = List.of("deviceNo", "deviceType", "locationType", "location", "deptId",
            "jobType", "enabledOn", "ownerId", "enabled");
    private static final Map<String, String> TYPES = Map.of("人脸识别", "FACE", "指纹", "FINGERPRINT");
    private static final Map<String, String> LOCATIONS = Map.of("办公区", "OFFICE", "值守点", "DUTY_POINT", "作业区", "WORK_ZONE");
    private static final Map<String, String> JOBS = Map.of("坐班", "OFFICE", "外勤", "FIELD", "值守", "DUTY", "巡查", "PATROL");
    private static final int MAX_ROWS = 500;
    private static final int MAX_BYTES = 512 * 1024;

    private DutyDeviceCsv() {}

    record ImportRow(long line, Device device) {}

    static List<ImportRow> read(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) throw new ServiceException("请选择不超过 512KB 的 CSV 文件");
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.getBytes())).toString();
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            var reader = CsvUtil.getReader(CsvReadConfig.defaultConfig().setSkipEmptyRows(true));
            var data = reader.read(new StringReader(text));
            if (data.getRowCount() == 0 || !HEADER.equals(data.getRow(0).getRawList())) {
                throw new ServiceException("设备导入表头不正确，请先下载导入模板");
            }
            if (data.getRowCount() < 2 || data.getRowCount() > MAX_ROWS + 1) {
                throw new ServiceException("每次导入须含 1 至 500 台设备");
            }
            List<ImportRow> rows = new ArrayList<>();
            for (int i = 1; i < data.getRowCount(); i++) rows.add(parse(data.getRow(i)));
            return rows;
        } catch (IOException | IORuntimeException ex) {
            throw new ServiceException("无法读取文件，请使用 UTF-8 编码的 CSV 模板");
        }
    }

    private static ImportRow parse(CsvRow row) {
        long line = row.getOriginalLineNumber() + 1;
        if (row.size() != HEADER.size()) throw new ServiceException("第 " + line + " 行：列数不正确");
        try {
            var cells = row.getRawList().stream().map(String::strip).toList();
            var device = new Device(cells.get(0), code(cells.get(1), TYPES, "设备类型"),
                    code(cells.get(2), LOCATIONS, "安装区域"), cells.get(3), Long.valueOf(cells.get(4)),
                    code(cells.get(5), JOBS, "绑定岗位"), LocalDate.parse(cells.get(6)), Long.valueOf(cells.get(7)),
                    "启用".equals(code(cells.get(8), Map.of("启用", "启用", "停用", "停用"), "管理状态")));
            return new ImportRow(line, device);
        } catch (NumberFormatException | DateTimeParseException ex) {
            throw new ServiceException("第 " + line + " 行：部门和责任人须填数字 ID，日期格式为 yyyy-MM-dd");
        } catch (ServiceException ex) {
            throw new ServiceException("第 " + line + " 行：" + ex.getMessage());
        }
    }

    private static String code(String value, Map<String, String> codes, String field) {
        String result = codes.get(value);
        if (result != null) return result;
        if (codes.containsValue(value)) return value;
        throw new ServiceException(field + "无效，可选：" + String.join("、", codes.keySet().stream().sorted().toList()));
    }

    static String validationMessage(Set<ConstraintViolation<Device>> errors) {
        return errors.stream().map(error -> {
            int column = FIELDS.indexOf(error.getPropertyPath().toString());
            return (column < 0 ? "数据" : HEADER.get(column)) + "：" + error.getMessage();
        }).sorted().findFirst().orElse("数据不合法");
    }

    public static String template() {
        var output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) { csv.writeLine(HEADER.toArray(String[]::new)); }
        return "\uFEFF" + output;
    }

    static String export(List<AttendanceRegistryVO.Device> rows) {
        var output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("机构", "设备编号", "设备类型", "安装区域", "详细位置", "部门ID", "部门", "绑定岗位",
                    "启用日期", "责任人ID", "责任人", "管理状态", "在线状态");
            for (var row : rows) {
                csv.writeLine(Arrays.stream(new Object[]{row.getOrgName(), row.getDeviceNo(), label(TYPES, row.getDeviceType()),
                        label(LOCATIONS, row.getLocationType()), row.getLocation(), row.getDeptId(), row.getDeptName(),
                        label(JOBS, row.getJobType()), row.getEnabledOn(), row.getOwnerId(), row.getOwnerName(),
                        Boolean.TRUE.equals(row.getEnabled()) ? "启用" : "停用", "未知（未接入）"})
                        .map(value -> safeCell(Objects.toString(value, ""))).toArray(String[]::new));
            }
        }
        return "\uFEFF" + output;
    }

    private static String label(Map<String, String> labels, String code) {
        return labels.entrySet().stream().filter(entry -> entry.getValue().equals(code))
                .map(Map.Entry::getKey).findFirst().orElse(code);
    }

    private static String safeCell(String value) {
        String stripped = value.stripLeading();
        return (!stripped.isEmpty() && "=+-@＝＋－＠".indexOf(stripped.charAt(0)) >= 0)
                || (!value.isEmpty() && "\t\r\n".indexOf(value.charAt(0)) >= 0) ? "'" + value : value;
    }
}
