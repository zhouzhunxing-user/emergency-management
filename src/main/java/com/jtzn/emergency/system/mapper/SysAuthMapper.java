package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 认证专用多表查询 Mapper。
 */
@Mapper
public interface SysAuthMapper extends BaseMapper<SysUser> {

    /** 按用户名加载启用用户，同时校验所属机构和部门未删除。 */
    @Select("SELECT u.*, o.org_name, d.dept_name, o.status AS home_org_status, " +
            "o.status AS current_org_status FROM sys_user u " +
            "JOIN sys_org o ON o.org_id = u.org_id AND o.deleted = 0 AND o.status = 1 " +
            "LEFT JOIN sys_dept d ON d.dept_id = u.dept_id AND d.deleted = 0 " +
            "WHERE u.username = #{username} AND u.deleted = 0 AND u.status = 1")
    SysUser selectActiveUserByUsername(@Param("username") String username);

    /** 每次请求加载用户状态，并校验用户所属机构和 JWT 当前机构状态。 */
    @Select("SELECT u.*, ho.org_name, d.dept_name, ho.status AS home_org_status, " +
            "co.status AS current_org_status FROM sys_user u " +
            "JOIN sys_org ho ON ho.org_id = u.org_id AND ho.deleted = 0 AND ho.status = 1 " +
            "JOIN sys_org co ON co.org_id = #{orgId} AND co.deleted = 0 AND co.status = 1 " +
            "LEFT JOIN sys_dept d ON d.dept_id = u.dept_id AND d.deleted = 0 " +
            "WHERE u.user_id = #{userId} AND u.deleted = 0 AND u.status = 1")
    SysUser selectActiveUserForRequest(@Param("userId") Long userId, @Param("orgId") Long orgId);
}
