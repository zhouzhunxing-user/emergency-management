package com.jtzn.emergency.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * JWT 身份过滤器。令牌只提供用户与当前机构，状态、角色和权限经 Redis 缓存加载，
 * 缓存未命中时回源数据库；角色、菜单、用户或机构变更会立即失效缓存。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;
    private final com.jtzn.emergency.system.mapper.SysAuthMapper authMapper;
    private final com.jtzn.emergency.system.mapper.SysUserRoleMapper userRoleMapper;
    private final com.jtzn.emergency.system.service.SysMenuEffectiveResolver menuEffectiveResolver;
    private final AuthAccessCacheService accessCache;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = resolveToken(request);
        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                Claims claims = jwtUtil.parseToken(token);
                Long userId = claims.get("userId", Long.class);
                Long orgId = claims.get("orgId", Long.class);
                boolean includeChildren = Boolean.TRUE.equals(claims.get("includeChildren", Boolean.class));
                if (userId != null && orgId != null) {
                    AuthAccessCacheService.VersionedSnapshot cached = accessCache.read(userId, orgId);
                    AuthAccessCacheService.Snapshot snapshot = cached.snapshot();
                    if (snapshot == null) {
                        var user = authMapper.selectActiveUserForRequest(userId, orgId);
                        if (user != null) {
                            List<String> roles = userRoleMapper.selectRoleCodesByUserId(userId);
                            var access = menuEffectiveResolver.resolve(userId, user.getOrgId());
                            snapshot = new AuthAccessCacheService.Snapshot(user.getUsername(), roles,
                                    access.permissions());
                            // 必须用读取时的固定版本号回填，避免权限版本已递增时把旧权限写进新版本
                            accessCache.put(cached.version(), userId, orgId, snapshot);
                        }
                    }
                    if (snapshot != null) {
                        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                        if (snapshot.roles() != null) {
                            snapshot.roles().stream()
                                    .map(code -> "ROLE_" + code)
                                    .distinct()
                                    .map(SimpleGrantedAuthority::new)
                                    .forEach(authorities::add);
                        }
                        if (snapshot.permissions() != null) {
                            snapshot.permissions().stream()
                                    .distinct()
                                    .map(SimpleGrantedAuthority::new)
                                    .forEach(authorities::add);
                        }
                        AuthPrincipal principal = new AuthPrincipal(userId, orgId, snapshot.username(), includeChildren);
                        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                                principal, null, authorities);
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    }
                }
            } catch (JwtException | IllegalArgumentException ex) {
                log.debug("JWT 解析失败：{}", ex.getMessage());
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }

    /**
     * 读取 Bearer 令牌：容忍请求头首尾空白与 Bearer 后的多余空格。
     */
    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null) {
            return null;
        }
        String trimmedHeader = header.trim();
        if (trimmedHeader.startsWith(BEARER_PREFIX) && trimmedHeader.length() > BEARER_PREFIX.length()) {
            String token = trimmedHeader.substring(BEARER_PREFIX.length()).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }
}
