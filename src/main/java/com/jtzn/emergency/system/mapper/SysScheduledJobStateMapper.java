package com.jtzn.emergency.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.system.entity.SysScheduledJobState;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/**
 * 定时任务运行状态 Mapper。
 */
@Mapper
public interface SysScheduledJobStateMapper extends BaseMapper<SysScheduledJobState> {

    /**
     * 自动触发后 upsert 状态：同时刷新 last_auto_run_at 与 last_run_at。
     *
     * @param orgId         机构ID
     * @param jobCode       任务编码
     * @param runAt         本次开始时间
     * @param status        执行结果
     * @param affectedCount 处理条数
     * @param durationMs    耗时毫秒
     * @param message       摘要
     * @return 受影响行数
     */
    @Insert("""
            INSERT INTO sys_scheduled_job_state
              (org_id, job_code, last_auto_run_at, last_run_at, last_trigger_source, last_status,
               last_affected_count, last_duration_ms, last_message, update_time)
            VALUES (#{orgId}, #{jobCode}, #{runAt}, #{runAt}, 'AUTO', #{status},
                    #{affectedCount}, #{durationMs}, #{message}, #{runAt})
            ON DUPLICATE KEY UPDATE
              last_auto_run_at = VALUES(last_auto_run_at),
              last_run_at = VALUES(last_run_at),
              last_trigger_source = VALUES(last_trigger_source),
              last_status = VALUES(last_status),
              last_affected_count = VALUES(last_affected_count),
              last_duration_ms = VALUES(last_duration_ms),
              last_message = VALUES(last_message)
            """)
    int upsertAuto(@Param("orgId") Long orgId, @Param("jobCode") String jobCode,
                   @Param("runAt") LocalDateTime runAt, @Param("status") String status,
                   @Param("affectedCount") Integer affectedCount, @Param("durationMs") Long durationMs,
                   @Param("message") String message);

    /**
     * 手动触发后 upsert 状态：只刷新 last_run_at，不覆盖 last_auto_run_at（不打乱定时节奏）。
     *
     * @param orgId         机构ID
     * @param jobCode       任务编码
     * @param runAt         本次开始时间
     * @param status        执行结果
     * @param affectedCount 处理条数
     * @param durationMs    耗时毫秒
     * @param message       摘要
     * @return 受影响行数
     */
    @Insert("""
            INSERT INTO sys_scheduled_job_state
              (org_id, job_code, last_run_at, last_trigger_source, last_status,
               last_affected_count, last_duration_ms, last_message, update_time)
            VALUES (#{orgId}, #{jobCode}, #{runAt}, 'MANUAL', #{status},
                    #{affectedCount}, #{durationMs}, #{message}, #{runAt})
            ON DUPLICATE KEY UPDATE
              last_run_at = VALUES(last_run_at),
              last_trigger_source = VALUES(last_trigger_source),
              last_status = VALUES(last_status),
              last_affected_count = VALUES(last_affected_count),
              last_duration_ms = VALUES(last_duration_ms),
              last_message = VALUES(last_message)
            """)
    int upsertManual(@Param("orgId") Long orgId, @Param("jobCode") String jobCode,
                     @Param("runAt") LocalDateTime runAt, @Param("status") String status,
                     @Param("affectedCount") Integer affectedCount, @Param("durationMs") Long durationMs,
                     @Param("message") String message);
}
