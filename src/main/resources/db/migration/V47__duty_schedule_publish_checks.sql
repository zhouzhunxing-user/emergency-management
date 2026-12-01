-- 发布前按机构查询与值守区间交叉的已批准请假。
ALTER TABLE emg_duty_attendance_application
    ADD INDEX idx_application_schedule_leave (org_id, application_type, status, end_time, start_time);
