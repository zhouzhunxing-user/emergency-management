package com.jtzn.emergency.system.scheduler;

import com.jtzn.emergency.duty.service.DutyAlertScheduler;
import com.jtzn.emergency.duty.service.DutyPatrolPlanScheduler;
import com.jtzn.emergency.evaluation.service.EvalScheduler;
import com.jtzn.emergency.plan.service.PlanScheduler;
import com.jtzn.emergency.resource.service.ResourceScheduler;
import com.jtzn.emergency.system.log.OperationLogArchiveJob;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * 16 项系统任务的统一处理器注册表：把既有各模块调度方法适配为 {@link ScheduledJobHandler}。
 */
@Component
public class ScheduledJobHandlers {

    private final Map<String, ScheduledJobHandler> handlers;

    public ScheduledJobHandlers(DutyPatrolPlanScheduler patrolScheduler,
                                DutyAlertScheduler alertScheduler,
                                ResourceScheduler resourceScheduler,
                                PlanScheduler planScheduler,
                                EvalScheduler evalScheduler,
                                OperationLogArchiveJob archiveJob) {
        Map<String, ScheduledJobHandler> map = new LinkedHashMap<>();
        register(map, "DUTY_PATROL_DISPATCH",
                (orgId, now) -> patrolScheduler.dispatchDuePlansForOrg(orgId));
        register(map, "ALERT_HANDOVER_OVERDUE",
                (orgId, now) -> alertScheduler.scanHandovers(orgId, now));
        register(map, "ALERT_PATROL_OVERDUE",
                (orgId, now) -> alertScheduler.scanPatrolOverdue(orgId, now));
        register(map, "ALERT_PATROL_RECTIFY_DUE",
                (orgId, now) -> alertScheduler.scanRectifyDue(orgId, now));
        register(map, "ALERT_DOCUMENT_OVERDUE",
                (orgId, now) -> alertScheduler.scanDocumentApproval(orgId, now));
        register(map, "ALERT_ATTENDANCE_EXCEPTION",
                (orgId, now) -> alertScheduler.scanAttendance(orgId, now));
        register(map, "ALERT_ASSURANCE_DUE",
                (orgId, now) -> alertScheduler.scanAssuranceDue(orgId, now));
        register(map, "ALERT_TRANSFER_DUE",
                (orgId, now) -> alertScheduler.scanTransferDue(orgId, now));
        register(map, "ALERT_SCHEDULE_NEXT_MONTH",
                (orgId, now) -> alertScheduler.scanNextMonthSchedule(orgId, now));
        register(map, "ALERT_CONTACT_BIRTHDAY",
                (orgId, now) -> alertScheduler.scanContactBirthdays(orgId, now));
        register(map, "ALERT_RESOURCE_CERT",
                (orgId, now) -> alertScheduler.scanResourceCerts(orgId, now));
        register(map, "ALERT_TRANSPORT_CERT",
                (orgId, now) -> alertScheduler.scanTransportCerts(orgId, now));
        register(map, "RESOURCE_CYCLE_CHECK",
                (orgId, now) -> resourceScheduler.scanCycleChecksForOrg(orgId));
        register(map, "PLAN_REMINDER_SCAN",
                (orgId, now) -> planScheduler.scanRemindersForOrg(orgId));
        register(map, "EVAL_PERIODIC_AND_DEADLINE",
                (orgId, now) -> evalScheduler.scanForOrg(orgId));
        register(map, "SYS_AUDIT_LOG_ARCHIVE",
                (orgId, now) -> archiveJob.runAndCount());
        this.handlers = Collections.unmodifiableMap(map);
    }

    private static void register(Map<String, ScheduledJobHandler> map, String jobCode,
                                 BiFunction<Long, LocalDateTime, Integer> body) {
        map.put(jobCode, new ScheduledJobHandler() {
            @Override
            public String jobCode() {
                return jobCode;
            }

            @Override
            public int execute(Long orgId, LocalDateTime now) {
                Integer count = body.apply(orgId, now);
                return count == null ? 0 : count;
            }
        });
    }

    /**
     * 按任务编码取处理器。
     *
     * @param jobCode 任务编码
     * @return 处理器，未注册返回 null
     */
    public ScheduledJobHandler handler(String jobCode) {
        return jobCode == null ? null : handlers.get(jobCode);
    }

    /**
     * 全部处理器（只读）。
     *
     * @return 处理器映射
     */
    public Map<String, ScheduledJobHandler> all() {
        return handlers;
    }
}
