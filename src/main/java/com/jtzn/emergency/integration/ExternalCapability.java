package com.jtzn.emergency.integration;

import com.jtzn.emergency.exception.ServiceException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;
import java.util.Locale;

/**
 * 外部能力清单，供统一接入层与外部接入状态页使用。
 * <p>
 * kind 表示本系统与该能力的交互方向；mockBehavior 表示未接入外部平台时模拟实现能提供什么：
 * SIMULATED 能给出可用于流程的模拟结果，UNAVAILABLE 只能返回“未接入/空”，NONE 没有任何实现。
 */
@Getter
@RequiredArgsConstructor
public enum ExternalCapability {

    ATTENDANCE("打卡设备接入", "物联中台", "外部推送", "考勤管理、人员与设备", Kind.INBOUND, MockBehavior.NONE, ImportFormat.CSV, true),
    VIDEO("视频监控服务", "物联中台", "调用加推送", "视频巡查、回溯附件", Kind.NONE, MockBehavior.NONE, null, false),
    WAREHOUSE_IOT("仓储物资实时库存", "物联中台", "外部推送（不低于5分钟一次）", "库存、资源总览", Kind.INBOUND, MockBehavior.NONE, ImportFormat.CSV, true),
    COMPLAINT_WORKORDER("客服投诉工单对接", "数据中台", "外部推送，结果回写", "通信受理、投诉工单", Kind.INBOUND, MockBehavior.SIMULATED, ImportFormat.CSV, true),
    ORG_DIRECTORY("组织、人员、岗位数据", "数据中台", "外部推送", "企业通讯录、考勤人员", Kind.NONE, MockBehavior.NONE, null, false),
    KNOWLEDGE_SHARE("行业知识文献共享", "数据中台", "拉取", "知识文献", Kind.OUTBOUND, MockBehavior.UNAVAILABLE, null, false),
    CROSS_PROVINCE_SHARE("跨省应急资源共享", "数据中台", "推送与拉取", "资源共享", Kind.OUTBOUND, MockBehavior.SIMULATED, null, false),
    GIS_BASEMAP("GIS空间底图数据", "数据中台", "调用", "资源一张图、事件一张图", Kind.NONE, MockBehavior.NONE, null, false),
    LOGISTICS_FINANCE("外部物流与财务系统", "数据中台", "推送", "调拨成本、处置成本", Kind.OUTBOUND, MockBehavior.SIMULATED, null, false),
    ASR_SUMMARY("语音识别与内容摘要", "AI中台", "调用", "语音记录转写、摘要", Kind.OUTBOUND, MockBehavior.SIMULATED, null, false),
    FUSION_COMM("融合通信服务", "业务中台", "订阅推送加调用", "语音记录、语音调度台", Kind.OUTBOUND, MockBehavior.SIMULATED, null, false),
    WORKFLOW("审批流程服务", "业务中台", "调用", "本系统内各审批", Kind.SELF, MockBehavior.NONE, null, false),
    SMS_EMAIL("短信、邮件发送", "业务中台", "调用", "各类提醒", Kind.OUTBOUND, MockBehavior.SIMULATED, null, false),
    E_SIGN("电子签章服务", "业务中台", "调用", "交接签字、报告确认", Kind.OUTBOUND, MockBehavior.SIMULATED, null, false),
    SSO("统一身份认证", "业务中台", "调用", "登录", Kind.SELF, MockBehavior.NONE, null, false),
    EVENT_PUSH("事件推送", "数据中台", "外部推送", "方案生成、评估、统计", Kind.INBOUND, MockBehavior.NONE, ImportFormat.EXCEL, true),
    WEATHER("气象监测与预警", "数据中台", "外部推送", "天气预警记录", Kind.NONE, MockBehavior.NONE, null, false),
    POWER_ALARM("供配电告警", "物联中台", "外部推送", "电力记录", Kind.NONE, MockBehavior.NONE, null, false),
    TRAFFIC_ACCIDENT("公安交通事故与调查报告", "数据中台", "拉取", "处置效果评估、损失评估", Kind.NONE, MockBehavior.NONE, null, false),
    TOLL_DATA("收费与通行流量", "数据中台", "拉取", "通行费损失", Kind.NONE, MockBehavior.NONE, null, false),
    DISPATCH_PUSH("协同指挥调度", "业务中台", "调用", "处置方案推送", Kind.OUTBOUND, MockBehavior.SIMULATED, null, false);

    /** 能力名称 */
    private final String capabilityName;
    /** 提供方 */
    private final String provider;
    /** 接入方式 */
    private final String accessMode;
    /** 本系统使用位置 */
    private final String usage;
    /** 交互方向 */
    private final Kind kind;
    /** 模拟实现的能力 */
    private final MockBehavior mockBehavior;
    /** 手工导入格式 */
    private final ImportFormat importFormat;
    /** 是否已实现手工导入 */
    private final boolean importSupported;

    /**
     * 按编码解析能力，编码不区分大小写。
     *
     * @param code 能力编码
     * @return 能力
     */
    public static ExternalCapability of(String code) {
        if (code == null || code.isBlank()) {
            throw new ServiceException("能力编码不能为空");
        }
        String normalized = code.strip().toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(item -> item.name().equals(normalized))
                .findFirst()
                .orElseThrow(() -> new ServiceException("未知的外部能力：" + code));
    }

    /**
     * 交互方向。
     */
    public enum Kind {
        /** 外部推送进来 */
        INBOUND,
        /** 本系统调用外部 */
        OUTBOUND,
        /** 本系统自建，不依赖外部平台 */
        SELF,
        /** 尚未提供接口 */
        NONE
    }

    /**
     * 模拟实现行为。
     */
    public enum MockBehavior {
        /** 返回可用的模拟结果 */
        SIMULATED,
        /** 只能返回未接入或空结果 */
        UNAVAILABLE,
        /** 没有任何实现 */
        NONE
    }

    /**
     * 手工导入格式。
     */
    public enum ImportFormat {
        /** CSV */
        CSV,
        /** Excel */
        EXCEL
    }
}
