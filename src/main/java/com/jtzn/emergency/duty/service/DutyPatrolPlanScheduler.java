package com.jtzn.emergency.duty.service;

import static com.jtzn.emergency.duty.support.DutyTime.BUSINESS_ZONE;

import com.jtzn.emergency.duty.mapper.DutyPatrolReviewLogMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;

/** 后台按北京时间派发已到时的计划。重启补当日，不跨日追补。 */
@Component
@RequiredArgsConstructor
public class DutyPatrolPlanScheduler {
    private final DutyPatrolTaskMapper taskMapper;
    private final DutyPatrolReviewLogMapper reviewMapper;

    @Scheduled(initialDelayString = "${emergency.duty.patrol.initial-delay-ms:5000}",
            fixedDelayString = "${emergency.duty.patrol.poll-ms:60000}")
    @Transactional(rollbackFor = Exception.class)
    public void dispatchDuePlans() {
        ZonedDateTime now = ZonedDateTime.now(BUSINESS_ZONE);
        int dispatched = taskMapper.generateDuePlans(now.toLocalDate(), now.toLocalTime(), now.getDayOfWeek().getValue());
        if (dispatched > 0) reviewMapper.recordScheduledSubmissions(now.toLocalDate(), now.toLocalDateTime());
    }
}
