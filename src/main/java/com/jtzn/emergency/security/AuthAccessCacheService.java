package com.jtzn.emergency.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * 登录用户权限上下文缓存：把每请求都要查的用户状态、角色与权限码缓存到 Redis。
 * <p>
 * 缓存键带全局版本号，角色、菜单、用户、机构等权限来源发生变更时统一递增版本，
 * 旧键自然过期，保证权限变更后下一次请求即按新权限判定。
 * Redis 不可用时自动回退数据库查询，并短暂跳过缓存尝试，避免每个请求都等待连接超时。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthAccessCacheService {

    /** 全局权限版本号，任何权限来源变更时递增 */
    private static final String VERSION_KEY = "emg:auth:access:version";

    /** 权限快照键前缀：emg:auth:access:{version}:{userId}:{orgId} */
    private static final String CACHE_PREFIX = "emg:auth:access:";

    /** Redis 异常后暂停缓存的时长，避免连接故障时每个请求都超时 */
    private static final long RETRY_BACKOFF_MILLIS = 30_000L;

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${emergency.auth.cache-ttl-seconds:300}")
    private long ttlSeconds;

    /** 缓存重试时间点，Redis 异常后短暂跳过 */
    private volatile long retryAt;

    /**
     * 读取权限快照，同时返回本次读取使用的版本号，供回源写入时复用。
     * <p>
     * 读与写必须使用同一个版本号：若回源期间权限版本已递增，写入旧版本号不会污染新版本缓存。
     *
     * @param userId 用户ID
     * @param orgId  令牌当前机构ID
     * @return 版本号与快照；Redis 不可用时版本号与快照均为 null
     */
    public VersionedSnapshot read(Long userId, Long orgId) {
        if (!available()) {
            return new VersionedSnapshot(null, null);
        }
        try {
            String version = currentVersion();
            String json = redisTemplate.opsForValue().get(key(version, userId, orgId));
            Snapshot snapshot = json == null ? null : objectMapper.readValue(json, Snapshot.class);
            return new VersionedSnapshot(version, snapshot);
        } catch (Exception ex) {
            markUnavailable(ex);
            return new VersionedSnapshot(null, null);
        }
    }

    /**
     * 按读取时的固定版本号写入权限快照。
     *
     * @param version  读取缓存时取得的版本号
     * @param userId   用户ID
     * @param orgId    令牌当前机构ID
     * @param snapshot 快照
     */
    public void put(String version, Long userId, Long orgId, Snapshot snapshot) {
        if (!available() || snapshot == null || version == null) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key(version, userId, orgId),
                    objectMapper.writeValueAsString(snapshot), Duration.ofSeconds(Math.max(30, ttlSeconds)));
        } catch (Exception ex) {
            markUnavailable(ex);
        }
    }

    /**
     * 全量失效：递增全局版本号，使所有已缓存的权限快照立即失效。
     * <p>
     * 失效不允许被读退避窗口跳过：即使刚发生过 Redis 异常，也要立即尝试递增版本号，
     * 否则在此期间提交的权限变更会一直使用旧缓存直到 TTL 到期。
     */
    public void evictAll() {
        try {
            redisTemplate.opsForValue().increment(VERSION_KEY);
        } catch (Exception ex) {
            log.warn("权限缓存版本递增失败，依赖缓存有效期兜底：{}", ex.getMessage());
        }
    }

    /**
     * 当前全局版本号，未初始化时视为 0。
     *
     * @return 版本号
     */
    private String currentVersion() {
        String version = redisTemplate.opsForValue().get(VERSION_KEY);
        return version == null ? "0" : version;
    }

    /**
     * 权限快照缓存键。
     *
     * @param version 版本号
     * @param userId  用户ID
     * @param orgId   当前机构ID
     * @return 缓存键
     */
    private String key(String version, Long userId, Long orgId) {
        return CACHE_PREFIX + version + ":" + userId + ":" + orgId;
    }

    /**
     * Redis 是否可用。
     *
     * @return true 表示可以尝试访问缓存
     */
    private boolean available() {
        return System.currentTimeMillis() >= retryAt;
    }

    /**
     * 标记 Redis 暂不可用并记录一次告警。
     *
     * @param ex 异常
     */
    private void markUnavailable(Exception ex) {
        retryAt = System.currentTimeMillis() + RETRY_BACKOFF_MILLIS;
        log.warn("Redis 权限缓存不可用，暂时回退数据库查询：{}", ex.getMessage());
    }

    /**
     * 权限快照。
     *
     * @param username    登录账号
     * @param roles       角色编码
     * @param permissions 权限码
     */
    public record Snapshot(String username, List<String> roles, List<String> permissions) {
    }

    /**
     * 带版本号的读取结果。
     *
     * @param version  读取时使用的缓存版本号
     * @param snapshot 权限快照，未命中时为 null
     */
    public record VersionedSnapshot(String version, Snapshot snapshot) {
    }
}
