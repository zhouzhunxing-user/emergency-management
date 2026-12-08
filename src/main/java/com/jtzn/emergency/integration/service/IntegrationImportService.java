package com.jtzn.emergency.integration.service;

import cn.hutool.core.io.IORuntimeException;
import cn.hutool.core.text.csv.CsvReadConfig;
import cn.hutool.core.text.csv.CsvRow;
import cn.hutool.core.text.csv.CsvUtil;
import com.jtzn.emergency.common.export.ExcelReader;
import com.jtzn.emergency.common.export.ExcelWriter;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.duty.integration.ComplaintWorkorderInboundHandler;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendancePushRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendancePushResultVO;
import com.jtzn.emergency.duty.service.DutyAttendanceService;
import com.jtzn.emergency.event.service.HistoricalEventImportService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.inbound.InboundContext;
import com.jtzn.emergency.integration.pojo.ImportFailureVO;
import com.jtzn.emergency.integration.pojo.IngestResult;
import com.jtzn.emergency.integration.pojo.IntegrationPushResultVO;
import com.jtzn.emergency.resource.integration.WarehouseIotInboundHandler;
import com.jtzn.emergency.resource.integration.WarehouseIotRecord;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 外部数据手工导入：能力未接入或需要补录时，按模板导入并记为手工来源。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IntegrationImportService {

    private static final int MAX_ROWS = 500;
    /** 业务时区：北京时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final int MAX_FILE_SIZE = 512 * 1024;
    private static final int MAX_EXCEL_SIZE = 2 * 1024 * 1024;
    private static final DateTimeFormatter BATCH_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final List<String> ATTENDANCE_HEADER = List.of(
            "外部记录ID", "外部工号", "考勤日期", "班次", "应上班时间", "应下班时间",
            "签到时间", "签退时间", "状态", "迟到分钟", "早退分钟");
    private static final List<String> WAREHOUSE_HEADER = List.of(
            "仓库", "物资名称", "库存数量", "批次号", "采集时间");
    private static final List<String> COMPLAINT_HEADER = List.of(
            "外部工单号", "来电时间", "投诉人", "联系电话", "投诉事项", "详情说明");

    private final DutyAttendanceService attendanceService;
    private final WarehouseIotInboundHandler warehouseHandler;
    private final ComplaintWorkorderInboundHandler complaintWorkorderHandler;
    private final IntegrationSyncLogService syncLogService;
    private final HistoricalEventImportService historicalEventImportService;
    private final BizScope bizScope;

    /**
     * 手工导入模板文件。
     *
     * @param content     文件内容
     * @param fileName    文件名
     * @param contentType 内容类型
     */
    public record TemplateFile(byte[] content, String fileName, String contentType) {
    }


    /**
     * 导入指定能力的 CSV 数据。
     *
     * @param capabilityCode 能力编码
     * @param file           CSV 文件
     * @return 导入结果
     */
    public IntegrationPushResultVO importData(String capabilityCode, MultipartFile file) {
        ExternalCapability capability = ExternalCapability.of(capabilityCode);
        if (!capability.isImportSupported()) {
            throw new ServiceException("能力「" + capability.getCapabilityName() + "」暂不支持手工导入");
        }
        bizScope.assertLocalWrite();
        String batchNo = "IMP-" + capability.name() + "-" + LocalDateTime.now(BUSINESS_ZONE).format(BATCH_TIME);
        return switch (capability) {
            case ATTENDANCE -> importAttendance(file, batchNo);
            case WAREHOUSE_IOT -> importWarehouse(file, batchNo);
            case EVENT_PUSH -> importEvents(file, batchNo);
            case COMPLAINT_WORKORDER -> importComplaints(file, batchNo);
            default -> throw new ServiceException("能力「" + capability.getCapabilityName() + "」暂不支持手工导入");
        };
    }

    /**
     * 导入模板内容。
     *
     * @param capabilityCode 能力编码
     * @return 模板文件
     */
    public TemplateFile template(String capabilityCode) {
        ExternalCapability capability = ExternalCapability.of(capabilityCode);
        if (!capability.isImportSupported()) {
            throw new ServiceException("能力「" + capability.getCapabilityName() + "」暂不支持手工导入");
        }
        if (capability == ExternalCapability.EVENT_PUSH) {
            byte[] content = ExcelWriter.write("历史事件导入模板", HistoricalEventImportService.TEMPLATE_HEADERS,
                    List.of(HistoricalEventImportService.TEMPLATE_SAMPLE_ROW));
            return new TemplateFile(content, "EVENT_PUSH-template.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        }
        List<String> header = switch (capability) {
            case ATTENDANCE -> ATTENDANCE_HEADER;
            case COMPLAINT_WORKORDER -> COMPLAINT_HEADER;
            default -> WAREHOUSE_HEADER;
        };
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine(header.toArray(String[]::new));
        }
        return new TemplateFile(("\uFEFF" + output).getBytes(StandardCharsets.UTF_8),
                capability.name() + "-template.csv", "text/csv;charset=UTF-8");
    }

    /**
     * 历史事件 Excel 导入：逐行校验，失败行返回明细。
     */
    private IntegrationPushResultVO importEvents(MultipartFile file, String batchNo) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_EXCEL_SIZE) {
            throw new ServiceException("请选择不超过 2MB 的 Excel 文件");
        }
        List<String> header;
        try (var input = file.getInputStream()) {
            header = ExcelReader.readHeader(input);
        } catch (IOException ex) {
            throw new ServiceException("无法读取文件，请使用下载的 Excel 模板");
        }
        if (!HistoricalEventImportService.acceptsHeader(header)) {
            throw new ServiceException("导入表头不正确，请先下载最新模板（金额列已注明万元/元）");
        }
        List<HistoricalEventImportService.ExcelRow> rows;
        try (var input = file.getInputStream()) {
            rows = ExcelReader.readIndexed(input,
                    (rowNumber, values) -> new HistoricalEventImportService.ExcelRow(rowNumber, values));
        } catch (IOException ex) {
            throw new ServiceException("无法读取文件，请使用下载的 Excel 模板");
        }
        if (rows.isEmpty()) {
            throw new ServiceException("文件中没有可导入的数据");
        }
        if (rows.size() > MAX_ROWS) {
            throw new ServiceException("每次导入须含 1 至 " + MAX_ROWS + " 条数据");
        }
        List<ImportFailureVO> failures = historicalEventImportService.importRows(rows);
        int success = rows.size() - failures.size();
        String status = failures.isEmpty() ? "SUCCESS" : success == 0 ? "FAILED" : "PARTIAL";
        String message = failures.isEmpty() ? "全部成功" : "成功 " + success + " 条，失败 " + failures.size() + " 条";
        syncLogService.record(ExternalCapability.EVENT_PUSH, batchNo, rows.size(), success, failures.size(),
                status, failures.isEmpty() ? null : failureSummary(failures), null,
                bizScope.currentOrgId(), IntegrationSyncLogService.SOURCE_IMPORT);
        log.info("历史事件导入：batchNo={}，total={}，success={}", batchNo, rows.size(), success);
        IntegrationPushResultVO result = new IntegrationPushResultVO();
        result.setBatchNo(batchNo);
        result.setTotal(rows.size());
        result.setSuccess(success);
        result.setFailed(failures.size());
        result.setMessage(message);
        result.setFailures(failures);
        return result;
    }

    /**
     * 考勤 CSV 导入：按外部记录ID更新或新增，来源记为手工导入。
     */
    private IntegrationPushResultVO importAttendance(MultipartFile file, String batchNo) {
        List<List<String>> rows = readCsv(file, ATTENDANCE_HEADER);
        List<AttendancePushRequest.AttendancePushRecord> records = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            long line = i + 2;
            List<String> cells = rows.get(i);
            AttendancePushRequest.AttendancePushRecord record = new AttendancePushRequest.AttendancePushRecord();
            record.setRecordId(required(cells.get(0), line, "外部记录ID"));
            record.setEmployeeNo(required(cells.get(1), line, "外部工号"));
            record.setAttendanceDate(date(cells.get(2), line, "考勤日期"));
            record.setShiftName(blankToNull(cells.get(3)));
            record.setScheduledStart(dateTime(cells.get(4), line, "应上班时间"));
            record.setScheduledEnd(dateTime(cells.get(5), line, "应下班时间"));
            record.setCheckInTime(dateTime(cells.get(6), line, "签到时间"));
            record.setCheckOutTime(dateTime(cells.get(7), line, "签退时间"));
            record.setStatus(blankToNull(cells.get(8)));
            record.setLateMinutes(number(cells.get(9), line, "迟到分钟"));
            record.setEarlyMinutes(number(cells.get(10), line, "早退分钟"));
            records.add(record);
        }
        AttendancePushRequest request = new AttendancePushRequest();
        request.setBatchNo(batchNo);
        request.setRecords(records);
        AttendancePushResultVO vo = attendanceService.ingest(request, "IMPORT", bizScope.currentOrgId());
        String status = vo.getFailed() == 0 ? "SUCCESS" : vo.getSuccess() == 0 ? "FAILED" : "PARTIAL";
        syncLogService.record(ExternalCapability.ATTENDANCE, batchNo, vo.getTotal(), vo.getSuccess(), vo.getFailed(),
                status, "全部成功".equals(vo.getMessage()) ? null : vo.getMessage(), null,
                bizScope.currentOrgId(), IntegrationSyncLogService.SOURCE_IMPORT);
        log.info("考勤手工导入：batchNo={}，total={}，success={}", batchNo, vo.getTotal(), vo.getSuccess());
        IntegrationPushResultVO result = new IntegrationPushResultVO();
        result.setBatchNo(batchNo);
        result.setTotal(vo.getTotal());
        result.setSuccess(vo.getSuccess());
        result.setFailed(vo.getFailed());
        result.setMessage(vo.getMessage());
        return result;
    }

    /**
     * 客服投诉工单 CSV 导入：走与外部推送相同的入站处理器，来源记为手工导入。
     */
    private IntegrationPushResultVO importComplaints(MultipartFile file, String batchNo) {
        List<List<String>> rows = readCsv(file, COMPLAINT_HEADER);
        List<ComplaintWorkorderInboundHandler.Record> records = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            long line = i + 2;
            List<String> cells = rows.get(i);
            ComplaintWorkorderInboundHandler.Record record = new ComplaintWorkorderInboundHandler.Record();
            record.setWorkOrderNo(required(cells.get(0), line, "外部工单号"));
            record.setCallTime(blankToNull(cells.get(1)));
            record.setCallerName(blankToNull(cells.get(2)));
            record.setContactNumber(blankToNull(cells.get(3)));
            record.setTitle(required(cells.get(4), line, "投诉事项"));
            record.setContent(blankToNull(cells.get(5)));
            records.add(record);
        }
        IngestResult ingest = complaintWorkorderHandler.handle(records,
                new InboundContext(bizScope.currentOrgId(), batchNo, InboundContext.SOURCE_IMPORT));
        // 手工导入必须写 IMPORT 来源，绝不伪装成外部实时推送
        syncLogService.record(ExternalCapability.COMPLAINT_WORKORDER, batchNo, ingest.getTotal(),
                ingest.getSuccess(), ingest.getFailed(), ingest.status(), ingest.errorMessage(), null,
                bizScope.currentOrgId(), IntegrationSyncLogService.SOURCE_IMPORT);
        log.info("客服工单手工导入：batchNo={}，total={}，success={}", batchNo, ingest.getTotal(), ingest.getSuccess());
        IntegrationPushResultVO result = new IntegrationPushResultVO();
        result.setBatchNo(batchNo);
        result.setTotal(ingest.getTotal());
        result.setSuccess(ingest.getSuccess());
        result.setFailed(ingest.getFailed());
        result.setMessage(ingest.errorMessage() == null ? "全部成功" : ingest.errorMessage());
        return result;
    }

    /**
     * 仓储库存 CSV 导入：按当前库存生成来源为物联的流水，更新仓库同步时间。
     */
    private IntegrationPushResultVO importWarehouse(MultipartFile file, String batchNo) {
        List<List<String>> rows = readCsv(file, WAREHOUSE_HEADER);
        List<WarehouseIotRecord> records = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            long line = i + 2;
            List<String> cells = rows.get(i);
            WarehouseIotRecord record = new WarehouseIotRecord();
            record.setWarehouseName(required(cells.get(0), line, "仓库"));
            record.setMaterialName(required(cells.get(1), line, "物资名称"));
            record.setQuantity(decimal(cells.get(2), line, "库存数量"));
            record.setBatchNo(blankToNull(cells.get(3)));
            record.setOccurredAt(dateTime(cells.get(4), line, "采集时间"));
            records.add(record);
        }
        IngestResult ingest = warehouseHandler.handle(records,
                new InboundContext(bizScope.currentOrgId(), batchNo, InboundContext.SOURCE_IMPORT));
        syncLogService.record(ExternalCapability.WAREHOUSE_IOT, batchNo, ingest.getTotal(), ingest.getSuccess(),
                ingest.getFailed(), ingest.status(), ingest.errorMessage(), null,
                bizScope.currentOrgId(), IntegrationSyncLogService.SOURCE_IMPORT);
        log.info("仓储库存手工导入：batchNo={}，total={}，success={}", batchNo, ingest.getTotal(), ingest.getSuccess());
        IntegrationPushResultVO result = new IntegrationPushResultVO();
        result.setBatchNo(batchNo);
        result.setTotal(ingest.getTotal());
        result.setSuccess(ingest.getSuccess());
        result.setFailed(ingest.getFailed());
        result.setMessage(ingest.errorMessage() == null ? "全部成功" : ingest.errorMessage());
        return result;
    }

    /**
     * 读取并校验 CSV 表头与行数。
     */
    private List<List<String>> readCsv(MultipartFile file, List<String> header) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_FILE_SIZE) {
            throw new ServiceException("请选择不超过 512KB 的 CSV 文件");
        }
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.getBytes())).toString();
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }
            var reader = CsvUtil.getReader(CsvReadConfig.defaultConfig().setSkipEmptyRows(true));
            var data = reader.read(new StringReader(text));
            if (data.getRowCount() == 0
                    || !header.equals(data.getRow(0).getRawList().stream().map(String::strip).toList())) {
                throw new ServiceException("导入表头不正确，请先下载模板");
            }
            if (data.getRowCount() < 2 || data.getRowCount() > MAX_ROWS + 1) {
                throw new ServiceException("每次导入须含 1 至 " + MAX_ROWS + " 条数据");
            }
            List<List<String>> rows = new ArrayList<>();
            for (int i = 1; i < data.getRowCount(); i++) {
                CsvRow row = data.getRow(i);
                if (row.size() > header.size()) {
                    throw new ServiceException("第 " + (i + 1) + " 行：列数不正确");
                }
                List<String> cells = new ArrayList<>(row.getRawList().stream().map(String::strip).toList());
                while (cells.size() < header.size()) {
                    cells.add("");
                }
                if (cells.stream().allMatch(String::isEmpty)) {
                    continue;
                }
                rows.add(cells);
            }
            if (rows.isEmpty()) {
                throw new ServiceException("文件中没有可导入的数据");
            }
            return rows;
        } catch (IOException | IORuntimeException ex) {
            throw new ServiceException("无法读取文件，请使用 UTF-8 编码的 CSV 模板");
        }
    }

    /**
     * 行级失败摘要：拼成「第N行：原因」并按 1000 字截断，避免撑爆日志列。
     *
     * @param failures 失败明细
     * @return 摘要文本
     */
    private String failureSummary(List<ImportFailureVO> failures) {
        StringBuilder builder = new StringBuilder();
        for (ImportFailureVO failure : failures) {
            if (builder.length() > 0) {
                builder.append("；");
            }
            builder.append("第 ").append(failure.getRow()).append(" 行：").append(failure.getReason());
            if (builder.length() >= 1000) {
                break;
            }
        }
        return builder.length() <= 1000 ? builder.toString() : builder.substring(0, 1000);
    }

    private String required(String text, long line, String label) {
        if (!StringUtils.hasText(text)) {
            throw new ServiceException("第 " + line + " 行：" + label + "不能为空");
        }
        return text.strip();
    }

    private String blankToNull(String text) {
        return StringUtils.hasText(text) ? text.strip() : null;
    }

    private LocalDate date(String text, long line, String label) {
        try {
            return LocalDate.parse(required(text, line, label));
        } catch (Exception ex) {
            throw new ServiceException("第 " + line + " 行：" + label + "格式应为 yyyy-MM-dd");
        }
    }

    private LocalDateTime dateTime(String text, long line, String label) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        String value = text.strip().replace('T', ' ');
        if (value.length() == 16) {
            value += ":00";
        }
        try {
            return LocalDateTime.parse(value, DATE_TIME);
        } catch (Exception ex) {
            throw new ServiceException("第 " + line + " 行：" + label + "格式应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    private Integer number(String text, long line, String label) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        try {
            return Integer.parseInt(text.strip());
        } catch (NumberFormatException ex) {
            throw new ServiceException("第 " + line + " 行：" + label + "应为整数");
        }
    }

    private BigDecimal decimal(String text, long line, String label) {
        try {
            BigDecimal value = new BigDecimal(required(text, line, label));
            if (value.compareTo(BigDecimal.ZERO) < 0) {
                throw new ServiceException("第 " + line + " 行：" + label + "不能为负数");
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new ServiceException("第 " + line + " 行：" + label + "格式不正确");
        }
    }
}
