package com.jtzn.emergency.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 权限缓存失效切面：被 {@link AuthCacheEvict} 标注的方法成功返回后统一失效权限快照。
 * <p>
 * 用注解而不是在各服务里复制失效代码，避免遗漏导致权限变更后仍按旧权限判定。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AuthCacheEvictAspect {

    private final AuthAccessCacheService cacheService;

    /**
     * 权限来源变更成功后失效全部权限快照；事务场景下等提交完成后再失效，避免并发读到未提交数据。
     */
    @AfterReturning("@annotation(com.jtzn.emergency.security.AuthCacheEvict)")
    public void evict() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cacheService.evictAll();
                }
            });
            return;
        }
        cacheService.evictAll();
    }
}
