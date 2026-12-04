package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutyAssuranceTask;
import com.jtzn.emergency.system.pojo.response.UserOption;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 保障任务 Mapper。
 */
public interface DutyAssuranceTaskMapper extends BaseMapper<DutyAssuranceTask> {

    /**
     * 查询本级可承办保障任务的人员。
     *
     * @param orgId 机构ID
     * @return 人员选项
     */
    @Select("""
            SELECT DISTINCT u.user_id AS userId, u.nick_name AS nickName,
                   u.org_id AS orgId, u.dept_id AS deptId
            FROM sys_user u
            JOIN sys_user_role ur ON ur.user_id = u.user_id
            JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 AND r.status = 1
            JOIN sys_role_menu rm ON rm.role_id = r.role_id
            JOIN sys_menu m ON m.menu_id = rm.menu_id AND m.deleted = 0 AND m.status = 1
            WHERE u.org_id = #{orgId} AND u.deleted = 0 AND u.status = 1
              AND m.perms = 'emg:duty:assurance:work'
            ORDER BY u.user_id
            """)
    List<UserOption> selectCandidates(@Param("orgId") Long orgId);

    /**
     * 查询同机构当日最大保障任务编号，用于并发安全递增。
     *
     * @param orgId  机构ID
     * @param prefix 编号前缀（含日期与连字符）
     * @return 最大任务编号
     */
    @Select("SELECT MAX(task_no) FROM emg_duty_assurance_task WHERE org_id = #{orgId} AND task_no LIKE CONCAT(#{prefix}, '%')")
    String selectMaxTaskNo(@Param("orgId") Long orgId, @Param("prefix") String prefix);
}
