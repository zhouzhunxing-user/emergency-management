package com.jtzn.emergency.event;

import java.time.LocalDateTime;

/**
 * 事件闭环事件，事务提交后发布，供评估与统计模块消费。
 *
 * @param eventId  事件ID
 * @param orgId    机构ID
 * @param closedAt 闭环时间
 */
public record EventClosedEvent(Long eventId, Long orgId, LocalDateTime closedAt) {
}
