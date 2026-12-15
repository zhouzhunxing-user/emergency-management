package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysMenu;
import com.jtzn.emergency.system.entity.SysRoleMenu;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 角色菜单关联 Mapper。
 */
@Mapper
public interface SysRoleMenuMapper extends BaseMapper<SysRoleMenu> {

    /** 删除角色全部菜单 */
    @Delete("DELETE FROM sys_role_menu WHERE role_id = #{roleId}")
    int deleteByRoleId(@Param("roleId") Long roleId);

    /** 查询角色菜单ID */
    @Select("SELECT menu_id FROM sys_role_menu WHERE role_id = #{roleId} ORDER BY menu_id")
    List<Long> selectMenuIdsByRoleId(@Param("roleId") Long roleId);

    /** 查询用户通过启用角色实际获授的菜单ID（用于越权分配拦截） */
    @Select("SELECT DISTINCT rm.menu_id FROM sys_user_role ur " +
            "JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 AND r.status = 1 " +
            "JOIN sys_role_menu rm ON rm.role_id = ur.role_id " +
            "WHERE ur.user_id = #{userId} ORDER BY rm.menu_id")
    List<Long> selectGrantedMenuIdsByUserId(@Param("userId") Long userId);

    /** 查询用户授权菜单，并始终附带无权限要求的顶级业务模块目录。 */
    @Select("SELECT * FROM (" +
            "SELECT DISTINCT m.* FROM sys_user_role ur " +
            "JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 AND r.status = 1 " +
            "JOIN sys_role_menu rm ON rm.role_id = ur.role_id " +
            "JOIN sys_menu m ON m.menu_id = rm.menu_id AND m.deleted = 0 " +
            "WHERE ur.user_id = #{userId} AND m.status = 1 " +
            "UNION " +
            "SELECT m.* FROM sys_menu m " +
            "WHERE m.parent_id = 0 AND m.menu_type = 'D' AND (m.perms IS NULL OR m.perms = '') " +
            "AND m.status = 1 AND m.visible = 1 AND m.deleted = 0" +
            ") t ORDER BY t.parent_id, t.sort_order, t.menu_id")
    List<SysMenu> selectMenusByUserId(@Param("userId") Long userId);

    /** 按用户归属机构合并机构级菜单覆盖配置后查询授权菜单（仅保留启用状态）。 */
    @Select("SELECT * FROM (" +
            "SELECT DISTINCT m.menu_id, m.parent_id, COALESCE(o.sort_order, m.sort_order) AS sort_order, " +
            "COALESCE(o.menu_name, m.menu_name) AS menu_name, m.menu_type, m.route, m.component, m.perms, " +
            "COALESCE(o.icon, m.icon) AS icon, COALESCE(o.visible, m.visible) AS visible, " +
            "COALESCE(o.status, m.status) AS status, m.is_cache, m.create_by, m.create_time, " +
            "m.update_by, m.update_time, m.deleted " +
            "FROM sys_user_role ur " +
            "JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 AND r.status = 1 " +
            "JOIN sys_role_menu rm ON rm.role_id = ur.role_id " +
            "JOIN sys_menu m ON m.menu_id = rm.menu_id AND m.deleted = 0 " +
            "LEFT JOIN sys_org_menu_override o ON o.menu_id = m.menu_id AND o.org_id = #{orgId} " +
            "WHERE ur.user_id = #{userId} AND COALESCE(o.status, m.status) = 1 " +
            "UNION " +
            "SELECT m.menu_id, m.parent_id, COALESCE(o.sort_order, m.sort_order) AS sort_order, " +
            "COALESCE(o.menu_name, m.menu_name) AS menu_name, m.menu_type, m.route, m.component, m.perms, " +
            "COALESCE(o.icon, m.icon) AS icon, COALESCE(o.visible, m.visible) AS visible, " +
            "COALESCE(o.status, m.status) AS status, m.is_cache, m.create_by, m.create_time, " +
            "m.update_by, m.update_time, m.deleted " +
            "FROM sys_menu m " +
            "LEFT JOIN sys_org_menu_override o ON o.menu_id = m.menu_id AND o.org_id = #{orgId} " +
            "WHERE m.parent_id = 0 AND m.menu_type = 'D' AND (m.perms IS NULL OR m.perms = '') " +
            "AND COALESCE(o.status, m.status) = 1 AND COALESCE(o.visible, m.visible) = 1 AND m.deleted = 0" +
            ") t ORDER BY t.parent_id, t.sort_order, t.menu_id")
    List<SysMenu> selectMenusByUserIdAndOrgId(@Param("userId") Long userId, @Param("orgId") Long orgId);

    /** 查询用户授权的启用按钮权限 */
    @Select("SELECT DISTINCT m.perms FROM sys_user_role ur " +
            "JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 AND r.status = 1 " +
            "JOIN sys_role_menu rm ON rm.role_id = ur.role_id " +
            "JOIN sys_menu m ON m.menu_id = rm.menu_id AND m.deleted = 0 " +
            "WHERE ur.user_id = #{userId} AND m.status = 1 " +
            "AND m.menu_type IN ('M', 'F') " +
            "AND m.perms IS NOT NULL AND m.perms <> '' ORDER BY m.perms")
    List<String> selectPermissionsByUserId(@Param("userId") Long userId);

    /** 查询菜单已分配的角色数量 */
    @Select("SELECT COUNT(*) FROM sys_role_menu WHERE menu_id = #{menuId}")
    int countByMenuId(@Param("menuId") Long menuId);
}
