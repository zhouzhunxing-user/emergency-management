package com.jtzn.emergency.duty.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.duty.service.DutyCommIntakeService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.inbound.InboundContext;
import com.jtzn.emergency.integration.inbound.InboundHandler;
import com.jtzn.emergency.integration.pojo.IngestResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 客服投诉工单入站：外部 96122 推送或手工 CSV 导入，按 (机构, 工单号) 幂等落库
 * 来电 + 信息记录 + 投诉工单，并在来源上区分推送 / 导入 / 模拟演练。
 */
@Service
@RequiredArgsConstructor
public class ComplaintWorkorderInboundHandler implements InboundHandler<ComplaintWorkorderInboundHandler.Record> {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ObjectMapper objectMapper;
    private final DutyCommIntakeService intakeService;

    @Override
    public ExternalCapability capability() {
        return ExternalCapability.COMPLAINT_WORKORDER;
    }

    @Override
    public List<Record> parse(JsonNode payload) {
        JsonNode array = payload == null ? null : payload.get("records");
        if (array == null || !array.isArray()) {
            throw new ServiceException("推送报文缺少 records 数组");
        }
        List<Record> records = new ArrayList<>();
        for (JsonNode node : array) {
            try {
                records.add(objectMapper.treeToValue(node, Record.class));
            } catch (Exception ex) {
                throw new ServiceException("records 中存在无法解析的客服工单");
            }
        }
        return records;
    }

    @Override
    public IngestResult handle(List<Record> records, InboundContext context) {
        IngestResult result = new IngestResult(records.size());
        int index = 0;
        for (Record record : records) {
            index++;
            try {
                if (!StringUtils.hasText(record.getWorkOrderNo())) {
                    throw new ServiceException("外部工单号不能为空");
                }
                String intakeMode = context.manualImport() ? "IMPORT"
                        : context.simulated() ? "SIMULATED" : "EXTERNAL";
                String sourceChannel = context.manualImport()
                        ? DutyCommIntakeService.SOURCE_IMPORT : DutyCommIntakeService.SOURCE_CUSTOMER_PUSH;
                intakeService.ingestComplaint(context.orgId(), record.getWorkOrderNo().strip(),
                        parseTime(record.getCallTime()), record.getCallerName(), record.getContactNumber(),
                        StringUtils.hasText(record.getTitle()) ? record.getTitle() : "客服转办投诉",
                        record.getContent(), intakeMode, sourceChannel, null);
                result.markSuccess();
            } catch (Exception ex) {
                result.markFail("第 " + index + " 条：" + ex.getMessage());
            }
        }
        return result;
    }

    private LocalDateTime parseTime(String text) {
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
            throw new ServiceException("来电时间格式应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    /**
     * 客服工单记录。
     */
    @lombok.Data
    public static class Record {
        /** 外部工单号 */
        private String workOrderNo;
        /** 来电时间 */
        private String callTime;
        /** 投诉人 */
        private String callerName;
        /** 联系电话 */
        private String contactNumber;
        /** 投诉事项 */
        private String title;
        /** 详情说明 */
        private String content;
    }
}
