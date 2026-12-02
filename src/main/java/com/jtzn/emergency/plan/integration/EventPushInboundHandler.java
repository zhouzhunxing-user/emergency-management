package com.jtzn.emergency.plan.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.inbound.InboundContext;
import com.jtzn.emergency.integration.inbound.InboundHandler;
import com.jtzn.emergency.integration.pojo.IngestResult;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.service.PlanEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 事件推送入站处理器：按外部事件编号去重，新建或更新事件。
 */
@Service
@RequiredArgsConstructor
public class EventPushInboundHandler implements InboundHandler<PlanEvent> {

    private final ObjectMapper objectMapper;
    private final PlanEventService planEventService;

    @Override
    public ExternalCapability capability() {
        return ExternalCapability.EVENT_PUSH;
    }

    @Override
    public List<PlanEvent> parse(JsonNode payload) {
        JsonNode array = payload == null ? null : payload.get("records");
        if (array == null || !array.isArray()) {
            throw new ServiceException("推送报文缺少 records 数组");
        }
        List<PlanEvent> events = new ArrayList<>();
        for (JsonNode node : array) {
            try {
                events.add(objectMapper.treeToValue(node, PlanEvent.class));
            } catch (Exception ex) {
                throw new ServiceException("records 中存在无法解析的事件记录");
            }
        }
        return events;
    }

    @Override
    public IngestResult handle(List<PlanEvent> records, InboundContext context) {
        IngestResult result = new IngestResult(records.size());
        int index = 0;
        for (PlanEvent event : records) {
            index++;
            try {
                event.setOrgId(context.orgId());
                planEventService.pushExternal(event);
                result.markSuccess();
            } catch (Exception ex) {
                result.markFail("第 " + index + " 条：" + ex.getMessage());
            }
        }
        return result;
    }
}
