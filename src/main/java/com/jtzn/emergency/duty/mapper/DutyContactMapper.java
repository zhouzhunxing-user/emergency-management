package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.duty.entity.DutyContact;
import com.jtzn.emergency.duty.pojo.response.directory.DutyDirectoryVO.Employee;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Set;

public interface DutyContactMapper extends BaseMapper<DutyContact> {
    /** 企业通讯录不展示未启用员工、机构或已停用部门。 */
    @Select("""
        <script>
        SELECT u.user_id, u.org_id, o.org_name, d.dept_name AS department,
               u.nick_name AS display_name, u.phone, u.external_employee_no AS employee_no
        FROM sys_user u
        JOIN sys_org o ON o.org_id=u.org_id AND o.deleted=0 AND o.status=1
        LEFT JOIN sys_dept d ON d.dept_id=u.dept_id AND d.org_id=u.org_id AND d.deleted=0 AND d.status=1
        WHERE u.deleted=0 AND u.status=1 AND u.org_id IN
        <foreach item="id" collection="orgIds" open="(" separator="," close=")">#{id}</foreach>
        <if test="keyword != null">
            AND (u.nick_name LIKE #{keyword} ESCAPE '!' OR u.phone LIKE #{keyword} ESCAPE '!'
                 OR u.external_employee_no LIKE #{keyword} ESCAPE '!')
        </if>
        <if test="department != null">AND d.dept_name LIKE #{department} ESCAPE '!'</if>
        ORDER BY u.org_id, d.sort_order, u.nick_name, u.user_id
        </script>
        """)
    IPage<Employee> employees(Page<Employee> page, @Param("orgIds") Set<Long> orgIds,
                              @Param("keyword") String keyword, @Param("department") String department);

    /** 分组选择器只从本人的联系人计算。 */
    @Select("""
            SELECT DISTINCT category FROM emg_duty_contact WHERE org_id=#{orgId} AND owner_id=#{ownerId}
            ORDER BY category LIMIT 200
            """)
    List<String> categories(@Param("orgId") Long orgId, @Param("ownerId") Long ownerId);
}
