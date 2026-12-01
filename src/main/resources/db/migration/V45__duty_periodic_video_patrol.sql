ALTER TABLE emg_duty_patrol_plan
    ADD COLUMN camera_id BIGINT DEFAULT NULL COMMENT '视频点位目录ID；为空时为现场巡查',
    ADD KEY idx_patrol_plan_owner_time (org_id, owner_id, plan_at);

ALTER TABLE emg_duty_patrol_task
    ADD KEY idx_patrol_task_occurrence (occurrence_date, plan_review_status, plan_id);
