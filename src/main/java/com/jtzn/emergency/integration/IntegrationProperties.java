package com.jtzn.emergency.integration;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 外部能力接入配置。
 * <p>
 * {@code emergency.integration.apps} 配置可推送数据的接入应用与密钥；
 * {@code emergency.integration.modes} 配置出站能力的模式，取值 MOCK 或 LIVE，默认 MOCK。
 * LIVE 表示对接真实外部系统，未提供实现的能力在 LIVE 模式下调用会直接报“尚未接入”。
 */
@Data
@Component
@ConfigurationProperties(prefix = "emergency.integration")
public class IntegrationProperties {

    /** 模式：模拟 */
    public static final String MODE_MOCK = "MOCK";
    /** 模式：已接入真实系统 */
    public static final String MODE_LIVE = "LIVE";

    /** 入站应用：应用标识 → 密钥与授权能力 */
    private Map<String, App> apps = new LinkedHashMap<>();

    /** 出站能力模式：能力编码 → MOCK/LIVE */
    private Map<String, String> modes = new LinkedHashMap<>();

    /** 出站能力 HTTP 端点：能力编码 → 目标地址与鉴权/签名配置 */
    private Map<String, Endpoint> endpoints = new LinkedHashMap<>();

    /** 推送时间戳允许偏差（分钟） */
    private int signatureSkewMinutes = 5;

    /**
     * 读取接入应用。
     *
     * @param appName 应用标识
     * @return 应用配置，未配置时为 null
     */
    public App app(String appName) {
        return appName == null ? null : apps.get(appName);
    }

    /**
     * 能力模式。
     *
     * @param capability 能力
     * @return MOCK 或 LIVE
     */
    public String modeOf(ExternalCapability capability) {
        String mode = modes.get(capability.name());
        if (mode == null) {
            mode = modes.get(capability.name().toLowerCase(Locale.ROOT));
        }
        return mode == null ? MODE_MOCK : mode.strip().toUpperCase(Locale.ROOT);
    }

    /**
     * 读取出站能力端点配置，兼容大写与小写键名。
     *
     * @param capability 能力
     * @return 端点配置，未配置时为 null
     */
    public Endpoint endpointOf(ExternalCapability capability) {
        Endpoint endpoint = endpoints.get(capability.name());
        if (endpoint == null) {
            endpoint = endpoints.get(capability.name().toLowerCase(Locale.ROOT));
        }
        return endpoint;
    }

    /**
     * 是否为真实接入模式。
     *
     * @param capability 能力
     * @return 是否 LIVE
     */
    public boolean isLive(ExternalCapability capability) {
        return MODE_LIVE.equals(modeOf(capability));
    }

    /**
     * 入站应用配置。
     */
    @Data
    public static class App {

        /** 签名密钥 */
        private String secret;

        /** 推送数据归属机构；为空时由报文中的 orgId 指定 */
        private Long orgId;

        /** 允许推送的能力编码；为空表示不限 */
        private List<String> capabilities = new ArrayList<>();
    }

    /**
     * 出站能力 HTTP 端点配置。
     */
    @Data
    public static class Endpoint {

        /** 目标 HTTP POST 地址 */
        private String url;

        /** 超时毫秒，运行时收敛在 1000..30000 */
        private int timeoutMs = 5000;

        /** 可选：出站签名应用标识，非空且 secret 非空时附加 X-Integration-* 签名头 */
        private String app;

        /** 可选：出站签名密钥 */
        private String secret;

        /** 可选：鉴权请求头名称，如 Authorization */
        private String authHeader;

        /** 可选：鉴权请求头值，如 Bearer xxx */
        private String authValue;
    }
}
