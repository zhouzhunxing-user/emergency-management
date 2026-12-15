package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysOrgMenuOverride;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 机构级菜单覆盖配置 Mapper。
 */
@Mapper
public interface SysOrgMenuOverrideMapper extends BaseMapper<SysOrgMenuOverride> {

    /** 查询机构全部菜单覆盖配置 */
    @Select("SELECT * FROM sys_org_menu_override WHERE org_id = #{orgId} ORDER BY menu_id")
    List<SysOrgMenuOverride> selectByOrgId(@Param("orgId") Long orgId);

    /** 查询机构指定菜单的覆盖配置 */
    @Select("SELECT * FROM sys_org_menu_override WHERE org_id = #{orgId} AND menu_id = #{menuId} LIMIT 1")
    SysOrgMenuOverride selectByOrgAndMenu(@Param("orgId") Long orgId, @Param("menuId") Long menuId);

    /** 写入或更新机构菜单覆盖配置 */
    @Insert("INSERT INTO sys_org_menu_override " +
            "(org_id, menu_id, menu_name, sort_order, icon, visible, status, create_by, update_by) " +
            "VALUES (#{orgId}, #{menuId}, #{menuName}, #{sortOrder}, #{icon}, #{visible}, #{status}, #{operatorId}, #{operatorId}) " +
            "ON DUPLICATE KEY UPDATE menu_name = VALUES(menu_name), sort_order = VALUES(sort_order), " +
            "icon = VALUES(icon), visible = VALUES(visible), status = VALUES(status), " +
            "update_by = VALUES(update_by)")
    int upsert(@Param("orgId") Long orgId,
               @Param("menuId") Long menuId,
               @Param("menuName") String menuName,
               @Param("sortOrder") Integer sortOrder,
               @Param("icon") String icon,
               @Param("visible") Integer visible,
               @Param("status") Integer status,
               @Param("operatorId") Long operatorId);

    /** 物理删除机构指定菜单的覆盖配置（恢复默认） */
    @Delete("DELETE FROM sys_org_menu_override WHERE org_id = #{orgId} AND menu_id = #{menuId}")
    int deleteByOrgAndMenu(@Param("orgId") Long orgId, @Param("menuId") Long menuId);

    /** 平台删除模板菜单时清理关联覆盖配置 */
    @Delete("DELETE FROM sys_org_menu_override WHERE menu_id = #{menuId}")
    int deleteByMenuId(@Param("menuId") Long menuId);
}
