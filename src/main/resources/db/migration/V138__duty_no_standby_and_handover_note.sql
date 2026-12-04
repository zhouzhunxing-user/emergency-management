-- 批 1A · D-02 / D-03：去掉全天备勤班次，补齐交接代班说明。
-- 本脚本可重复执行：所有语句均为幂等，便于从部分失败的迁移中恢复。
-- 注意：MySQL 的 ALTER TABLE 会隐式提交且不支持 ADD COLUMN IF NOT EXISTS，
--      因此列变更统一用 information_schema 判断 + 动态 SQL。

-- 1) 停用全天「备勤」班次：4 个班组按白/中/夜 3 个实体班次轮换，每天轮空的班组即休整。
--    历史已发布排班保留原班次快照，不删除历史格。
UPDATE `emg_duty_shift`
SET `status` = 0
WHERE `deleted` = 0
  AND `shift_name` = '备勤'
  AND `start_time` = '00:00:00'
  AND `end_time` = '23:59:59'
  AND `status` <> 0;

-- 2) 仅当京石 2026-12 仍是草稿时，删除其中的备勤排班格；已发布或人工调整过的排班不动。
DELETE `c`
FROM `emg_duty_schedule_cell` `c`
         JOIN `emg_duty_schedule` `s` ON `s`.`schedule_id` = `c`.`schedule_id`
         JOIN `emg_duty_shift` `sh` ON `sh`.`shift_id` = `c`.`shift_id`
WHERE `s`.`org_id` = 4
  AND `s`.`schedule_month` = '2026-12'
  AND `s`.`status` = 'DRAFT'
  AND `sh`.`shift_name` = '备勤'
  AND `sh`.`start_time` = '00:00:00'
  AND `sh`.`end_time` = '23:59:59';

-- 3) 交接单代班说明：接班人不是排班下一班组长时说明原因。
SET @has_handover_note := (
    SELECT COUNT(*)
    FROM `information_schema`.`COLUMNS`
    WHERE `TABLE_SCHEMA` = DATABASE()
      AND `TABLE_NAME` = 'emg_duty_handover'
      AND `COLUMN_NAME` = 'handover_note'
);
SET @ddl := IF(@has_handover_note = 0,
        'ALTER TABLE `emg_duty_handover` ADD COLUMN `handover_note` varchar(500) NULL COMMENT ''代班说明（接班人非下一班组长时填写）'' AFTER `incoming_leader_name`',
        'DO 0');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4) 定时巡查计划生成即生效：存量待审计划直接置为已通过。
UPDATE `emg_duty_patrol_task`
SET `plan_review_status` = 'APPROVED'
WHERE `deleted` = 0
  AND `plan_review_status` = 'PENDING';
