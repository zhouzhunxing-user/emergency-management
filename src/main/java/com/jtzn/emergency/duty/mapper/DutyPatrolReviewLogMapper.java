package com.jtzn.emergency.duty.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jtzn.emergency.duty.entity.DutyPatrolReviewLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 巡查审批 Mapper。 */
public interface DutyPatrolReviewLogMapper extends BaseMapper<DutyPatrolReviewLog> {
    @Insert("""
            INSERT INTO emg_duty_patrol_review_log (task_id, org_id, action, actor_name, remark, create_time)
            SELECT t.task_id, t.org_id, 'SUBMIT', '系统调度', '周期计划派发并提交审批', #{when}
            FROM emg_duty_patrol_task t
            WHERE t.occurrence_date = #{date} AND t.plan_id IS NOT NULL AND t.deleted = 0
              AND t.plan_review_status = 'PENDING' AND t.plan_review_by IS NULL
              AND NOT EXISTS (SELECT 1 FROM emg_duty_patrol_review_log l WHERE l.org_id = t.org_id AND l.task_id = t.task_id)
            """)
    int recordScheduledSubmissions(@Param("date") LocalDate date, @Param("when") LocalDateTime when);

    /** 按单机构补记周期计划派发审批日志，严格限定 org_id。 */
    @Insert("""
            INSERT INTO emg_duty_patrol_review_log (task_id, org_id, action, actor_name, remark, create_time)
            SELECT t.task_id, t.org_id, 'SUBMIT', '系统调度', '周期计划派发并提交审批', #{when}
            FROM emg_duty_patrol_task t
            WHERE t.org_id = #{orgId}
              AND t.occurrence_date = #{date} AND t.plan_id IS NOT NULL AND t.deleted = 0
              AND t.plan_review_status = 'PENDING' AND t.plan_review_by IS NULL
              AND NOT EXISTS (SELECT 1 FROM emg_duty_patrol_review_log l WHERE l.org_id = t.org_id AND l.task_id = t.task_id)
            """)
    int recordScheduledSubmissionsByOrg(@Param("orgId") Long orgId, @Param("date") LocalDate date,
                                        @Param("when") LocalDateTime when);
}
