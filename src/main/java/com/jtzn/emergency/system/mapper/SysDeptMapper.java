package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysDept;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 系统部门 Mapper。
 */
@Mapper
public interface SysDeptMapper extends BaseMapper<SysDept> {

    /** 查询机构部门及负责人、用户数，避免树查询 N+1。 */
    @Select("SELECT d.*, u.nick_name AS leader_name, " +
            "(SELECT COUNT(*) FROM sys_user su WHERE su.dept_id = d.dept_id AND su.deleted = 0) AS user_count " +
            "FROM sys_dept d " +
            "LEFT JOIN sys_user u ON u.user_id = d.leader_id AND u.deleted = 0 " +
            "WHERE d.org_id = #{orgId} AND d.deleted = 0 " +
            "ORDER BY d.parent_id, d.sort_order, d.dept_id")
    List<SysDept> selectTreeByOrgId(@Param("orgId") Long orgId);

    /** 查询机构下启用部门选项。 */
    @Select("SELECT dept_id, dept_name, parent_id FROM sys_dept " +
            "WHERE org_id = #{orgId} AND status = 1 AND deleted = 0 " +
            "ORDER BY parent_id, sort_order, dept_id")
    List<com.jtzn.emergency.system.pojo.response.DeptOption> selectOptionsByOrgId(@Param("orgId") Long orgId);
}
