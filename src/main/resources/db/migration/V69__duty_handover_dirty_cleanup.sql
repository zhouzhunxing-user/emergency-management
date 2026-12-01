-- 清理历史脏单：管理员被错误记为交班人的白班交接单（已作废），连同事项、事件、附件与相关通知一并物理删除。
-- 业务台账记录本身保留，仍可由值班长重新补交汇总。
DELETE `n` FROM `emg_duty_notice` `n`
JOIN `emg_duty_handover` `h` ON `h`.`handover_id` = `n`.`biz_id`
WHERE `n`.`biz_type` = 'HANDOVER' AND `h`.`handover_id` = 3
  AND `h`.`handover_status` = 'VOID' AND `h`.`handover_date` = '2026-12-01'
  AND `h`.`outgoing_leader_id` = 101 AND `h`.`incoming_leader_id` = 102;

DELETE `i` FROM `emg_duty_handover_item` `i`
JOIN `emg_duty_handover` `h` ON `h`.`handover_id` = `i`.`handover_id`
WHERE `h`.`handover_id` = 3 AND `h`.`handover_status` = 'VOID'
  AND `h`.`handover_date` = '2026-12-01'
  AND `h`.`outgoing_leader_id` = 101 AND `h`.`incoming_leader_id` = 102;

DELETE `e` FROM `emg_duty_handover_event` `e`
JOIN `emg_duty_handover` `h` ON `h`.`handover_id` = `e`.`handover_id`
WHERE `h`.`handover_id` = 3 AND `h`.`handover_status` = 'VOID'
  AND `h`.`handover_date` = '2026-12-01'
  AND `h`.`outgoing_leader_id` = 101 AND `h`.`incoming_leader_id` = 102;

DELETE `a` FROM `emg_duty_handover_attachment` `a`
JOIN `emg_duty_handover` `h` ON `h`.`handover_id` = `a`.`handover_id`
WHERE `h`.`handover_id` = 3 AND `h`.`handover_status` = 'VOID'
  AND `h`.`handover_date` = '2026-12-01'
  AND `h`.`outgoing_leader_id` = 101 AND `h`.`incoming_leader_id` = 102;

DELETE FROM `emg_duty_handover`
WHERE `handover_id` = 3 AND `handover_status` = 'VOID'
  AND `handover_date` = '2026-12-01'
  AND `outgoing_leader_id` = 101 AND `incoming_leader_id` = 102;

-- 撤掉“作废交接”按钮及其角色绑定。
DELETE `rm` FROM `sys_role_menu` `rm`
JOIN `sys_menu` `m` ON `m`.`menu_id` = `rm`.`menu_id`
WHERE `m`.`perms` = 'emg:duty:handover:void';

DELETE FROM `sys_menu` WHERE `perms` = 'emg:duty:handover:void';
