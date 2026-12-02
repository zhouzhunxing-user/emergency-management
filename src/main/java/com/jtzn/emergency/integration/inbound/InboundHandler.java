package com.jtzn.emergency.integration.inbound;

import com.fasterxml.jackson.databind.JsonNode;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.pojo.IngestResult;

import java.util.List;

/**
 * 外部能力入站处理器，每种能力在对应业务包内实现一个。
 *
 * @param <T> 单条记录类型
 */
public interface InboundHandler<T> {

    /**
     * 对应能力。
     *
     * @return 能力
     */
    ExternalCapability capability();

    /**
     * 解析并校验报文中是否含记录数组。
     *
     * @param payload 推送报文
     * @return 记录列表
     */
    List<T> parse(JsonNode payload);

    /**
     * 逐条处理，单条失败不影响其他条。
     *
     * @param records 记录列表
     * @param context 归属机构与批次号
     * @return 处理结果
     */
    IngestResult handle(List<T> records, InboundContext context);
}
