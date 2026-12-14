package com.jtzn.emergency.evaluation.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 评估调度：按周期创建体系与能力评估任务，并提醒即将到期和逾期任务。
 * <p>
 * 调度入口统一由 {@code system.scheduler.ScheduledJobEngine} 按机构触发，本类不再持有 @Scheduled。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EvalScheduler {

    private final EvalTaskService taskService;

    /**
     * 兼容旧调用：不分机构执行（不再自动调度）。
     */
    public void scan() {
        try {
            int created = taskService.createPeriodicTasks();
            int notified = taskService.scanDeadlines();
            if (created > 0 || notified > 0) {
                log.info("评估调度完成：新建周期任务 {} 条，发送提醒 {} 条", created, notified);
            }
        } catch (Exception ex) {
            log.error("评估调度执行失败", ex);
        }
    }

    /**
     * 按单机构创建周期任务并扫描截止提醒。
     *
     * @param orgId 机构ID
     * @return 新建任务数 + 提醒条数
     */
    public int scanForOrg(Long orgId) {
        return taskService.createPeriodicTasksForOrg(orgId) + taskService.scanDeadlinesForOrg(orgId);
    }
}
