package com.jtzn.emergency.integration.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.entity.IntegrationOutboundLog;
import com.jtzn.emergency.integration.mapper.IntegrationOutboundLogMapper;
import com.jtzn.emergency.integration.pojo.PortResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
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

    /** 业务时区：北京时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final int MAX_LIMIT = 200;
    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_TEXT = 500;
    private static final int MAX_CONTENT = 1000;

    private final IntegrationOutboundLogMapper outboundLogMapper;
    private final BizScope bizScope;

    /**
     * 记录一次出站调用（归属机构取当前会话，调度线程下为空）。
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
        record(capability, bizType, bizId, receivers, content, result, currentOrgIdOrNull());
    }

    /**
     * 记录一次出站调用，显式指定归属机构。
     *
     * @param capability 能力
     * @param bizType    业务类型
     * @param bizId      业务ID
     * @param receivers  接收方
     * @param content    内容摘要
     * @param result     调用结果
     * @param orgId      归属机构，可空
     */
    public void record(ExternalCapability capability, String bizType, Long bizId, String receivers,
                       String content, PortResult result, Long orgId) {
        IntegrationOutboundLog log = new IntegrationOutboundLog();
        log.setOrgId(orgId);
        log.setCapability(capability.name());
        log.setBizType(bizType);
        log.setBizId(bizId);
        log.setReceivers(truncate(receivers, MAX_TEXT));
        log.setContent(truncate(content, MAX_CONTENT));
        log.setResult(result.result());
        log.setErrorMsg(PortResult.FAILED.equals(result.result()) ? truncate(result.message(), MAX_TEXT) : null);
        log.setCreatedAt(LocalDateTime.now(BUSINESS_ZONE));
        outboundLogMapper.insert(log);
    }

    /**
     * 按能力查询最近的出站调用记录，按机构隔离。
     *
     * @param capability 能力编码，可空
     * @param limit      条数
     * @return 出站日志
     */
    public List<IntegrationOutboundLog> list(String capability, Integer limit) {
        int size = limit == null || limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        List<Long> orgIds = bizScope.readableOrgIds();
        return outboundLogMapper.selectList(new LambdaQueryWrapper<IntegrationOutboundLog>()
                .eq(StringUtils.hasText(capability), IntegrationOutboundLog::getCapability,
                        capability == null ? null : capability.strip().toUpperCase())
                .and(w -> w.in(IntegrationOutboundLog::getOrgId, orgIds).or().isNull(IntegrationOutboundLog::getOrgId))
                .orderByDesc(IntegrationOutboundLog::getCreatedAt)
                .orderByDesc(IntegrationOutboundLog::getLogId)
                .last("LIMIT " + size));
    }

    /**
     * 每个能力最近一条出站日志。
     *
     * @return 能力编码 → 日志
     */
    public Map<String, IntegrationOutboundLog> latestByCapability() {
        List<IntegrationOutboundLog> logs = outboundLogMapper.selectLatestByCapability(bizScope.readableOrgIds());
        Map<String, IntegrationOutboundLog> latest = new LinkedHashMap<>();
        for (IntegrationOutboundLog log : logs) {
            latest.putIfAbsent(log.getCapability(), log);
        }
        return latest;
    }

    /**
     * 当前会话机构，调度线程无上下文时返回 null。
     */
    private Long currentOrgIdOrNull() {
        try {
            return bizScope.currentOrgId();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private String truncate(String text, int limit) {
        if (text == null) {
            return null;
        }
        return text.length() <= limit ? text : text.substring(0, limit);
    }
}
