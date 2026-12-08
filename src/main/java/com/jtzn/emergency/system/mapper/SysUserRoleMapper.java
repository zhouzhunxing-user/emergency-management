package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysUserRole;
import com.jtzn.emergency.system.pojo.response.UserRoleNameDTO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 用户角色关联 Mapper。
 */
@Mapper
public interface SysUserRoleMapper extends BaseMapper<SysUserRole> {

    /** 删除用户全部角色 */
    @Delete("DELETE FROM sys_user_role WHERE user_id = #{userId}")
    int deleteByUserId(@Param("userId") Long userId);

    /** 查询用户角色ID */
    @Select("SELECT role_id FROM sys_user_role WHERE user_id = #{userId} ORDER BY role_id")
    List<Long> selectRoleIdsByUserId(@Param("userId") Long userId);

    /** 查询用户启用的角色编码 */
    @Select("SELECT DISTINCT r.role_code FROM sys_user_role ur " +
            "JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 " +
            "WHERE ur.user_id = #{userId} AND r.status = 1 ORDER BY r.role_code")
    List<String> selectRoleCodesByUserId(@Param("userId") Long userId);

    /** 查询用户启用的角色名称，供前端直接展示真实角色 */
    @Select("SELECT r.role_name FROM sys_user_role ur " +
            "JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 " +
            "WHERE ur.user_id = #{userId} AND r.status = 1 " +
            "GROUP BY r.role_name ORDER BY MIN(r.role_id)")
    List<String> selectRoleNamesByUserId(@Param("userId") Long userId);

    /** 查询用户已拥有的角色数量 */
    @Select("SELECT COUNT(*) FROM sys_user_role WHERE user_id = #{userId}")
    int countByUserId(@Param("userId") Long userId);

    /** 批量加载用户角色名称，供用户列表避免 N+1。 */
    @Select("SELECT ur.user_id, r.role_id, r.role_name FROM sys_user_role ur " +
            "JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 " +
            "ORDER BY ur.user_id, r.role_id")
    List<UserRoleNameDTO> selectAllUserRoleNames();

    /** 判断用户是否拥有启用的内置管理员角色。 */
    @Select("SELECT COUNT(*) FROM sys_user_role ur " +
            "JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 AND r.status = 1 " +
            "WHERE ur.user_id = #{userId} AND r.role_code = 'SYS_ADMIN'")
    int countActiveAdminRoles(@Param("userId") Long userId);

    /**
     * 用户的数据范围，多角色取最大范围（数值最小）；无启用角色按 4（仅本人）。
     * 1 全部、2 本单位、3 本单位及下级、4 仅本人。
     */
    @Select("SELECT COALESCE(MIN(r.data_scope), 4) FROM sys_user_role ur " +
            "JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 AND r.status = 1 " +
            "WHERE ur.user_id = #{userId}")
    int selectMinDataScopeByUserId(@Param("userId") Long userId);
}
