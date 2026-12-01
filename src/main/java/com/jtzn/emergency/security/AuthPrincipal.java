package com.jtzn.emergency.security;

/**
 * 当前登录主体，userId 与 orgId 均来自已签名 JWT。
 */
public record AuthPrincipal(Long userId, Long orgId, String username, boolean includeChildren) {
}
