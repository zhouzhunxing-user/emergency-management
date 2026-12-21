package com.jtzn.emergency.integration;

import cn.hutool.crypto.digest.DigestUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 外部推送防重放：按「应用 + 时间戳 + 签名」指纹做一次性占位。
 * <p>
 * 正常走 Redis {@code SET NX EX}，多实例共享且重启不丢；Redis 不可用时降级为进程内去重，
 * 保证外部接入不至于因缓存故障整体不可用（降级期间多实例之间不再共享窗口）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IntegrationReplayGuard {

    /** 防重放键前缀 */
    private static final String KEY_PREFIX = "emg:integration:replay:";

    /** Redis 异常后暂停使用 Redis 的时长 */
    private static final long RETRY_BACKOFF_MILLIS = 30_000L;

    private final StringRedisTemplate redisTemplate;

    /** 降级用进程内缓存：指纹 → 首次接收时间 */
    private final ConcurrentHashMap<String, Long> fallbackCache = new ConcurrentHashMap<>();

    /** Redis 重试时间点 */
    private volatile long retryAt;

    /**
     * 记录一次请求指纹。
     *
     * @param app           应用标识
     * @param timestamp     请求时间戳
     * @param sign          签名
     * @param windowMinutes 签名有效期，缓存窗口取其两倍
     * @return true 表示首次出现，false 表示窗口内重复请求
     */
    public boolean markIfAbsent(String app, String timestamp, String sign, int windowMinutes) {
        String fingerprint = DigestUtil.sha256Hex(app + "|" + timestamp + "|" + sign);
        long now = System.currentTimeMillis();
        if (now >= retryAt) {
            try {
                Boolean first = redisTemplate.opsForValue().setIfAbsent(KEY_PREFIX + fingerprint, "1",
                        Duration.ofMinutes(Math.max(2, windowMinutes * 2L)));
                return Boolean.TRUE.equals(first);
            } catch (Exception ex) {
                retryAt = now + RETRY_BACKOFF_MILLIS;
                log.warn("Redis 防重放不可用，降级为进程内校验：{}", ex.getMessage());
            }
        }
        return markLocal(fingerprint, now, windowMinutes);
    }

    /**
     * 进程内占位，Redis 降级时使用。
     *
     * @param fingerprint   指纹
     * @param now           当前时间
     * @param windowMinutes 签名有效期
     * @return true 表示首次出现
     */
    private boolean markLocal(String fingerprint, long now, int windowMinutes) {
        purgeLocal(now, windowMinutes);
        return fallbackCache.putIfAbsent(fingerprint, now) == null;
    }

    /**
     * 清理进程内过期指纹，避免降级期间无限增长。
     *
     * @param now           当前时间
     * @param windowMinutes 签名有效期
     */
    private void purgeLocal(long now, int windowMinutes) {
        if (fallbackCache.size() < 512) {
            return;
        }
        long cutoff = now - Math.max(1, windowMinutes) * 60_000L * 2;
        fallbackCache.entrySet().removeIf(entry -> entry.getValue() < cutoff);
    }
}
