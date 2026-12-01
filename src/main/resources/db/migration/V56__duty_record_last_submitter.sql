-- 记录最近一次提交复核的处理人，用于阻止处理人自审，并让“待我复核”只统计可办理事项。
ALTER TABLE `emg_duty_record`
    ADD COLUMN `last_submitter_id` BIGINT DEFAULT NULL COMMENT '最近一次提交复核的处理人' AFTER `reviewer_id`;
