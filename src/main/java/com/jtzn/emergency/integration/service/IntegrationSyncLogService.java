package com.jtzn.emergency.integration.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.entity.IntegrationSyncLog;
import com.jtzn.emergency.integration.mapper.IntegrationSyncLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 入站同步日志：每次外部推送记一条批次结果。
 */
@Service
@RequiredArgsConstructor
public class IntegrationSyncLogService {

    /** 业务时区：北京时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final int MAX_LIMIT = 200;
    private static final int DEFAULT_LIMIT = 50;
    /** 失败明细最大长度，避免超长报文撑爆 error_msg 列 */
    private static final int MAX_ERROR_TEXT = 1000;

    /** 来源：外部实时推送 */
    public static final String SOURCE_PUSH = "PUSH";
    /** 来源：手工表格导入 */
    public static final String SOURCE_IMPORT = "IMPORT";
    /** 来源：系统内模拟演练，不代表外部系统真实推送 */
    public static final String SOURCE_SIMULATED = "SIMULATED";

    private final IntegrationSyncLogMapper syncLogMapper;
    private final BizScope bizScope;

    /**
     * 记录一次推送结果（默认来源 PUSH，平台级无机构）。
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
        record(capability, batchNo, total, success, failed, status, errorMsg, digest, null, SOURCE_PUSH);
    }

    /**
     * 记录一次推送/导入结果，显式区分归属机构与来源。
     *
     * @param capability 能力
     * @param batchNo    批次号
     * @param total      总条数
     * @param success    成功条数
     * @param failed     失败条数
     * @param status     结果
     * @param errorMsg   失败明细
     * @param digest     报文摘要
     * @param orgId      归属机构，可空（平台级）
     * @param source     来源 PUSH / IMPORT
     */
    public void record(ExternalCapability capability, String batchNo, int total, int success, int failed,
                       String status, String errorMsg, String digest, Long orgId, String source) {
        IntegrationSyncLog log = new IntegrationSyncLog();
        log.setOrgId(orgId);
        log.setCapability(capability.name());
        log.setSource(StringUtils.hasText(source) ? source.strip().toUpperCase() : SOURCE_PUSH);
        log.setBatchNo(batchNo);
        log.setTotalCount(total);
        log.setSuccessCount(success);
        log.setFailCount(failed);
        log.setStatus(status);
        log.setErrorMsg(truncate(errorMsg));
        log.setPayloadDigest(digest);
        log.setReceivedAt(LocalDateTime.now(BUSINESS_ZONE));
        syncLogMapper.insert(log);
    }

    /**
     * 按能力查询最近的同步批次，按机构隔离。
     *
     * @param capability 能力编码，可空
     * @param limit      条数
     * @return 批次日志
     */
    public List<IntegrationSyncLog> list(String capability, Integer limit) {
        int size = limit == null || limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);
        List<Long> orgIds = bizScope.readableOrgIds();
        return syncLogMapper.selectList(new LambdaQueryWrapper<IntegrationSyncLog>()
                .eq(StringUtils.hasText(capability), IntegrationSyncLog::getCapability,
                        capability == null ? null : capability.strip().toUpperCase())
                .and(w -> w.in(IntegrationSyncLog::getOrgId, orgIds).or().isNull(IntegrationSyncLog::getOrgId))
                .orderByDesc(IntegrationSyncLog::getReceivedAt)
                .orderByDesc(IntegrationSyncLog::getLogId)
                .last("LIMIT " + size));
    }

    /**
     * 每个能力每种来源最近一条同步日志。
     *
     * @return 能力编码#来源 → 日志
     */
    public Map<String, IntegrationSyncLog> latestByCapability() {
        List<IntegrationSyncLog> logs = syncLogMapper.selectLatestByCapability(bizScope.readableOrgIds());
        Map<String, IntegrationSyncLog> latest = new LinkedHashMap<>();
        for (IntegrationSyncLog log : logs) {
            latest.putIfAbsent(log.getCapability() + "#" + log.getSource(), log);
        }
        // 兼容仅按能力取用的调用方：真实推送优先于手工导入
        for (String source : List.of(SOURCE_PUSH, SOURCE_IMPORT)) {
            for (IntegrationSyncLog log : logs) {
                if (source.equals(log.getSource())) {
                    latest.putIfAbsent(log.getCapability(), log);
                }
            }
        }
        return latest;
    }

    /**
     * 取指定能力指定来源的最新日志。
     *
     * @param latest   全部最新日志
     * @param capability 能力
     * @param source   来源
     * @return 最新日志，无则 null
     */
    public static IntegrationSyncLog latestOf(Map<String, IntegrationSyncLog> latest, ExternalCapability capability,
                                              String source) {
        return latest == null ? null : latest.get(capability.name() + "#" + source);
    }

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= MAX_ERROR_TEXT ? text : text.substring(0, MAX_ERROR_TEXT);
    }
}
