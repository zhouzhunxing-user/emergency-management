package com.jtzn.emergency.duty.service;

import static com.jtzn.emergency.duty.support.DutyTime.BUSINESS_ZONE;

import com.jtzn.emergency.duty.mapper.DutyPatrolReviewLogMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;

/**
 * 后台按北京时间派发已到时的计划。重启补当日，不跨日追补。
 * <p>
 * 调度入口统一由 {@code system.scheduler.ScheduledJobEngine} 按机构触发，本类不再持有 @Scheduled。
 */
@Component
@RequiredArgsConstructor
public class DutyPatrolPlanScheduler {
    private final DutyPatrolTaskMapper taskMapper;
    private final DutyPatrolReviewLogMapper reviewMapper;

    /**
     * 兼容旧调用：不分机构派发全部计划（不再自动调度）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void dispatchDuePlans() {
        ZonedDateTime now = ZonedDateTime.now(BUSINESS_ZONE);
        int dispatched = taskMapper.generateDuePlans(now.toLocalDate(), now.toLocalTime(), now.getDayOfWeek().getValue());
        if (dispatched > 0) reviewMapper.recordScheduledSubmissions(now.toLocalDate(), now.toLocalDateTime());
    }

    /**
     * 按单机构派发当天已到时的巡查计划。
     *
     * @param orgId 机构ID
     * @return 本次派发任务数
     */
    @Transactional(rollbackFor = Exception.class)
    public int dispatchDuePlansForOrg(Long orgId) {
        ZonedDateTime now = ZonedDateTime.now(BUSINESS_ZONE);
        int dispatched = taskMapper.generateDuePlansByOrg(orgId, now.toLocalDate(), now.toLocalTime(),
                now.getDayOfWeek().getValue());
        if (dispatched > 0) {
            reviewMapper.recordScheduledSubmissionsByOrg(orgId, now.toLocalDate(), now.toLocalDateTime());
        }
        return dispatched;
    }
}
