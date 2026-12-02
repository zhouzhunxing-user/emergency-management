package com.jtzn.emergency.integration.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.entity.IntegrationSyncLog;
import com.jtzn.emergency.integration.mapper.IntegrationSyncLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 入站同步日志：每次外部推送记一条批次结果。
 */
@Service
@RequiredArgsConstructor
public class IntegrationSyncLogService {

    private static final int MAX_LIMIT = 200;
    private static final int DEFAULT_LIMIT = 50;

    private final IntegrationSyncLogMapper syncLogMapper;

    /**
     * 记录一次推送结果。
     *
     * @param capability 能力
     * @param batchNo    批次号
     * @param total      总条数
     * @param success    成功条数
     * @param failed     失败条数
     * @param status     结果
     * @param errorMsg   失败明细
     * @param digest     报文摘要
     */
    public void record(ExternalCapability capability, String batchNo, int total, int success, int failed,
                       String status, String errorMsg, String digest) {
        IntegrationSyncLog log = new IntegrationSyncLog();
        log.setCapability(capability.name());
        log.setBatchNo(batchNo);
        log.setTotalCount(total);
        log.setSuccessCount(success);
        log.setFailCount(failed);
        log.setStatus(status);
        log.setErrorMsg(errorMsg);
        log.setPayloadDigest(digest);
        log.setReceivedAt(LocalDateTime.now());
        syncLogMapper.insert(log);
    }

    /**
     * 按能力查询最近的同步批次。
     *
     * @param capability 能力编码，可空
     * @param limit      条数
     * @return 批次日志
     */
    public List<IntegrationSyncLog> list(String capability, Integer limit) {
        int size = limit == null || limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        return syncLogMapper.selectList(new LambdaQueryWrapper<IntegrationSyncLog>()
                .eq(StringUtils.hasText(capability), IntegrationSyncLog::getCapability,
                        capability == null ? null : capability.strip().toUpperCase())
                .orderByDesc(IntegrationSyncLog::getReceivedAt)
                .orderByDesc(IntegrationSyncLog::getLogId)
                .last("LIMIT " + size));
    }

    /**
     * 每个能力最近一条同步日志。
     *
     * @return 能力编码 → 日志
     */
    public Map<String, IntegrationSyncLog> latestByCapability() {
        List<IntegrationSyncLog> logs = syncLogMapper.selectList(new LambdaQueryWrapper<IntegrationSyncLog>()
                .orderByDesc(IntegrationSyncLog::getReceivedAt)
                .orderByDesc(IntegrationSyncLog::getLogId)
                .last("LIMIT 200"));
        Map<String, IntegrationSyncLog> latest = new LinkedHashMap<>();
        for (IntegrationSyncLog log : logs) {
            latest.putIfAbsent(log.getCapability(), log);
        }
        return latest;
    }
}
