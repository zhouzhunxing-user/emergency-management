-- 清理联调遗留的 5 张未提交交接草稿（李文博、张建国、刘振华），连同事项、事件、附件与相关通知一并物理删除。
-- 业务台账记录本身保留，仍可由值班长重新发起交接汇总。

DELETE `n` FROM `emg_duty_notice` `n`
JOIN `emg_duty_handover` `h` ON `h`.`handover_id` = `n`.`biz_id`
WHERE `n`.`biz_type` = 'HANDOVER'
  AND `h`.`handover_id` IN (9, 10, 11, 12, 13)
  AND `h`.`handover_status` = 'DRAFT' AND `h`.`handover_date` = '2026-12-01';

DELETE `i` FROM `emg_duty_handover_item` `i`
JOIN `emg_duty_handover` `h` ON `h`.`handover_id` = `i`.`handover_id`
WHERE `h`.`handover_id` IN (9, 10, 11, 12, 13)
  AND `h`.`handover_status` = 'DRAFT' AND `h`.`handover_date` = '2026-12-01';

DELETE `e` FROM `emg_duty_handover_event` `e`
JOIN `emg_duty_handover` `h` ON `h`.`handover_id` = `e`.`handover_id`
WHERE `h`.`handover_id` IN (9, 10, 11, 12, 13)
  AND `h`.`handover_status` = 'DRAFT' AND `h`.`handover_date` = '2026-12-01';

DELETE `a` FROM `emg_duty_handover_attachment` `a`
JOIN `emg_duty_handover` `h` ON `h`.`handover_id` = `a`.`handover_id`
WHERE `h`.`handover_id` IN (9, 10, 11, 12, 13)
  AND `h`.`handover_status` = 'DRAFT' AND `h`.`handover_date` = '2026-12-01';

DELETE FROM `emg_duty_handover`
WHERE `handover_id` IN (9, 10, 11, 12, 13)
  AND `handover_status` = 'DRAFT' AND `handover_date` = '2026-12-01';
