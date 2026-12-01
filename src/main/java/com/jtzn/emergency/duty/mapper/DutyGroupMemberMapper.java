package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutyGroupMember;
import com.jtzn.emergency.system.pojo.response.UserOption;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 班组成员 Mapper。
 */
@Mapper
public interface DutyGroupMemberMapper extends BaseMapper<DutyGroupMember> {

    /**
     * 查询当前值班长所带班组的组员，供接班指派选择。
     *
     * @param orgId    机构ID
     * @param leaderId 班组值班长ID
     * @return 组员选项
     */
    @Select("""
            SELECT DISTINCT u.user_id AS userId, u.nick_name AS nickName,
                   u.org_id AS orgId, u.dept_id AS deptId
            FROM emg_duty_group g
            JOIN emg_duty_group_member gm ON gm.group_id = g.group_id
            JOIN sys_user u ON u.user_id = gm.user_id AND u.deleted = 0 AND u.status = 1
            WHERE g.deleted = 0 AND g.org_id = #{orgId} AND g.leader_id = #{leaderId}
            ORDER BY u.user_id
            """)
    List<UserOption> selectLeaderGroupMembers(@Param("orgId") Long orgId,
                                              @Param("leaderId") Long leaderId);

    /**
     * 判断用户是否在当前值班长所带班组内。
     *
     * @param orgId    机构ID
     * @param leaderId 班组值班长ID
     * @param userId   被指派人ID
     * @return 匹配条数
     */
    @Select("""
            SELECT COUNT(1)
            FROM emg_duty_group g
            JOIN emg_duty_group_member gm ON gm.group_id = g.group_id
            WHERE g.deleted = 0 AND g.org_id = #{orgId}
              AND g.leader_id = #{leaderId} AND gm.user_id = #{userId}
            """)
    int countLeaderGroupMember(@Param("orgId") Long orgId,
                               @Param("leaderId") Long leaderId,
                               @Param("userId") Long userId);
}
