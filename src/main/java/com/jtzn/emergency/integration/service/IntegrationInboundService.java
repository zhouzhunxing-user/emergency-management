package com.jtzn.emergency.integration.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.inbound.InboundContext;
import com.jtzn.emergency.integration.inbound.InboundHandler;
import com.jtzn.emergency.integration.pojo.IngestResult;
import com.jtzn.emergency.integration.pojo.IntegrationPushResultVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 入站推送分发：校验应用权限与归属机构，调用能力处理器并写同步日志。
 */
@Slf4j
@Service
public class IntegrationInboundService {

    private static final DateTimeFormatter BATCH_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    /** 业务时区：北京时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final Map<ExternalCapability, InboundHandler<?>> handlers = new EnumMap<>(ExternalCapability.class);
    private final IntegrationSyncLogService syncLogService;
    private final IntegrationProperties properties;

    /**
     * 构造分发器。
     *
     * @param handlerList 各业务包提供的入站处理器
     * @param syncLogService 同步日志服务
     * @param properties 接入配置
     */
    public IntegrationInboundService(List<InboundHandler<?>> handlerList,
                                     IntegrationSyncLogService syncLogService,
                                     IntegrationProperties properties) {
        this.syncLogService = syncLogService;
        this.properties = properties;
        for (InboundHandler<?> handler : handlerList) {
            handlers.put(handler.capability(), handler);
        }
    }

    /**
     * 处理一次外部推送。
     *
     * @param capabilityCode 能力编码
     * @param appName        接入应用
     * @param payload        报文
     * @param digest         报文摘要
     * @return 处理结果
     */
    public IntegrationPushResultVO push(String capabilityCode, String appName, JsonNode payload, String digest) {
        ExternalCapability capability = ExternalCapability.of(capabilityCode);
        InboundHandler<?> handler = handlers.get(capability);
        if (handler == null) {
            throw new ServiceException("能力「" + capability.getCapabilityName() + "」暂不支持外部推送");
        }
        IntegrationProperties.App app = properties.app(appName);
        if (app != null && !app.getCapabilities().isEmpty()
                && app.getCapabilities().stream().noneMatch(item -> capability.name().equalsIgnoreCase(item))) {
            throw new AccessDeniedException("接入应用无权推送能力「" + capability.getCapabilityName() + "」");
        }
        Long orgId = resolveOrg(app, payload);
        String batchNo = resolveBatchNo(capability, payload);
        List<?> records;
        try {
            records = handler.parse(payload);
        } catch (ServiceException ex) {
            syncLogService.record(capability, batchNo, 0, 0, 0, "FAILED", ex.getMessage(), digest,
                    orgId, IntegrationSyncLogService.SOURCE_PUSH);
            throw ex;
        }
        if (records.isEmpty()) {
            syncLogService.record(capability, batchNo, 0, 0, 0, "FAILED", "推送记录不能为空", digest,
                    orgId, IntegrationSyncLogService.SOURCE_PUSH);
            throw new ServiceException("推送记录不能为空");
        }
        IngestResult result = handle(handler, records, new InboundContext(orgId, batchNo, InboundContext.SOURCE_PUSH));
        syncLogService.record(capability, batchNo, result.getTotal(), result.getSuccess(), result.getFailed(),
                result.status(), result.errorMessage(), digest, orgId, IntegrationSyncLogService.SOURCE_PUSH);
        log.info("外部推送完成：capability={}，app={}，batchNo={}，total={}，success={}，failed={}",
                capability.name(), appName, batchNo, result.getTotal(), result.getSuccess(), result.getFailed());
        IntegrationPushResultVO vo = new IntegrationPushResultVO();
        vo.setBatchNo(batchNo);
        vo.setTotal(result.getTotal());
        vo.setSuccess(result.getSuccess());
        vo.setFailed(result.getFailed());
        String message = result.errorMessage();
        vo.setMessage(message == null ? "全部成功" : message);
        return vo;
    }

    /**
     * 泛型擦除下调用具体处理器。
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private IngestResult handle(InboundHandler handler, List<?> records, InboundContext context) {
        try {
            return handler.handle((List) records, context);
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("外部推送处理失败", ex);
            throw new ServiceException("推送处理失败：" + ex.getMessage());
        }
    }

    /**
     * 确定数据归属机构：应用固定机构优先，其次报文 orgId。
     */
    private Long resolveOrg(IntegrationProperties.App app, JsonNode payload) {
        Long payloadOrg = payload != null && payload.hasNonNull("orgId") ? payload.get("orgId").asLong() : null;
        Long appOrg = app == null ? null : app.getOrgId();
        if (appOrg != null && payloadOrg != null && !appOrg.equals(payloadOrg)) {
            throw new ServiceException("推送机构与接入配置不一致");
        }
        Long orgId = appOrg != null ? appOrg : payloadOrg;
        if (orgId == null) {
            throw new ServiceException("未指定数据归属机构，请在接入应用中配置 org-id 或在报文中传 orgId");
        }
        return orgId;
    }

    /**
     * 读取报文批次号，缺失时按能力与时间生成。
     */
    private String resolveBatchNo(ExternalCapability capability, JsonNode payload) {
        String batchNo = payload == null ? null : payload.path("batchNo").asText(null);
        if (StringUtils.hasText(batchNo)) {
            return batchNo.strip();
        }
        return "INT-" + capability.name() + "-" + LocalDateTime.now(BUSINESS_ZONE).format(BATCH_TIME);
    }
}
