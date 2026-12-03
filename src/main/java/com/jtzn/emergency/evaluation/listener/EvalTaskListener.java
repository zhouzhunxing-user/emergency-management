package com.jtzn.emergency.evaluation.listener;

import com.jtzn.emergency.evaluation.service.EvalTaskService;
import com.jtzn.emergency.event.EventClosedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 事件闭环后自动创建处置效果与灾害损失评估任务。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EvalTaskListener {

    private final EvalTaskService taskService;

    /**
     * 监听事件闭环，异常只记录日志，不影响闭环。
     *
     * @param event 闭环事件
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEventClosed(EventClosedEvent event) {
        try {
            taskService.createEventTasks(event.eventId());
        } catch (Exception ex) {
            log.error("创建事件评估任务失败，eventId={}", event.eventId(), ex);
        }
    }
}
