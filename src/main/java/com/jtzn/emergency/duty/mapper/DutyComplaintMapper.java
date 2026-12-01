package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyComplaintVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface DutyComplaintMapper extends BaseMapper<DutyComplaint> {
    @Select("""
            SELECT DISTINCT u.user_id, u.nick_name FROM sys_user u
            JOIN sys_user_role ur ON ur.user_id = u.user_id
            JOIN sys_role r ON r.role_id = ur.role_id AND r.deleted = 0 AND r.status = 1
            JOIN sys_role_menu rm ON rm.role_id = r.role_id
            JOIN sys_menu m ON m.menu_id = rm.menu_id AND m.deleted = 0 AND m.status = 1
            WHERE u.org_id = #{orgId} AND u.deleted = 0 AND u.status = 1
              AND (#{userId} IS NULL OR u.user_id = #{userId})
              AND m.perms = 'emg:duty:complaint:work'
            ORDER BY u.nick_name, u.user_id
            """)
    List<DutyComplaintVO.Candidate> selectCandidates(@Param("orgId") Long orgId, @Param("userId") Long userId);
}
