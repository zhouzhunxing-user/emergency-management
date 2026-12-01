package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.jtzn.emergency.duty.entity.DutyHandover;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverEventVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverTrackVO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Select;

/**
 * 交接班 Mapper。
 */
public interface DutyHandoverMapper extends BaseMapper<DutyHandover> {

    @Insert("""
            INSERT INTO emg_duty_handover_event (handover_id, action, actor_id, actor_name, opinion, occurred_at)
            VALUES (#{id}, #{action}, #{actorId}, #{actorName}, #{opinion}, #{at})
            """)
    void insertEvent(@Param("id") Long id, @Param("action") String action, @Param("actorId") Long actorId,
                     @Param("actorName") String actorName, @Param("opinion") String opinion,
                     @Param("at") LocalDateTime at);

    @Select("""
            SELECT event_id, action, actor_name, opinion, occurred_at
            FROM emg_duty_handover_event WHERE handover_id = #{id} ORDER BY event_id DESC
            """)
    List<DutyHandoverEventVO> selectEvents(@Param("id") Long id);

    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM sys_user u
                JOIN sys_user_role ur ON ur.user_id = u.user_id
                JOIN sys_role r ON r.role_id = ur.role_id AND r.status = 1 AND r.deleted = 0
                JOIN sys_role_menu rm ON rm.role_id = ur.role_id
                JOIN sys_menu m ON m.menu_id = rm.menu_id AND m.status = 1 AND m.deleted = 0
                WHERE u.org_id = #{orgId} AND u.status = 1 AND u.deleted = 0
                  AND u.user_id NOT IN (#{outgoing}, #{incoming}) AND m.perms = 'emg:duty:handover:review'
            )
            """)
    boolean hasIndependentReviewer(@Param("orgId") Long orgId, @Param("outgoing") Long outgoing,
                                   @Param("incoming") Long incoming);

    /**
     * 查询指定编号前缀下最大的交接单号，包含已逻辑删除记录，避免编号复用。
     */
    @Select("SELECT MAX(handover_no) FROM emg_duty_handover "
            + "WHERE org_id = #{orgId} AND handover_no LIKE CONCAT(#{prefix}, '%')")
    String selectMaxHandoverNo(@Param("orgId") Long orgId, @Param("prefix") String prefix);

    /**
     * 分页查询已签字交接单的事项，并带出台账当前状态。
     *
     * @param page     分页参数
     * @param orgIds   可见机构
     * @param keyword  事项编号或标题关键词
     * @param openOnly 是否只看未闭环；null 为全部
     * @return 分页结果
     */
    @Select("""
            <script>
            SELECT i.item_id AS itemId, i.handover_id AS handoverId, h.handover_no AS handoverNo,
                   h.handover_date AS handoverDate, h.shift_name AS shiftName, h.confirmed_at AS confirmedAt,
                   i.record_id AS recordId, i.record_no AS recordNo, i.record_title AS recordTitle,
                   i.source AS source, i.owner_name AS ownerName, i.assignee_name AS assigneeName,
                   i.assigned_to_name AS assignedToName, i.item_group AS itemGroup,
                   i.manual_flag AS manualFlag, i.record_status AS snapshotStatus,
                   r.record_status AS currentStatus, r.review_status AS currentReviewStatus,
                   r.assignee_name AS currentAssigneeName, r.correction_deadline AS correctionDeadline,
                   r.happen_time AS happenTime
            FROM emg_duty_handover_item i
            JOIN emg_duty_handover h ON h.handover_id = i.handover_id AND h.deleted = 0
            LEFT JOIN emg_duty_record r ON r.record_id = i.record_id AND r.deleted = 0
            WHERE h.handover_status = 'CONFIRMED'
              AND h.org_id IN
              <foreach collection="orgIds" item="orgId" open="(" separator="," close=")">#{orgId}</foreach>
              <if test="keyword != null and keyword != ''">
                AND (i.record_no LIKE CONCAT('%', #{keyword}, '%')
                     OR i.record_title LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="openOnly != null">
                <choose>
                  <when test="openOnly">
                    AND (r.record_id IS NULL OR r.record_status IN ('PENDING','PROCESSING','PENDING_REVIEW'))
                  </when>
                  <otherwise>
                    AND r.record_status IN ('COMPLETED','ARCHIVED')
                  </otherwise>
                </choose>
              </if>
            ORDER BY h.confirmed_at DESC, i.sort_order ASC, i.item_id ASC
            </script>
            """)
    IPage<DutyHandoverTrackVO> selectTracking(IPage<DutyHandoverTrackVO> page,
                                              @Param("orgIds") Set<Long> orgIds,
                                              @Param("keyword") String keyword,
                                              @Param("openOnly") Boolean openOnly);
}
