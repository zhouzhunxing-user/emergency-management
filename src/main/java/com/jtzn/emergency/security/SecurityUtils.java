package com.jtzn.emergency.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

/**
 * Spring Security 上下文工具。
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    /**
     * 获取当前登录主体。
     *
     * @return 当前登录主体
     */
    public static Optional<AuthPrincipal> getCurrentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AuthPrincipal principal)) {
            return Optional.empty();
        }
        return Optional.of(principal);
    }

    /**
     * 获取当前用户ID。
     *
     * @return 当前用户ID
     */
    public static Optional<Long> getCurrentUserId() {
        return getCurrentPrincipal().map(AuthPrincipal::userId);
    }

    /**
     * 获取当前机构ID。
     *
     * @return 当前机构ID
     */
    public static Optional<Long> getCurrentOrgId() {
        return getCurrentPrincipal().map(AuthPrincipal::orgId);
    }

    /**
     * 获取当前是否包含下级机构。
     *
     * @return 是否包含下级
     */
    public static Optional<Boolean> getCurrentIncludeChildren() {
        return getCurrentPrincipal().map(AuthPrincipal::includeChildren);
    }

    /**
     * 获取当前权限标识。
     *
     * @return 权限标识列表
     */
    public static List<String> getCurrentAuthorities() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return List.of();
        }
        return authentication.getAuthorities().stream()
                .map(grantedAuthority -> grantedAuthority.getAuthority())
                .toList();
    }
}
