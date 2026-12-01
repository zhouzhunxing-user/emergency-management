package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.duty.entity.DutyTemporaryPerson;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendanceRegistryVO.Person;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Set;

@Mapper
public interface DutyTemporaryPersonMapper extends BaseMapper<DutyTemporaryPerson> {
    @Select("""
            <script>
            SELECT p.*, o.org_name, d.dept_name
            FROM (
                SELECT u.user_id AS person_id, u.org_id, u.external_employee_no AS personnel_no,
                       COALESCE(NULLIF(u.nick_name, ''), u.username) AS person_name,
                       'FORMAL' AS person_type, u.dept_id, a.job_type, u.status AS enabled
                FROM sys_user u LEFT JOIN emg_duty_person_assignment a
                  ON a.org_id = u.org_id AND a.user_id = u.user_id
                WHERE u.deleted = 0
                UNION ALL
                SELECT person_id, org_id, personnel_no, person_name, person_type, dept_id, job_type, enabled
                FROM emg_duty_temporary_person WHERE deleted = 0
            ) p JOIN sys_org o ON o.org_id = p.org_id AND o.deleted = 0
            LEFT JOIN sys_dept d ON d.dept_id = p.dept_id AND d.org_id = p.org_id AND d.deleted = 0
            WHERE p.org_id IN
            <foreach collection="orgIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            <if test="keyword != null">
                AND (LOCATE(#{keyword}, p.personnel_no) > 0 OR LOCATE(#{keyword}, p.person_name) > 0)
            </if>
            <if test="type != null">AND p.person_type = #{type}</if>
            ORDER BY p.org_id, p.person_type, p.person_id
            </script>
            """)
    IPage<Person> find(Page<Person> page, @Param("orgIds") Set<Long> orgIds,
                       @Param("keyword") String keyword, @Param("type") String type);

    @Insert("""
            INSERT INTO emg_duty_person_assignment (org_id, user_id, job_type) VALUES (#{orgId}, #{userId}, #{jobType})
            ON DUPLICATE KEY UPDATE job_type = #{jobType}
            """)
    void saveAssignment(@Param("orgId") Long orgId, @Param("userId") Long userId, @Param("jobType") String jobType);
}
