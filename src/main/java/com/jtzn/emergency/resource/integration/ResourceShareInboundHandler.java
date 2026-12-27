package com.jtzn.emergency.resource.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.inbound.InboundContext;
import com.jtzn.emergency.integration.inbound.InboundHandler;
import com.jtzn.emergency.integration.pojo.IngestResult;
import com.jtzn.emergency.resource.entity.ResourceShareRecord;
import com.jtzn.emergency.resource.mapper.ResourceShareRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 邻省/外部应急资源共享入站处理器：承接 /open/integration/CROSS_PROVINCE_SHARE/push。
 */
@Service
@RequiredArgsConstructor
public class ResourceShareInboundHandler implements InboundHandler<Map<String, Object>> {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final ResourceShareRecordMapper shareRecordMapper;

    @Override
    public ExternalCapability capability() {
        return ExternalCapability.CROSS_PROVINCE_SHARE;
    }

    @Override
    public List<Map<String, Object>> parse(JsonNode payload) {
        JsonNode array = payload == null ? null : payload.get("records");
        if (array == null || !array.isArray()) {
            throw new ServiceException("推送报文缺少 records 数组");
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (JsonNode node : array) {
            rows.add(Map.of(
                    "sourceUnit", text(node, "sourceUnit", "外部协作单位"),
                    "channel", text(node, "channel", "外部共享入站"),
                    "scope", text(node, "scope", "应急资源清单"),
                    "remark", text(node, "remark", "")));
        }
        return rows;
    }

    @Override
    public IngestResult handle(List<Map<String, Object>> records, InboundContext context) {
        IngestResult result = new IngestResult(records.size());
        int index = 0;
        for (Map<String, Object> item : records) {
            index++;
            try {
                String sourceUnit = String.valueOf(item.getOrDefault("sourceUnit", "外部协作单位")).strip();
                String scope = String.valueOf(item.getOrDefault("scope", "应急资源清单")).strip();
                if (!StringUtils.hasText(scope)) {
                    throw new ServiceException("共享内容 scope 不能为空");
                }
                ResourceShareRecord record = new ResourceShareRecord();
                record.setOrgId(context.orgId());
                record.setTargetOrgId(context.orgId());
                record.setTarget(truncate(sourceUnit, 200));
                record.setChannel(truncate(String.valueOf(item.getOrDefault("channel", "外部共享入站")), 60));
                record.setShareMode("INBOUND");
                record.setRecordStatus("SENT");
                record.setScope(truncate(scope, 950));
                record.setShareTime(LocalDateTime.now(BUSINESS_ZONE));
                shareRecordMapper.insert(record);
                result.markSuccess();
            } catch (Exception ex) {
                result.markFail("第 " + index + " 条：" + ex.getMessage());
            }
        }
        return result;
    }

    private String text(JsonNode node, String field, String fallback) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return fallback;
        }
        String value = node.get(field).asText("").strip();
        return value.isEmpty() ? fallback : value;
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
