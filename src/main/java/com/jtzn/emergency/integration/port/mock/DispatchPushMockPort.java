package com.jtzn.emergency.integration.port.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.IntegrationSignFilter;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.DispatchPushPort;
import com.jtzn.emergency.integration.service.IntegrationOutboundLogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;

/**
 * 协同指挥调度推送端口：MOCK 模式模拟留痕，LIVE 模式使用 JDK 内置 HttpClient 发起真实 HTTP POST。
 */
@Service
public class DispatchPushMockPort implements DispatchPushPort {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int MIN_TIMEOUT_MS = 1000;
    private static final int MAX_TIMEOUT_MS = 30000;
    private static final int RECEIPT_SNIPPET_LIMIT = 200;

    private final IntegrationProperties properties;
    private final IntegrationOutboundLogService outboundLogService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    /**
     * Spring 容器默认构造：使用 JDK 内置 HttpClient。
     *
     * @param properties         集成配置
     * @param outboundLogService 出站日志服务
     * @param objectMapper       JSON 序列化
     */
    @Autowired
    public DispatchPushMockPort(IntegrationProperties properties,
                                IntegrationOutboundLogService outboundLogService,
                                ObjectMapper objectMapper) {
        this(properties, outboundLogService, objectMapper,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    /**
     * 可注入 HttpClient 的构造器，供单元测试验证 HTTP 发送行为。
     *
     * @param properties         集成配置
     * @param outboundLogService 出站日志服务
     * @param objectMapper       JSON 序列化
     * @param httpClient         HTTP 客户端
     */
    public DispatchPushMockPort(IntegrationProperties properties,
                                IntegrationOutboundLogService outboundLogService,
                                ObjectMapper objectMapper,
                                HttpClient httpClient) {
        this.properties = properties;
        this.outboundLogService = outboundLogService;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    @Override
    public PortResult push(Long disposalId, Map<String, Object> payload) {
        ExternalCapability capability = ExternalCapability.DISPATCH_PUSH;
        Map<String, Object> data = payload == null ? Map.of() : payload;
        String body = serialize(data);
        int tasks = number(data.get("taskCount"));
        int nodes = number(data.get("nodeCount"));
        int staff = number(data.get("staffCount"));
        int resources = number(data.get("resourceCount"));
        String eventNo = text(data.get("eventNo"));
        String disposalNo = text(data.get("disposalNo"));
        String summary = "事件 " + eventNo + " / 方案 " + disposalNo + "：节点 " + nodes + " 个、任务 " + tasks
                + " 项、人员 " + staff + " 名、物资 " + resources + " 项";

        if (!properties.isLive(capability)) {
            String message = "模拟推送：任务 " + tasks + " 项、流程节点 " + nodes + " 个、人员 " + staff
                    + " 名、物资 " + resources + " 项；模拟推送（未向外部真实发送）";
            PortResult result = PortResult.simulated(message);
            outboundLogService.record(capability, "PLAN_DISPOSAL", disposalId, "协同指挥调度",
                    summary + "（模拟推送，未向外部真实发送）", result);
            return result;
        }

        IntegrationProperties.Endpoint endpoint = properties.endpointOf(capability);
        if (endpoint == null || !StringUtils.hasText(endpoint.getUrl())) {
            PortResult result = PortResult.failed(
                    "协同指挥调度 LIVE 推送地址未配置（emergency.integration.endpoints.DISPATCH_PUSH.url）");
            outboundLogService.record(capability, "PLAN_DISPOSAL", disposalId, "协同指挥调度", summary, result);
            return result;
        }

        PortResult result = sendHttp(endpoint, body);
        outboundLogService.record(capability, "PLAN_DISPOSAL", disposalId, "协同指挥调度", summary, result);
        return result;
    }

    /**
     * 使用 JDK HttpClient 发送完整 JSON 报文。
     *
     * @param endpoint 目标端点配置
     * @param body     UTF-8 JSON 请求体
     * @return 调用结果
     */
    private PortResult sendHttp(IntegrationProperties.Endpoint endpoint, String body) {
        try {
            int timeoutMs = Math.max(MIN_TIMEOUT_MS, Math.min(MAX_TIMEOUT_MS, endpoint.getTimeoutMs()));
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint.getUrl().strip()))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            if (StringUtils.hasText(endpoint.getAuthHeader()) && StringUtils.hasText(endpoint.getAuthValue())) {
                builder.header(endpoint.getAuthHeader().strip(), endpoint.getAuthValue().strip());
            }
            if (StringUtils.hasText(endpoint.getApp()) && StringUtils.hasText(endpoint.getSecret())) {
                String app = endpoint.getApp().strip();
                String timestamp = String.valueOf(System.currentTimeMillis());
                builder.header(IntegrationSignFilter.HEADER_APP, app);
                builder.header(IntegrationSignFilter.HEADER_TIMESTAMP, timestamp);
                builder.header(IntegrationSignFilter.HEADER_SIGN, hmac(endpoint.getSecret(), app + timestamp + body));
            }
            HttpResponse<String> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            String responseBody = response.body() == null ? "" : response.body();
            String snippet = responseBody.length() > RECEIPT_SNIPPET_LIMIT
                    ? responseBody.substring(0, RECEIPT_SNIPPET_LIMIT) : responseBody;
            if (status >= 200 && status < 300) {
                return PortResult.success("已推送至 " + endpoint.getUrl() + "（HTTP " + status + "）" + snippet);
            }
            return PortResult.failed("HTTP 推送失败：HTTP " + status
                    + (StringUtils.hasText(snippet) ? "，" + snippet : ""));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return PortResult.failed("HTTP 推送失败：请求被中断");
        } catch (Exception ex) {
            String detail = StringUtils.hasText(ex.getMessage()) ? ex.getMessage() : ex.getClass().getSimpleName();
            return PortResult.failed("HTTP 推送失败：" + detail);
        }
    }

    private String serialize(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new IllegalStateException("协同指挥调度推送报文序列化失败", ex);
        }
    }

    /**
     * 计算 HMAC-SHA256 十六进制小写签名，与入站 IntegrationSignFilter 算法完全一致。
     */
    private String hmac(String secret, String content) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("签名计算失败", ex);
        }
    }

    private int number(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
