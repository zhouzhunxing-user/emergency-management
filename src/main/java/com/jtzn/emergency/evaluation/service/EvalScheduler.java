package com.jtzn.emergency.evaluation.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 评估调度：按周期创建体系与能力评估任务，并提醒即将到期和逾期任务。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EvalScheduler {

    private final EvalTaskService taskService;

    /**
     * 每天 08:40 执行。
     */
    @Scheduled(cron = "${emergency.eval.cron:0 40 8 * * ?}", zone = "Asia/Shanghai")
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
}
