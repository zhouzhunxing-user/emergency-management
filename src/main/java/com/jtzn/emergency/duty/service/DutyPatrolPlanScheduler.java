package com.jtzn.emergency.duty.service;

import static com.jtzn.emergency.duty.support.DutyTime.BUSINESS_ZONE;

import com.jtzn.emergency.duty.mapper.DutyPatrolReviewLogMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolTaskMapper;
import com.jtzn.emergency.duty.entity.DutyPatrolTask;
import com.jtzn.emergency.duty.support.DutyShiftResolver;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;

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
    private final DutyShiftResolver shiftResolver;

    /**
     * 兼容旧调用：不分机构派发全部计划（不再自动调度）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void dispatchDuePlans() {
        ZonedDateTime now = ZonedDateTime.now(BUSINESS_ZONE);
        int dispatched = taskMapper.generateDuePlans(now.toLocalDate(), now.toLocalTime(), now.getDayOfWeek().getValue());
        if (dispatched > 0) reviewMapper.recordScheduledSubmissions(now.toLocalDate(), now.toLocalDateTime());
        backfillShift(now.toLocalDate(), null);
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
        backfillShift(now.toLocalDate(), orgId);
        return dispatched;
    }

    /**
     * 回填当天新生成任务（含历史 shift_date 为空）的班次快照，按计划时间匹配机构启用班次。
     *
     * @param day   任务日期
     * @param orgId 机构ID，为空时处理全部机构
     */
    private void backfillShift(LocalDate day, Long orgId) {
        List<DutyPatrolTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<DutyPatrolTask>()
                .eq(orgId != null, DutyPatrolTask::getOrgId, orgId)
                .isNull(DutyPatrolTask::getShiftDate)
                .ge(DutyPatrolTask::getPlanTime, day.atStartOfDay())
                .lt(DutyPatrolTask::getPlanTime, day.plusDays(1).atStartOfDay()));
        for (DutyPatrolTask task : tasks) {
            DutyShiftResolver.ResolvedShift shift =
                    shiftResolver.resolve(task.getOrgId(), task.getPlanTime(), null);
            task.setShiftId(shift.shiftId());
            task.setShiftDate(shift.shiftDate());
            task.setShiftName(shift.shiftName());
            taskMapper.updateById(task);
        }
    }
}
