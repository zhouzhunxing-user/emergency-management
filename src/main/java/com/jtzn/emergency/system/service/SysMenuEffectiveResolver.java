package com.jtzn.emergency.system.service;

import com.jtzn.emergency.system.entity.SysMenu;
import com.jtzn.emergency.system.mapper.SysRoleMenuMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 生效菜单与权限解析：统一合并机构级菜单覆盖并做有效父链过滤。
 * <p>
 * 平台超管（SYS_ADMIN）仍走平台原生查询，免受机构覆盖停用影响；
 * 非超管用户按归属机构隔离，父目录/页面被停用时其下级页面与按钮一并失效。
 */
@Component
@RequiredArgsConstructor
public class SysMenuEffectiveResolver {

    private final SysRoleMenuMapper roleMenuMapper;
    private final SysUserRoleMapper userRoleMapper;

    /**
     * 解析用户在指定归属机构下的生效菜单与按钮权限。
     *
     * @param userId 用户ID
     * @param orgId  用户归属机构ID
     * @return 生效菜单与权限
     */
    public EffectiveAccess resolve(Long userId, Long orgId) {
        if (isPlatformAdmin(userId)) {
            List<SysMenu> menus = nullSafe(roleMenuMapper.selectMenusByUserId(userId));
            List<String> permissions = nullSafe(roleMenuMapper.selectPermissionsByUserId(userId));
            return new EffectiveAccess(menus, permissions);
        }
        List<SysMenu> raw = nullSafe(roleMenuMapper.selectMenusByUserIdAndOrgId(userId, orgId));
        List<SysMenu> effectiveMenus = filterEffectiveMenus(raw);
        List<String> permissions = effectiveMenus.stream()
                .filter(menu -> "M".equals(menu.getMenuType()) || "F".equals(menu.getMenuType()))
                .map(SysMenu::getPerms)
                .filter(perms -> perms != null && !perms.isBlank())
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        return new EffectiveAccess(effectiveMenus, permissions);
    }

    /**
     * 是否平台超管（拥有启用的 SYS_ADMIN 角色）。
     *
     * @param userId 用户ID
     * @return 是否平台超管
     */
    public boolean isPlatformAdmin(Long userId) {
        List<String> roles = nullSafe(userRoleMapper.selectRoleCodesByUserId(userId));
        return roles.contains("SYS_ADMIN");
    }

    /**
     * 有效父链过滤：菜单本身及其全部祖先必须均处于启用集合中。
     *
     * @param menus 原始菜单列表
     * @return 生效菜单列表
     */
    public List<SysMenu> filterEffectiveMenus(List<SysMenu> menus) {
        if (menus == null || menus.isEmpty()) {
            return new ArrayList<>();
        }
        Map<Long, SysMenu> enabled = new LinkedHashMap<>();
        for (SysMenu menu : menus) {
            if (menu != null && menu.getMenuId() != null && Integer.valueOf(1).equals(menu.getStatus())) {
                enabled.put(menu.getMenuId(), menu);
            }
        }
        List<SysMenu> result = new ArrayList<>();
        for (SysMenu menu : menus) {
            if (menu == null || menu.getMenuId() == null || !enabled.containsKey(menu.getMenuId())) {
                continue;
            }
            if (isParentChainEnabled(menu, enabled)) {
                result.add(menu);
            }
        }
        return result;
    }

    /**
     * 判断菜单的父链是否全部存在且启用。
     */
    private boolean isParentChainEnabled(SysMenu menu, Map<Long, SysMenu> enabled) {
        Long parentId = menu.getParentId();
        Set<Long> visited = new HashSet<>();
        while (parentId != null && !Objects.equals(parentId, 0L)) {
            if (!visited.add(parentId)) {
                return false;
            }
            SysMenu parent = enabled.get(parentId);
            if (parent == null) {
                return false;
            }
            parentId = parent.getParentId();
        }
        return true;
    }

    private static <T> List<T> nullSafe(List<T> list) {
        return list == null ? new ArrayList<>() : list;
    }

    /**
     * 生效菜单与权限集合。
     *
     * @param menus       生效菜单
     * @param permissions 生效权限码
     */
    public record EffectiveAccess(List<SysMenu> menus, List<String> permissions) {
    }
}
