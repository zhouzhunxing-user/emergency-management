-- 通信受理与日常巡查补齐班次软归属：记录发生时间对应的班次，跨天夜班凌晨归前一日
ALTER TABLE `emg_duty_call`
    ADD COLUMN `shift_id` BIGINT NULL COMMENT '所属班次ID' AFTER `org_id`,
    ADD COLUMN `shift_date` DATE NULL COMMENT '所属班次日期（跨天夜班凌晨归前一日）' AFTER `shift_id`,
    ADD COLUMN `shift_name` VARCHAR(64) NULL COMMENT '班次名称快照' AFTER `shift_date`,
    ADD INDEX `idx_duty_call_org_shift` (`org_id`, `shift_date`, `shift_id`);

ALTER TABLE `emg_duty_patrol_task`
    ADD COLUMN `shift_id` BIGINT NULL COMMENT '所属班次ID' AFTER `org_id`,
    ADD COLUMN `shift_date` DATE NULL COMMENT '所属班次日期（跨天夜班凌晨归前一日）' AFTER `shift_id`,
    ADD COLUMN `shift_name` VARCHAR(64) NULL COMMENT '班次名称快照' AFTER `shift_date`,
    ADD INDEX `idx_duty_patrol_org_shift` (`org_id`, `shift_date`, `shift_id`);

-- 存量数据幂等回填：仅补班次日期，班次ID与名称留空，保持历史事实不被推断改写
UPDATE `emg_duty_call`
SET `shift_date` = DATE(`call_time`)
WHERE `shift_date` IS NULL AND `call_time` IS NOT NULL;

UPDATE `emg_duty_patrol_task`
SET `shift_date` = DATE(`plan_time`)
WHERE `shift_date` IS NULL AND `plan_time` IS NOT NULL;
