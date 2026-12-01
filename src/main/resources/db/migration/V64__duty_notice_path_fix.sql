-- 通知跳转补单号：修复前生成的提醒只写了列表地址，点进去看不到对应记录。
UPDATE `emg_duty_notice`
SET `biz_path` = CONCAT('/duty/handovers?handoverId=', `biz_id`)
WHERE `biz_type` = 'HANDOVER' AND `biz_id` IS NOT NULL AND `biz_path` = '/duty/handovers';

UPDATE `emg_duty_notice` `n`
JOIN `emg_duty_patrol_task` `t` ON `t`.`task_id` = `n`.`biz_id`
SET `n`.`biz_path` = CONCAT('/duty/patrols?date=',
    COALESCE(`t`.`occurrence_date`, DATE(`t`.`plan_time`)), '&taskId=', `n`.`biz_id`)
WHERE `n`.`biz_type` = 'PATROL_TASK' AND `n`.`biz_id` IS NOT NULL
  AND `n`.`biz_path` = '/duty/patrols';
