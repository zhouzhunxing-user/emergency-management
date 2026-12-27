package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.jtzn.emergency.duty.entity.DutyHandover;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverEventVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverTrackVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPendingShiftVO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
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
                  AND m.perms = 'emg:duty:handover:review'
            )
            """)
    boolean hasReviewer(@Param("orgId") Long orgId);

    /**
     * 查询当前值班长已结束但尚未交班的班次。
     * <p>过滤与回显拆分：{@code h} 取本机构该班次最新一条未删交接单（不限状态、不限组长），
     * 用于回显「草稿 / 待审核 / 待签字」等进行中状态；是否已交班由 {@code NOT EXISTS ... CONFIRMED}
     * 判定，既防换组长复活已交班班次，也不会把进行中的交接单显示成「未交班」。</p>
     *
     * @param orgId  机构ID
     * @param userId 值班长ID
     * @param now    当前时间
     * @return 待交班班次
     */
    @Select("""
            SELECT c.duty_date AS dutyDate, c.shift_id AS shiftId, s.shift_name AS shiftName,
                   CONCAT(DATE_FORMAT(s.start_time, '%H:%i'), '-', DATE_FORMAT(s.end_time, '%H:%i')) AS shiftTime,
                   h.handover_id AS handoverId, h.handover_status AS handoverStatus
            FROM emg_duty_schedule_cell c
            JOIN emg_duty_schedule sch ON sch.schedule_id = c.schedule_id AND sch.deleted = 0
                 AND sch.status = 'PUBLISHED' AND sch.org_id = #{orgId}
            JOIN emg_duty_schedule_shift ss ON ss.schedule_id = c.schedule_id AND ss.shift_id = c.shift_id
            JOIN emg_duty_shift s ON s.shift_id = c.shift_id AND s.deleted = 0 AND s.status = 1
                 AND NOT (s.start_time = '00:00:00' AND s.end_time = '23:59:59')
            JOIN emg_duty_group g ON g.group_id = c.group_id AND g.deleted = 0
            LEFT JOIN emg_duty_handover h ON h.handover_id = (
                SELECT MAX(h2.handover_id) FROM emg_duty_handover h2
                WHERE h2.org_id = #{orgId} AND h2.deleted = 0
                  AND h2.handover_date = c.duty_date AND h2.shift_id = c.shift_id
            )
            WHERE g.leader_id = #{userId}
              AND c.duty_date >= DATE_SUB(DATE(#{now}), INTERVAL 30 DAY)
              AND TIMESTAMPADD(DAY, s.cross_day, TIMESTAMP(c.duty_date, s.end_time)) <= #{now}
              AND NOT EXISTS (
                  SELECT 1 FROM emg_duty_handover hc
                  WHERE hc.org_id = #{orgId} AND hc.deleted = 0
                    AND hc.handover_date = c.duty_date AND hc.shift_id = c.shift_id
                    AND hc.handover_status = 'CONFIRMED'
              )
            ORDER BY c.duty_date DESC, s.start_time DESC
            LIMIT 100
            """)
    List<DutyPendingShiftVO> selectPendingShifts(@Param("orgId") Long orgId,
                                                 @Param("userId") Long userId,
                                                 @Param("now") LocalDateTime now);

    /**
     * 接班班组在发布快照中的成员ID，用于接班指派候选人。
     *
     * @param scheduleId 排班ID
     * @param groupId    班组ID
     * @return 成员ID，无快照时为空列表
     */
    @Select("""
            SELECT s.user_id FROM emg_duty_schedule_member_snapshot s
            WHERE s.schedule_id = #{scheduleId} AND s.group_id = #{groupId}
            ORDER BY s.sort_order, s.user_id
            """)
    List<Long> selectSnapshotMemberIds(@Param("scheduleId") Long scheduleId, @Param("groupId") Long groupId);

    /**
     * 班组当前成员ID（含组长），快照缺失时兜底使用。
     *
     * @param groupId 班组ID
     * @return 成员ID
     */
    @Select("""
            SELECT gm.user_id FROM emg_duty_group_member gm
            WHERE gm.group_id = #{groupId} AND gm.deleted = 0
            UNION
            SELECT g.leader_id FROM emg_duty_group g
            WHERE g.group_id = #{groupId} AND g.deleted = 0 AND g.leader_id IS NOT NULL
            """)
    List<Long> selectGroupMemberIds(@Param("groupId") Long groupId);

    /**
     * 查询已发布排班中某班次的值班长。
     *
     * @param orgId    机构ID
     * @param dutyDate 值班日期
     * @param shiftId  班次ID
     * @return 值班长ID，未排班时为 null
     */
    @Select("""
            SELECT g.leader_id FROM emg_duty_schedule_cell c
            JOIN emg_duty_schedule sch ON sch.schedule_id = c.schedule_id AND sch.deleted = 0
                 AND sch.status = 'PUBLISHED' AND sch.org_id = #{orgId}
            JOIN emg_duty_group g ON g.group_id = c.group_id AND g.deleted = 0
            WHERE c.duty_date = #{dutyDate} AND c.shift_id = #{shiftId}
            LIMIT 1
            """)
    Long selectShiftLeaderId(@Param("orgId") Long orgId, @Param("dutyDate") LocalDate dutyDate,
                             @Param("shiftId") Long shiftId);

    /**
     * 查询某班次的结束时刻，用于判断是否已经下班。
     *
     * @param orgId    机构ID
     * @param dutyDate 值班日期
     * @param shiftId  班次ID
     * @return 结束时刻，未排班时为 null
     */
    @Select("""
            SELECT TIMESTAMPADD(DAY, s.cross_day, TIMESTAMP(c.duty_date, s.end_time))
            FROM emg_duty_schedule_cell c
            JOIN emg_duty_schedule sch ON sch.schedule_id = c.schedule_id AND sch.deleted = 0
                 AND sch.status = 'PUBLISHED' AND sch.org_id = #{orgId}
            JOIN emg_duty_shift s ON s.shift_id = c.shift_id AND s.deleted = 0
            WHERE c.duty_date = #{dutyDate} AND c.shift_id = #{shiftId}
            LIMIT 1
            """)
    LocalDateTime selectShiftEndAt(@Param("orgId") Long orgId, @Param("dutyDate") LocalDate dutyDate,
                                   @Param("shiftId") Long shiftId);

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
                   i.record_id AS recordId, i.source_ref_id AS sourceRefId,
                   i.record_no AS recordNo, i.record_title AS recordTitle,
                   i.source AS source, i.owner_name AS ownerName, i.assignee_name AS assigneeName,
                   i.assigned_to_name AS assignedToName, i.item_group AS itemGroup,
                   i.manual_flag AS manualFlag, i.record_status AS snapshotStatus,
                   CASE
                       WHEN r.record_id IS NOT NULL THEN r.record_status
                       WHEN i.source = 'PATROL' THEN
                           CASE WHEN p.task_status IN ('NORMAL', 'ACCEPTED', 'UNAVAILABLE') THEN 'COMPLETED' ELSE 'PENDING' END
                       WHEN i.source = 'CALL' THEN
                           CASE WHEN c.call_id IS NULL OR c.call_status != 'WAITING' THEN 'COMPLETED' ELSE 'PENDING' END
                       WHEN i.source = 'ASSURANCE' THEN
                           CASE WHEN a.task_id IS NULL OR a.status IN ('COMPLETED', 'CANCELLED') THEN 'COMPLETED' ELSE 'PENDING' END
                       WHEN i.source = 'TRANSFER' THEN
                           CASE WHEN t.task_id IS NULL OR t.status IN ('CLOSED', 'CANCELLED') THEN 'COMPLETED' ELSE 'PENDING' END
                       WHEN i.source = 'COMPLAINT' THEN
                           CASE WHEN comp.complaint_id IS NULL OR comp.status IN ('CLOSED', 'CANCELLED') THEN 'COMPLETED' ELSE 'PENDING' END
                       WHEN i.source = 'DOCUMENT' THEN
                           CASE WHEN d.document_id IS NULL OR d.status IN ('ARCHIVED', 'CANCELLED')
                                     OR (d.status IN ('APPROVED', 'DISTRIBUTED') AND NOT EXISTS (
                                         SELECT 1 FROM emg_duty_document_recipient dr
                                         WHERE dr.document_id = d.document_id AND dr.deleted = 0 AND dr.received_at IS NULL))
                                THEN 'COMPLETED' ELSE 'PENDING' END
                       WHEN i.manual_flag = 1 THEN i.record_status
                   END AS currentStatus,
                   r.review_status AS currentReviewStatus,
                   r.assignee_name AS currentAssigneeName, r.correction_deadline AS correctionDeadline,
                   r.happen_time AS happenTime
            FROM emg_duty_handover_item i
            JOIN emg_duty_handover h ON h.handover_id = i.handover_id AND h.deleted = 0
            LEFT JOIN emg_duty_record r ON r.record_id = i.record_id AND r.deleted = 0
            LEFT JOIN emg_duty_patrol_task p ON p.task_id = i.source_ref_id
                 AND i.source = 'PATROL' AND p.deleted = 0
            LEFT JOIN emg_duty_call c ON c.call_id = i.source_ref_id
                 AND i.source = 'CALL' AND c.deleted = 0
            LEFT JOIN emg_duty_assurance_task a ON a.task_id = i.source_ref_id
                 AND i.source = 'ASSURANCE' AND a.deleted = 0
            LEFT JOIN emg_duty_transfer_task t ON t.task_id = i.source_ref_id
                 AND i.source = 'TRANSFER' AND t.deleted = 0
            LEFT JOIN emg_duty_complaint comp ON comp.complaint_id = i.source_ref_id
                 AND i.source = 'COMPLAINT' AND comp.deleted = 0
            LEFT JOIN emg_duty_document d ON d.document_id = i.source_ref_id
                 AND i.source = 'DOCUMENT' AND d.deleted = 0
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
                    AND COALESCE(
                        CASE
                            WHEN r.record_id IS NOT NULL THEN r.record_status
                            WHEN i.source = 'PATROL' THEN
                                CASE WHEN p.task_status IN ('NORMAL', 'ACCEPTED', 'UNAVAILABLE') THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.source = 'CALL' THEN
                                CASE WHEN c.call_id IS NULL OR c.call_status != 'WAITING' THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.source = 'ASSURANCE' THEN
                                CASE WHEN a.task_id IS NULL OR a.status IN ('COMPLETED', 'CANCELLED') THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.source = 'TRANSFER' THEN
                                CASE WHEN t.task_id IS NULL OR t.status IN ('CLOSED', 'CANCELLED') THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.source = 'COMPLAINT' THEN
                                CASE WHEN comp.complaint_id IS NULL OR comp.status IN ('CLOSED', 'CANCELLED') THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.source = 'DOCUMENT' THEN
                                CASE WHEN d.document_id IS NULL OR d.status IN ('ARCHIVED', 'CANCELLED')
                                          OR (d.status IN ('APPROVED', 'DISTRIBUTED') AND NOT EXISTS (
                                              SELECT 1 FROM emg_duty_document_recipient dr
                                              WHERE dr.document_id = d.document_id AND dr.deleted = 0 AND dr.received_at IS NULL))
                                     THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.manual_flag = 1 THEN i.record_status
                        END, 'PENDING') NOT IN ('COMPLETED', 'ARCHIVED')
                  </when>
                  <otherwise>
                    AND COALESCE(
                        CASE
                            WHEN r.record_id IS NOT NULL THEN r.record_status
                            WHEN i.source = 'PATROL' THEN
                                CASE WHEN p.task_status IN ('NORMAL', 'ACCEPTED', 'UNAVAILABLE') THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.source = 'CALL' THEN
                                CASE WHEN c.call_id IS NULL OR c.call_status != 'WAITING' THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.source = 'ASSURANCE' THEN
                                CASE WHEN a.task_id IS NULL OR a.status IN ('COMPLETED', 'CANCELLED') THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.source = 'TRANSFER' THEN
                                CASE WHEN t.task_id IS NULL OR t.status IN ('CLOSED', 'CANCELLED') THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.source = 'COMPLAINT' THEN
                                CASE WHEN comp.complaint_id IS NULL OR comp.status IN ('CLOSED', 'CANCELLED') THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.source = 'DOCUMENT' THEN
                                CASE WHEN d.document_id IS NULL OR d.status IN ('ARCHIVED', 'CANCELLED')
                                          OR (d.status IN ('APPROVED', 'DISTRIBUTED') AND NOT EXISTS (
                                              SELECT 1 FROM emg_duty_document_recipient dr
                                              WHERE dr.document_id = d.document_id AND dr.deleted = 0 AND dr.received_at IS NULL))
                                     THEN 'COMPLETED' ELSE 'PENDING' END
                            WHEN i.manual_flag = 1 THEN i.record_status
                        END, 'PENDING') IN ('COMPLETED', 'ARCHIVED')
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
