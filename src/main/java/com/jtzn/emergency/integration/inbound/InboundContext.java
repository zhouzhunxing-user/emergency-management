package com.jtzn.emergency.integration.inbound;

/**
 * 入站处理上下文。
 *
 * @param orgId   数据归属机构
 * @param batchNo 批次号
 */
public record InboundContext(Long orgId, String batchNo) {
}
