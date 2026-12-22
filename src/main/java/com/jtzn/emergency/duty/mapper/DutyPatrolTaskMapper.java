package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutyPatrolTask;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.time.LocalTime;

/** 日常巡查任务 Mapper。 */
public interface DutyPatrolTaskMapper extends BaseMapper<DutyPatrolTask> {
    /** 只派发当天已到时的计划；唯一键防止多实例或重复调度重复生成。 */
    @Insert("""
            INSERT INTO emg_duty_patrol_task
              (org_id, point_name, point_id, patrol_item, plan_time, owner_id, owner_name, task_status,
               plan_id, occurrence_date, plan_name, checklist,
               camera_code, camera_name, video_source, playback_path, plan_review_status)
            SELECT p.org_id, COALESCE(c.point_name, pt.point_name, p.point_name),
                   CASE WHEN p.camera_id IS NULL THEN p.point_id ELSE NULL END,
                   COALESCE(NULLIF(p.plan_name, ''), LEFT(p.checklist, 300)), TIMESTAMP(#{date}, p.plan_at),
                   p.owner_id, u.nick_name, 'TODO', p.plan_id, #{date}, p.plan_name, p.checklist,
                   c.camera_code, c.camera_name, c.video_source, c.playback_path, 'APPROVED'
            FROM emg_duty_patrol_plan p
            LEFT JOIN emg_duty_patrol_point pt ON pt.point_id = p.point_id AND pt.org_id = p.org_id AND pt.deleted = 0
            JOIN sys_user u ON u.user_id = p.owner_id AND u.org_id = p.org_id AND u.deleted = 0 AND u.status = 1
            JOIN sys_org o ON o.org_id = p.org_id AND o.deleted = 0 AND o.status = 1
            LEFT JOIN emg_duty_patrol_camera c ON c.camera_id = p.camera_id AND c.org_id = p.org_id AND c.deleted = 0
            WHERE (p.camera_id IS NULL OR c.camera_id IS NOT NULL)
              AND (p.camera_id IS NOT NULL OR p.point_id IS NULL OR (pt.point_id IS NOT NULL AND pt.status = 1))
              AND p.deleted = 0 AND p.enabled = 1 AND p.starts_on <= #{date} AND p.plan_at <= #{time}
              AND (p.frequency = 'DAILY' OR (p.frequency = 'WEEKLY' AND p.weekday = #{weekday}))
              AND NOT EXISTS (SELECT 1 FROM emg_duty_patrol_task t
                              WHERE t.plan_id = p.plan_id AND t.occurrence_date = #{date})
            ON DUPLICATE KEY UPDATE task_id = emg_duty_patrol_task.task_id
            """)
    int generateDuePlans(@Param("date") LocalDate date, @Param("time") LocalTime time,
                         @Param("weekday") int weekday);

    /** 按单机构派发当天已到时的计划，严格限定 org_id，唯一键防止重复生成。 */
    @Insert("""
            INSERT INTO emg_duty_patrol_task
              (org_id, point_name, point_id, patrol_item, plan_time, owner_id, owner_name, task_status,
               plan_id, occurrence_date, plan_name, checklist,
               camera_code, camera_name, video_source, playback_path, plan_review_status)
            SELECT p.org_id, COALESCE(c.point_name, pt.point_name, p.point_name),
                   CASE WHEN p.camera_id IS NULL THEN p.point_id ELSE NULL END,
                   COALESCE(NULLIF(p.plan_name, ''), LEFT(p.checklist, 300)), TIMESTAMP(#{date}, p.plan_at),
                   p.owner_id, u.nick_name, 'TODO', p.plan_id, #{date}, p.plan_name, p.checklist,
                   c.camera_code, c.camera_name, c.video_source, c.playback_path, 'APPROVED'
            FROM emg_duty_patrol_plan p
            LEFT JOIN emg_duty_patrol_point pt ON pt.point_id = p.point_id AND pt.org_id = p.org_id AND pt.deleted = 0
            JOIN sys_user u ON u.user_id = p.owner_id AND u.org_id = p.org_id AND u.deleted = 0 AND u.status = 1
            JOIN sys_org o ON o.org_id = p.org_id AND o.deleted = 0 AND o.status = 1
            LEFT JOIN emg_duty_patrol_camera c ON c.camera_id = p.camera_id AND c.org_id = p.org_id AND c.deleted = 0
            WHERE p.org_id = #{orgId}
              AND (p.camera_id IS NULL OR c.camera_id IS NOT NULL)
              AND (p.camera_id IS NOT NULL OR p.point_id IS NULL OR (pt.point_id IS NOT NULL AND pt.status = 1))
              AND p.deleted = 0 AND p.enabled = 1 AND p.starts_on <= #{date} AND p.plan_at <= #{time}
              AND (p.frequency = 'DAILY' OR (p.frequency = 'WEEKLY' AND p.weekday = #{weekday}))
              AND NOT EXISTS (SELECT 1 FROM emg_duty_patrol_task t
                              WHERE t.plan_id = p.plan_id AND t.occurrence_date = #{date})
            ON DUPLICATE KEY UPDATE task_id = emg_duty_patrol_task.task_id
            """)
    int generateDuePlansByOrg(@Param("orgId") Long orgId, @Param("date") LocalDate date,
                              @Param("time") LocalTime time, @Param("weekday") int weekday);
}
