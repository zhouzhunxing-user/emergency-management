package com.jtzn.emergency.security;

import com.jtzn.emergency.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Locale;

/**
 * 登录失败锁定：按账号统计连续失败次数，达到阈值后锁定一段时间。
 * <p>
 * 计数存放在 Redis，多实例共享；Redis 不可用时放行登录（宁可用可用性换安全降级，
 * 也不因缓存故障把全体用户挡在门外），并记录告警。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LoginAttemptGuard {

    /** 失败计数键前缀 */
    private static final String KEY_PREFIX = "emg:login:fail:";

    /** Redis 异常后暂停计数的时长 */
    private static final long RETRY_BACKOFF_MILLIS = 30_000L;

    private final StringRedisTemplate redisTemplate;

    @Value("${emergency.auth.login-max-fail:5}")
    private int maxFail;

    @Value("${emergency.auth.login-lock-minutes:15}")
    private int lockMinutes;

    /** 缓存重试时间点，Redis 异常后短暂跳过 */
    private volatile long retryAt;

    /**
     * 校验账号是否已被锁定，已锁定直接抛出业务异常。
     *
     * @param username 登录账号
     */
    public void assertNotLocked(String username) {
        if (!available(username)) {
            return;
        }
        try {
            String value = redisTemplate.opsForValue().get(key(username));
            if (value != null && Long.parseLong(value) >= maxFail) {
                throw new ServiceException(lockMessage(), 401);
            }
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            markUnavailable(ex);
        }
    }

    /**
     * 记录一次登录失败。
     *
     * @param username 登录账号
     * @return true 表示本次失败后账号进入锁定状态
     */
    public boolean recordFailure(String username) {
        if (!available(username)) {
            return false;
        }
        try {
            Long count = redisTemplate.opsForValue().increment(key(username));
            if (count != null) {
                // 每次失败都刷新过期时间：既避免首次 INCR 后 EXPIRE 失败导致永久锁，也保证触发锁定时完整锁定配置时长
                redisTemplate.expire(key(username), Duration.ofMinutes(Math.max(1, lockMinutes)));
            }
            return count != null && count >= maxFail;
        } catch (Exception ex) {
            markUnavailable(ex);
            return false;
        }
    }

    /**
     * 登录成功后清除失败计数。
     *
     * @param username 登录账号
     */
    public void clear(String username) {
        if (!available(username)) {
            return;
        }
        try {
            redisTemplate.delete(key(username));
        } catch (Exception ex) {
            markUnavailable(ex);
        }
    }

    /**
     * 账号锁定提示文案。
     *
     * @return 提示语
     */
    public String lockMessage() {
        return "密码错误次数过多，账号已锁定，请 " + Math.max(1, lockMinutes) + " 分钟后重试";
    }

    /**
     * 失败计数键，账号统一去空白并转小写。
     *
     * @param username 登录账号
     * @return Redis 键
     */
    private String key(String username) {
        return KEY_PREFIX + username.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 账号有效且 Redis 可访问时才计数。
     *
     * @param username 登录账号
     * @return 是否可以访问计数
     */
    private boolean available(String username) {
        return StringUtils.hasText(username) && System.currentTimeMillis() >= retryAt;
    }

    /**
     * 标记 Redis 暂不可用并记录一次告警。
     *
     * @param ex 异常
     */
    private void markUnavailable(Exception ex) {
        retryAt = System.currentTimeMillis() + RETRY_BACKOFF_MILLIS;
        log.warn("Redis 登录失败计数不可用，暂时放行登录：{}", ex.getMessage());
    }
}
