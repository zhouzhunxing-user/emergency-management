package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysRole;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 系统角色 Mapper。
 */
@Mapper
public interface SysRoleMapper extends BaseMapper<SysRole> {

    /** 一次查询角色所属机构及用户数、菜单数。 */
    @Select("SELECT r.*, o.org_name, " +
            "(SELECT COUNT(*) FROM sys_user_role ur WHERE ur.role_id = r.role_id) AS user_count, " +
            "(SELECT COUNT(*) FROM sys_role_menu rm WHERE rm.role_id = r.role_id) AS menu_count " +
            "FROM sys_role r LEFT JOIN sys_org o ON o.org_id = r.org_id AND o.deleted = 0 " +
            "WHERE r.deleted = 0 ORDER BY r.org_id ASC, r.role_id ASC")
    List<SysRole> selectRoleList();

    /** 按机构范围查询角色及用户数、菜单数。 */
    @Select("""
            <script>
            SELECT r.*, o.org_name,
            (SELECT COUNT(*) FROM sys_user_role ur WHERE ur.role_id = r.role_id) AS user_count,
            (SELECT COUNT(*) FROM sys_role_menu rm WHERE rm.role_id = r.role_id) AS menu_count
            FROM sys_role r LEFT JOIN sys_org o ON o.org_id = r.org_id AND o.deleted = 0
            WHERE r.deleted = 0 AND r.org_id IN
            <foreach collection="orgIds" item="orgId" open="(" separator="," close=")">#{orgId}</foreach>
            ORDER BY r.org_id ASC, r.role_id ASC
            </script>
            """)
    List<SysRole> selectRoleListByOrgIds(@Param("orgIds") List<Long> orgIds);

    /** 按机构与角色编码查询任意记录（含已逻辑删除），用于识别历史删除记录占用唯一键。 */
    @Select("SELECT * FROM sys_role WHERE org_id = #{orgId} AND role_code = #{roleCode} LIMIT 1")
    SysRole selectAnyByOrgAndCode(@Param("orgId") Long orgId, @Param("roleCode") String roleCode);
}
