package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.pojo.response.SysUserVO;
import com.jtzn.emergency.system.pojo.response.UserOption;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 系统用户 Mapper。
 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {

    /** 查询用户、机构和部门名称，可按机构范围过滤。 */
    @Select("<script>SELECT u.*, o.org_name, d.dept_name FROM sys_user u " +
            "LEFT JOIN sys_org o ON o.org_id = u.org_id AND o.deleted = 0 " +
            "LEFT JOIN sys_dept d ON d.dept_id = u.dept_id AND d.deleted = 0 " +
            "WHERE u.deleted = 0 " +
            "<if test='orgIds != null and orgIds.size() > 0'>" +
            "AND u.org_id IN <foreach collection='orgIds' item='orgId' open='(' separator=',' close=')'>#{orgId}</foreach> " +
            "</if>" +
            "ORDER BY u.create_time DESC, u.user_id DESC</script>")
    List<SysUserVO> selectUserList(@Param("orgIds") List<Long> orgIds);

    /** 查询启用用户选项，可按机构范围过滤。 */
    @Select("<script>SELECT user_id, nick_name, org_id, dept_id, phone FROM sys_user " +
            "WHERE status = 1 AND deleted = 0 " +
            "<if test='orgIds != null and orgIds.size() > 0'>" +
            "AND org_id IN <foreach collection='orgIds' item='orgId' open='(' separator=',' close=')'>#{orgId}</foreach> " +
            "</if>" +
            "ORDER BY user_id</script>")
    List<UserOption> selectUserOptions(@Param("orgIds") List<Long> orgIds);

    /** 按用户名查询任意记录（含已逻辑删除），用于识别历史删除记录占用唯一键。 */
    @Select("SELECT * FROM sys_user WHERE username = #{username} LIMIT 1")
    SysUser selectAnyByUsername(@Param("username") String username);

    /** 按外部工号查询任意记录（含已逻辑删除），用于识别历史删除记录占用唯一键。 */
    @Select("SELECT * FROM sys_user WHERE external_employee_no = #{employeeNo} LIMIT 1")
    SysUser selectAnyByExternalEmployeeNo(@Param("employeeNo") String employeeNo);
}
