package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutyNotice;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 站内通知 Mapper。
 */
@Mapper
public interface DutyNoticeMapper extends BaseMapper<DutyNotice> {

    /**
     * 按角色查询机构内有效用户，供通知规则解析接收人。
     *
     * @param orgId     机构ID
     * @param roleCodes 角色编码
     * @return 用户ID
     */
    @Select("""
            <script>
            SELECT DISTINCT u.user_id FROM sys_user u
            JOIN sys_user_role ur ON ur.user_id = u.user_id
            JOIN sys_role r ON r.role_id = ur.role_id AND r.status = 1 AND r.deleted = 0
            WHERE u.org_id = #{orgId} AND u.status = 1 AND u.deleted = 0
              AND r.role_code IN
              <foreach collection="roleCodes" item="code" open="(" separator="," close=")">#{code}</foreach>
            </script>
            """)
    List<Long> selectUserIdsByRoleCodes(@Param("orgId") Long orgId,
                                        @Param("roleCodes") Collection<String> roleCodes);

    /**
     * 按按钮权限查询机构内有效用户，供业务事件定位经办人。
     *
     * @param orgId 机构ID
     * @param perms 权限标识
     * @return 用户ID
     */
    @Select("""
            SELECT DISTINCT u.user_id FROM sys_user u
            JOIN sys_user_role ur ON ur.user_id = u.user_id
            JOIN sys_role r ON r.role_id = ur.role_id AND r.org_id = #{orgId} AND r.status = 1 AND r.deleted = 0
            JOIN sys_role_menu rm ON rm.role_id = ur.role_id
            JOIN sys_menu m ON m.menu_id = rm.menu_id AND m.deleted = 0
            LEFT JOIN sys_org_menu_override o ON o.menu_id = m.menu_id AND o.org_id = #{orgId}
            WHERE u.org_id = #{orgId} AND u.status = 1 AND u.deleted = 0
              AND COALESCE(o.status, m.status) = 1 AND m.perms = #{perms}
            """)
    List<Long> selectUserIdsByPermission(@Param("orgId") Long orgId, @Param("perms") String perms);

    /**
     * 按去重键查询已投递的接收人，供「先查后插」避免重复插入撞唯一键。
     * <p>
     * 唯一键 uk_duty_notice_dedup(receiver_id, dedup_key) 不含 deleted，因此严禁追加 deleted = 0 条件。
     *
     * @param dedupKey    去重键
     * @param receiverIds 待投递接收人
     * @return 已投递的接收人ID
     */
    @Select("""
            <script>
            SELECT DISTINCT receiver_id FROM emg_duty_notice
            WHERE dedup_key = #{dedupKey}
              AND receiver_id IN
              <foreach collection="receiverIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<Long> selectDeliveredReceiverIds(@Param("dedupKey") String dedupKey,
                                         @Param("receiverIds") Collection<Long> receiverIds);
}
