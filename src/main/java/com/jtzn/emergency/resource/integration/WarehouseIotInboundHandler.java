package com.jtzn.emergency.resource.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.inbound.InboundContext;
import com.jtzn.emergency.integration.inbound.InboundHandler;
import com.jtzn.emergency.integration.pojo.IngestResult;
import com.jtzn.emergency.resource.service.ResourceMaterialService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 仓储物联入站处理器：更新仓库物联状态与最近同步时间，按实时库存生成来源为物联的流水。
 */
@Service
@RequiredArgsConstructor
public class WarehouseIotInboundHandler implements InboundHandler<WarehouseIotRecord> {

    private final ObjectMapper objectMapper;
    private final ResourceMaterialService materialService;

    @Override
    public ExternalCapability capability() {
        return ExternalCapability.WAREHOUSE_IOT;
    }

    @Override
    public List<WarehouseIotRecord> parse(JsonNode payload) {
        JsonNode array = payload == null ? null : payload.get("records");
        if (array == null || !array.isArray()) {
            throw new ServiceException("推送报文缺少 records 数组");
        }
        List<WarehouseIotRecord> records = new ArrayList<>();
        for (JsonNode node : array) {
            try {
                records.add(objectMapper.treeToValue(node, WarehouseIotRecord.class));
            } catch (Exception ex) {
                throw new ServiceException("records 中存在无法解析的仓储记录");
            }
        }
        return records;
    }

    @Override
    public IngestResult handle(List<WarehouseIotRecord> records, InboundContext context) {
        IngestResult result = new IngestResult(records.size());
        int index = 0;
        for (WarehouseIotRecord record : records) {
            index++;
            try {
                materialService.applyIotStock(context.orgId(), record, context.source());
                result.markSuccess();
            } catch (Exception ex) {
                result.markFail("第 " + index + " 条：" + ex.getMessage());
            }
        }
        return result;
    }
}
