package com.jtzn.emergency.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.ApiResult;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 外部平台推送签名校验。
 * <p>
 * 只拦截 {@code /open/integration/**}；请求头携带应用标识、时间戳与签名，
 * 签名为 {@code HMAC-SHA256(appSecret, app + timestamp + 请求体)}，时间戳与服务器相差超过允许值即拒绝。
 */
public class IntegrationSignFilter extends OncePerRequestFilter {

    /** 应用标识请求头 */
    public static final String HEADER_APP = "X-Integration-App";
    /** 时间戳请求头，毫秒或秒 */
    public static final String HEADER_TIMESTAMP = "X-Integration-Timestamp";
    /** 签名请求头，十六进制 */
    public static final String HEADER_SIGN = "X-Integration-Sign";
    /** 请求属性：通过校验的应用标识 */
    public static final String ATTR_APP = "integrationApp";
    /** 请求属性：报文摘要 */
    public static final String ATTR_DIGEST = "integrationDigest";

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final long SECONDS_THRESHOLD = 100_000_000_000L;
    private static final int MIN_SECRET_LENGTH = 8;

    private final IntegrationProperties properties;
    private final ObjectMapper objectMapper;
    /** 已接收请求的防重放缓存：应用+时间戳+签名 → 首次接收时间，窗口内重复提交直接拒绝 */
    private final ConcurrentHashMap<String, Long> replayCache = new ConcurrentHashMap<>();

    /**
     * 构造过滤器。
     *
     * @param properties   接入配置
     * @param objectMapper JSON 序列化
     */
    public IntegrationSignFilter(IntegrationProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) {
            return true;
        }
        String contextPath = request.getContextPath();
        if (StringUtils.hasText(contextPath) && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        return !uri.startsWith("/open/integration/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        byte[] body = request.getInputStream().readAllBytes();
        String app = request.getHeader(HEADER_APP);
        String timestamp = request.getHeader(HEADER_TIMESTAMP);
        String sign = request.getHeader(HEADER_SIGN);
        IntegrationProperties.App appConfig = properties.app(app);
        if (appConfig == null || !StringUtils.hasText(appConfig.getSecret())
                || appConfig.getSecret().length() < MIN_SECRET_LENGTH) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "接入应用未配置或密钥无效");
            return;
        }
        Long millis = parseTimestamp(timestamp);
        if (millis == null) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "缺少有效的时间戳");
            return;
        }
        long skew = Math.abs(System.currentTimeMillis() - millis);
        if (skew > properties.getSignatureSkewMinutes() * 60_000L) {
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, "请求时间戳已过期");
            return;
        }
        if (!StringUtils.hasText(sign)) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "缺少签名");
            return;
        }
        String expected = hmac(appConfig.getSecret(), app + timestamp
                + new String(body, StandardCharsets.UTF_8));
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                sign.strip().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "签名校验失败");
            return;
        }
        long now = System.currentTimeMillis();
        String replayKey = app + "|" + timestamp.strip() + "|" + sign.strip().toLowerCase(Locale.ROOT);
        purgeExpiredReplayKeys(now);
        if (replayCache.putIfAbsent(replayKey, now) != null) {
            writeError(response, HttpServletResponse.SC_CONFLICT, "重复的请求，已被拒绝");
            return;
        }
        request.setAttribute(ATTR_APP, app);
        request.setAttribute(ATTR_DIGEST, sha256(body));
        filterChain.doFilter(new CachedBodyRequest(request, body), response);
    }

    /**
     * 清理超过重放窗口的历史记录，避免缓存无限增长。
     *
     * @param now 当前毫秒时间戳
     */
    private void purgeExpiredReplayKeys(long now) {
        if (replayCache.size() < 512) {
            return;
        }
        long cutoff = now - Math.max(1, properties.getSignatureSkewMinutes()) * 60_000L * 2;
        replayCache.entrySet().removeIf(entry -> entry.getValue() < cutoff);
    }

    /**
     * 解析时间戳，兼容毫秒与秒。
     */
    private Long parseTimestamp(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        try {
            long value = Long.parseLong(text.strip());
            return value < SECONDS_THRESHOLD ? value * 1000 : value;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 计算 HMAC-SHA256 十六进制签名。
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

    /**
     * 计算报文摘要。
     */
    private String sha256(byte[] body) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
        } catch (Exception ex) {
            throw new IllegalStateException("报文摘要计算失败", ex);
        }
    }

    /**
     * 输出统一错误响应。
     */
    private void writeError(HttpServletResponse response, int httpStatus, String message) throws IOException {
        response.setStatus(httpStatus);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(),
                ApiResult.error(String.valueOf(httpStatus), message, null));
    }

    /**
     * 缓存请求体的包装器，供签名校验后继续读取 JSON。
     */
    private static class CachedBodyRequest extends HttpServletRequestWrapper {

        private final byte[] body;

        CachedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return input.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException("不支持异步读取");
                }

                @Override
                public int read() {
                    return input.read();
                }

                @Override
                public int read(byte[] bytes, int offset, int length) {
                    return input.read(bytes, offset, length);
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
