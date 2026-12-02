package com.jtzn.emergency.integration.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.entity.IntegrationOutboundLog;
import com.jtzn.emergency.integration.mapper.IntegrationOutboundLogMapper;
import com.jtzn.emergency.integration.pojo.PortResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 出站调用日志：短信、调度推送、跨省共享等调用都记录真实结果，模拟也如实记录。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IntegrationOutboundLogService {

    private static final int MAX_TEXT = 500;
    private static final int MAX_CONTENT = 1000;

    private final IntegrationOutboundLogMapper outboundLogMapper;

    /**
     * 记录一次出站调用。
     *
     * @param capability 能力
     * @param bizType    业务类型
     * @param bizId      业务ID
     * @param receivers  接收方
     * @param content    内容摘要
     * @param result     调用结果
     */
    public void record(ExternalCapability capability, String bizType, Long bizId, String receivers,
                       String content, PortResult result) {
        IntegrationOutboundLog log = new IntegrationOutboundLog();
        log.setCapability(capability.name());
        log.setBizType(bizType);
        log.setBizId(bizId);
        log.setReceivers(truncate(receivers, MAX_TEXT));
        log.setContent(truncate(content, MAX_CONTENT));
        log.setResult(result.result());
        log.setErrorMsg(PortResult.FAILED.equals(result.result()) ? truncate(result.message(), MAX_TEXT) : null);
        log.setCreatedAt(LocalDateTime.now());
        outboundLogMapper.insert(log);
    }

    /**
     * 每个能力最近一条出站日志。
     *
     * @return 能力编码 → 日志
     */
    public Map<String, IntegrationOutboundLog> latestByCapability() {
        List<IntegrationOutboundLog> logs = outboundLogMapper.selectList(
                new LambdaQueryWrapper<IntegrationOutboundLog>()
                        .orderByDesc(IntegrationOutboundLog::getCreatedAt)
                        .orderByDesc(IntegrationOutboundLog::getLogId)
                        .last("LIMIT 200"));
        Map<String, IntegrationOutboundLog> latest = new LinkedHashMap<>();
        for (IntegrationOutboundLog log : logs) {
            latest.putIfAbsent(log.getCapability(), log);
        }
        return latest;
    }

    private String truncate(String text, int limit) {
        if (text == null) {
            return null;
        }
        return text.length() <= limit ? text : text.substring(0, limit);
    }
}
