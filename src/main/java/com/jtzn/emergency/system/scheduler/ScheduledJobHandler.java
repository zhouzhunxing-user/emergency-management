package com.jtzn.emergency.system.scheduler;

import java.time.LocalDateTime;

/**
 * 定时任务处理器：每个任务编码对应一个执行体，严格按传入机构执行。
 */
public interface ScheduledJobHandler {

    /**
     * 任务编码，与 sys_scheduled_job.job_code 对应。
     *
     * @return 任务编码
     */
    String jobCode();

    /**
     * 执行任务。
     *
     * @param orgId 目标机构ID（GLOBAL任务固定为0）
     * @param now   本次调度判定时间（北京时间）
     * @return 本次处理/提醒条数
     */
    int execute(Long orgId, LocalDateTime now);
}
