package com.jtzn.emergency.integration.service;

import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.entity.IntegrationOutboundLog;
import com.jtzn.emergency.integration.entity.IntegrationSyncLog;
import com.jtzn.emergency.integration.pojo.IntegrationCapabilityVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 外部接入状态：按能力给出与配置、日志一致的真实状态，不把模拟显示成已接入。
 */
@Service
@RequiredArgsConstructor
public class IntegrationStatusService {

    /** 已接入 */
    public static final String STATUS_LIVE = "LIVE";
    /** 模拟 */
    public static final String STATUS_MOCK = "MOCK";
    /** 仅手工导入，未接入外部自动推送 */
    public static final String STATUS_MANUAL_IMPORT = "MANUAL_IMPORT";
    /** 未接入 */
    public static final String STATUS_NOT_CONNECTED = "NOT_CONNECTED";

    private final IntegrationProperties properties;
    private final IntegrationSyncLogService syncLogService;
    private final IntegrationOutboundLogService outboundLogService;

    @Value("${emergency.duty.demo-enabled:false}")
    private boolean demoEnabled;

    /**
     * 全部外部能力的状态。
     *
     * @return 能力状态列表
     */
    public List<IntegrationCapabilityVO> status() {
        Map<String, IntegrationSyncLog> syncLogs = syncLogService.latestByCapability();
        Map<String, IntegrationOutboundLog> outboundLogs = outboundLogService.latestByCapability();
        List<IntegrationCapabilityVO> rows = new ArrayList<>();
        for (ExternalCapability capability : ExternalCapability.values()) {
            IntegrationCapabilityVO vo = base(capability);
            switch (capability.getKind()) {
                case SELF -> fillSelf(vo);
                case INBOUND -> fillInbound(vo, capability,
                        IntegrationSyncLogService.latestOf(syncLogs, capability, IntegrationSyncLogService.SOURCE_PUSH),
                        IntegrationSyncLogService.latestOf(syncLogs, capability, IntegrationSyncLogService.SOURCE_IMPORT),
                        IntegrationSyncLogService.latestOf(syncLogs, capability, IntegrationSyncLogService.SOURCE_SIMULATED));
                case OUTBOUND -> fillOutbound(vo, capability, outboundLogs.get(capability.name()));
                default -> fillNotConnected(vo, capability);
            }
            rows.add(vo);
        }
        return rows;
    }

    private IntegrationCapabilityVO base(ExternalCapability capability) {
        IntegrationCapabilityVO vo = new IntegrationCapabilityVO();
        vo.setCapability(capability.name());
        vo.setName(capability.getCapabilityName());
        vo.setProvider(capability.getProvider());
        vo.setAccessMode(capability.getAccessMode());
        vo.setUsage(capability.getUsage());
        vo.setKind(capability.getKind().name());
        vo.setImportable(capability.isImportSupported());
        vo.setImportFormat(capability.getImportFormat() == null ? null : capability.getImportFormat().name());
        vo.setDemoEnabled(capability == ExternalCapability.ATTENDANCE && demoEnabled);
        return vo;
    }

    private void fillSelf(IntegrationCapabilityVO vo) {
        vo.setMode("SELF");
        vo.setStatus(STATUS_LIVE);
        vo.setStatusText("已接入");
        vo.setNote("本系统自建，不依赖外部平台");
    }

    /**
     * 入站能力状态：真实推送与手工导入严格分离，手工导入不得显示为「已接入」。
     *
     * @param vo         状态行
     * @param capability 能力
     * @param pushLog    最新一条外部推送日志
     * @param importLog  最新一条手工导入日志
     */
    private void fillInbound(IntegrationCapabilityVO vo, ExternalCapability capability,
                             IntegrationSyncLog pushLog, IntegrationSyncLog importLog,
                             IntegrationSyncLog simulatedLog) {
        vo.setMode("PUSH");
        boolean pushOk = pushLog != null && !"FAILED".equals(pushLog.getStatus());
        if (pushOk) {
            vo.setLastSyncTime(pushLog.getReceivedAt());
            vo.setLastResult(pushLog.getStatus());
            vo.setLastMessage(pushLog.getErrorMsg());
            vo.setStatus(STATUS_LIVE);
            vo.setStatusText("已接入");
            return;
        }
        boolean simulatedOk = simulatedLog != null && !"FAILED".equals(simulatedLog.getStatus());
        if (simulatedOk) {
            // 只有系统内模拟演练记录，绝不能显示为已接入
            vo.setLastSyncTime(simulatedLog.getReceivedAt());
            vo.setLastResult(simulatedLog.getStatus());
            vo.setLastMessage(simulatedLog.getErrorMsg());
            vo.setStatus(STATUS_MOCK);
            vo.setStatusText("模拟");
            vo.setNote("当前为系统内模拟演练数据，尚未接入外部自动推送");
            return;
        }
        boolean importOk = importLog != null && !"FAILED".equals(importLog.getStatus());
        if (importOk) {
            vo.setLastSyncTime(importLog.getReceivedAt());
            vo.setLastResult(importLog.getStatus());
            vo.setLastMessage(importLog.getErrorMsg());
            vo.setStatus(STATUS_MANUAL_IMPORT);
            vo.setStatusText("手工导入");
            vo.setNote("当前通过手工导表录入，尚未接入外部自动推送");
            return;
        }
        if (pushLog != null) {
            vo.setLastSyncTime(pushLog.getReceivedAt());
            vo.setLastResult(pushLog.getStatus());
            vo.setLastMessage(pushLog.getErrorMsg());
            vo.setStatus(STATUS_NOT_CONNECTED);
            vo.setStatusText("未接入");
            vo.setNote("最近一次推送全部失败");
            return;
        }
        if (importLog != null) {
            vo.setLastSyncTime(importLog.getReceivedAt());
            vo.setLastResult(importLog.getStatus());
            vo.setLastMessage(importLog.getErrorMsg());
        }
        if (capability.getMockBehavior() == ExternalCapability.MockBehavior.SIMULATED) {
            // 已具备模拟实现：可演练但绝不算已接入
            vo.setStatus(STATUS_MOCK);
            vo.setStatusText("模拟");
            vo.setNote("尚未收到外部真实推送，可通过模拟接收演练，推送地址 /open/integration/"
                    + capability.name() + "/push");
            return;
        }
        vo.setStatus(STATUS_NOT_CONNECTED);
        vo.setStatusText("未接入");
        vo.setNote("尚未收到外部推送，推送地址 /open/integration/" + capability.name() + "/push");
    }

    private void fillOutbound(IntegrationCapabilityVO vo, ExternalCapability capability, IntegrationOutboundLog log) {
        vo.setMode(properties.modeOf(capability));
        if (log != null) {
            vo.setLastSyncTime(log.getCreatedAt());
            vo.setLastResult(log.getResult());
            vo.setLastMessage(log.getErrorMsg() == null ? log.getContent() : log.getErrorMsg());
        }
        if (capability.getMockBehavior() == ExternalCapability.MockBehavior.UNAVAILABLE) {
            vo.setStatus(STATUS_NOT_CONNECTED);
            vo.setStatusText("未接入");
            vo.setNote("接口已预留，外部平台尚未提供接口文档");
            return;
        }
        if (IntegrationProperties.MODE_MOCK.equals(vo.getMode())) {
            vo.setStatus(STATUS_MOCK);
            vo.setStatusText("模拟");
            vo.setNote("调用由模拟实现记录，未真正送达外部系统");
            return;
        }
        boolean live = log != null && "SUCCESS".equals(log.getResult());
        vo.setStatus(live ? STATUS_LIVE : STATUS_NOT_CONNECTED);
        vo.setStatusText(live ? "已接入" : "未接入");
        vo.setNote(live ? null : "已配置为 LIVE，但真实实现尚未完成或最近一次调用未成功");
    }

    private void fillNotConnected(IntegrationCapabilityVO vo, ExternalCapability capability) {
        vo.setMode("—");
        vo.setStatus(STATUS_NOT_CONNECTED);
        vo.setStatusText("未接入");
        vo.setNote("外部平台尚未提供接口");
    }
}
