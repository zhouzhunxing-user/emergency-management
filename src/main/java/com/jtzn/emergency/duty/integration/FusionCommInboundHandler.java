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
 * 融合语音网关入站：接收外部网关推送的来电/通话事件，按 source_record_id 幂等落库。
 */
@Service
@RequiredArgsConstructor
public class FusionCommInboundHandler implements InboundHandler<FusionCommInboundHandler.Event> {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ObjectMapper objectMapper;
    private final DutyCommIntakeService intakeService;

    @Override
    public ExternalCapability capability() {
        return ExternalCapability.FUSION_COMM;
    }

    @Override
    public List<Event> parse(JsonNode payload) {
        JsonNode array = payload == null ? null : payload.get("records");
        if (array == null || !array.isArray()) {
            throw new ServiceException("推送报文缺少 records 数组");
        }
        List<Event> records = new ArrayList<>();
        for (JsonNode node : array) {
            try {
                records.add(objectMapper.treeToValue(node, Event.class));
            } catch (Exception ex) {
                throw new ServiceException("records 中存在无法解析的语音事件");
            }
        }
        return records;
    }

    @Override
    public IngestResult handle(List<Event> records, InboundContext context) {
        IngestResult result = new IngestResult(records.size());
        int index = 0;
        for (Event event : records) {
            index++;
            try {
                if (!StringUtils.hasText(event.getSourceRecordId())) {
                    throw new ServiceException("sourceRecordId 不能为空");
                }
                intakeService.ingestVoiceEvent(context.orgId(), new DutyCommIntakeService.FusionVoiceEvent(
                        event.getSourceRecordId().strip(), event.getCallerName(), event.getContactNumber(),
                        parseTime(event.getCallTime()), event.getDirection(), event.getVoiceState(),
                        event.getDurationSeconds(), event.getRecordingRef(), event.getSummary()));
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
            throw new ServiceException("通话时间格式应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    /**
     * 语音网关事件。
     */
    @lombok.Data
    public static class Event {
        /** 网关侧稳定ID */
        private String sourceRecordId;
        /** 来电人 */
        private String callerName;
        /** 号码 */
        private String contactNumber;
        /** 通话时间 */
        private String callTime;
        /** INBOUND/OUTBOUND */
        private String direction;
        /** RINGING/ACTIVE/ENDED */
        private String voiceState;
        /** 时长（秒） */
        private Integer durationSeconds;
        /** 录音地址 */
        private String recordingRef;
        /** 摘要 */
        private String summary;
    }
}
